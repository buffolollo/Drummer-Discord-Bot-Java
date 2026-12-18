package com.utils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import com.audio.AudioExecutors;
import com.audio.FfmpegStream;
import com.audio.PcmBuffer;
import com.audio.PlaybackSession;
import com.audio.SessionListener;
import com.AudioClasses.Filter;
import com.AudioClasses.Song;
import net.dv8tion.jda.api.audio.AudioSendHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * JDA {@link AudioSendHandler} for the raw PCM pipeline.
 *
 * <p>
 * Thread model:
 * <ul>
 * <li>{@link #provide20MsAudio()} runs on JDA's audio thread. It only polls a
 * preallocated {@link PcmBuffer}: no I/O, no locks, no allocation.</li>
 * <li>{@link #startFfmpeg(InputStream, long)} drains FFmpeg's stdout into that
 * buffer
 * on an {@link AudioExecutors#ffmpeg()} thread (the "pump").</li>
 * <li>Process termination escalates gracefully and is always reaped, so no
 * FFmpeg zombie survives a skip, seek, volume change or disconnect.</li>
 * </ul>
 *
 * <p>
 * The handler knows nothing about Discord or Redis. Everything player related
 * (next track, queue end, error messages) is reported to its
 * {@link SessionListener}.
 */
public class MyAudioSendHandler implements AudioSendHandler {
    private static final Logger LOGGER = LogManager.getLogger(MyAudioSendHandler.class);

    /** s16be stereo @ 48 kHz = 192000 B/s, i.e. 3840 bytes per 20 ms frame. */
    public static final int SAMPLE_RATE = 48000;
    public static final int CHANNELS = 2;
    public static final int FRAME_BYTES = 3840;

    /** Duration of one PCM frame in milliseconds ({@link #FRAME_BYTES} @ 48 kHz). */
    public static final int FRAME_MS = 20;

    private static final int BUFFER_FRAMES = PcmBuffer.DEFAULT_CAPACITY;

    /**
     * Frames buffered before playback starts, hides FFmpeg start-up latency.
     *
     * <p>
     * Only applied on the very first start: a seek, volume change or filter
     * restart reuses the buffer that is already playing, and waiting for four
     * more frames there would cut a 80 ms hole into the live audio.
     */
    private static final int PRESTART_FRAMES = 4;

    /** How long a blocking acquire() waits before it gives up (safety net). */
    private static final long ACQUIRE_TIMEOUT_MS = PcmBuffer.ACQUIRE_TIMEOUT_MS;

    /**
     * How long the pump and the consumer may make no progress at all before the
     * watchdog reports a stall. Must stay well above the FFmpeg spawn time of a
     * seek/volume/filter restart (~1 s) so a restart can never be mistaken for a
     * stall even if {@code restarting} was already cleared.
     */
    private static final long STALL_TIMEOUT_MS = 5_000L;

    private final String guildId;
    private final SessionListener listener;
    private final PlaybackSession session;

    /**
     * Hand-off between the pump and JDA's audio thread.
     *
     * <p>
     * Never replaced: a seek or a filter change reuses the frames that are
     * already queued instead of clearing them, so nothing changes the buffer
     * identity under the audio thread and no frame is lost on the switch.
     *
     * <p>
     * The consumer side (recycling the payload JDA just encoded) is confined to
     * JDA's audio thread - the only thread that calls {@link #pollFrame()} - so
     * the buffer must never be touched from anywhere else.
     */
    private final PcmBuffer buffer = new PcmBuffer(BUFFER_FRAMES, FRAME_BYTES);

    /**
     * The live FFmpeg process. Swapped atomically so a concurrent
     * {@code stop()} can never destroy a freshly started process and a
     * {@code start()} can never orphan the previous one.
     */
    private final AtomicReference<FfmpegStream> stream = new AtomicReference<>();

    private final AtomicBoolean playing = new AtomicBoolean(false);
    private final AtomicBoolean paused = new AtomicBoolean(false);
    private final AtomicBoolean started = new AtomicBoolean(false);

    /**
     * True once a track actually came out of the speakers. Until then the
     * output is silent or still buffering, so an empty buffer is not a stall -
     * this is what lets a track restart (seek, filter, retry) wait for its
     * pre-buffer without the watchdog killing it.
     */
    private final AtomicBoolean audible = new AtomicBoolean(false);

    /**
     * True once the current FFmpeg process published at least one PCM frame.
     *
     * <p>
     * A stream URL can be rejected by YouTube (HTTP 403/410, expired signature,
     * region block): FFmpeg then exits almost immediately without writing a
     * single byte. Its stdout is still a perfectly valid EOF, so without this
     * flag such a failure is indistinguishable from a track that played and
     * ended: the queue advanced (or, with a single song, reported "No more
     * songs") even though nothing was ever heard. Zero produced audio is the
     * signal the orchestrator uses to retry the track with a fresh URL instead.
     */
    private final AtomicBoolean producedAudio = new AtomicBoolean(false);

    /**
     * Guards the "Playing ..." notification: it is sent by the pump when the
     * first PCM frame is buffered, so a dead URL never announces a track that
     * will never be heard.
     */
    private final AtomicBoolean announced = new AtomicBoolean(false);

    /**
     * True while a seek/volume/filter restart is in flight.
     *
     * <p>
     * <b>This is the fix for the false "Playback stalled" reports:</b> a restart
     * stops the old FFmpeg and then spawns a new one on the IO pool, which takes
     * a while. Without this flag the watchdog saw "playing, stream attached,
     * buffer empty" during the whole spawn window and reported a stall, skipped
     * the song and, on an empty queue, ended playback.
     */
    private final AtomicBoolean restarting = new AtomicBoolean(false);

    /** Wall-clock of the last observed buffer/producer progress, 0 = none yet. */
    private final AtomicLong lastProgressAt = new AtomicLong(0L);

    /**
     * Guards against stacking watchdog probes: {@code beginRestart()} calls
     * {@link #startStallWatchdog(long)} again for the same generation, and
     * without this flag two re-arming chains would double the probe rate and
     * could report the same stall twice.
     */
    private final AtomicBoolean watchdogArmed = new AtomicBoolean(false);

    /** Set by the pump on EOF: the already buffered tail must drain first. */
    private final AtomicBoolean endOfStream = new AtomicBoolean(false);

    /** Wall-clock start of the current track, for accurate position tracking. */
    private final AtomicReference<Long> trackStartedAt = new AtomicReference<>(0L);

    /**
     * Audio position the current stream logically begins at, i.e. the seek
     * offset. Playback time is this plus the audio actually consumed.
     */
    private final AtomicReference<Long> baseOffsetMs = new AtomicReference<>(0L);

    /**
     * Frames actually handed to JDA since the current stream started.
     *
     * <p>
     * Position is derived from <em>played</em> audio, not from the wall clock.
     * The previous implementation counted from the moment FFmpeg was spawned,
     * so the startup latency of a new track (and of every seek/volume/filter
     * restart) was silently added to the position. On a slow stream start that
     * is several seconds: {@code !filter}/{@code !seek}/{@code !volume} then
     * resumed ahead of the time the user actually heard. Counting consumed
     * frames also makes a paused player freeze naturally and removes the drift
     * caused by buffering.
     */
    private final AtomicLong playedFrames = new AtomicLong(0L);

    /**
     * Wall-clock instant playback was paused, 0 while it is running.
     *
     * <p>
     * Without this the position clock kept counting during a pause, so
     * {@code !nowplaying} (and any seek derived from the position) drifted
     * forward by exactly the time spent paused.
     */
    private final AtomicReference<Long> pausedAt = new AtomicReference<>(0L);

    private volatile long playerGeneration = 0;

    public MyAudioSendHandler(String guildId, PlaybackSession session, SessionListener listener) {
        if (guildId == null) {
            throw new IllegalArgumentException("guildId cannot be null");
        }

        this.guildId = guildId;
        this.session = session;
        this.listener = (listener == null) ? noopListener() : listener;

        if (session != null) {
            session.onCancel(this::stop);
        }

        LOGGER.debug("MyAudioSendHandler created for guild {}", guildId);
    }

    private static SessionListener noopListener() {
        return new SessionListener() {
            @Override
            public void onTrackStart(Song song) {
            }

            @Override
            public void onTrackEnd(Song song) {
            }

            @Override
            public void onQueueEnd(boolean withError) {
            }

            @Override
            public void onPlaybackError(String message) {
                LOGGER.warn("{}", message);
            }
        };
    }

    /*
     * ============================================================
     * FFmpeg command
     * ============================================================
     */

    /**
     * Builds the FFmpeg argument list producing raw PCM on stdout.
     *
     * <p>
     * Output is <b>big-endian</b> signed 16-bit stereo PCM, because that is
     * exactly what {@link AudioSendHandler#INPUT_FORMAT}
     * ({@code new AudioFormat(48000f, 16, 2, true, true)}) requires when
     * {@link #isOpus()} returns false. JDA's opus encoder builds every sample
     * as {@code (firstByte << 8) | secondByte} and ignores
     * {@link ByteBuffer#order(ByteOrder)} completely, so little-endian data
     * comes out with the high and low byte of every sample swapped - audible
     * as loud full-scale white noise instead of the song.
     *
     * @param streamUrl   direct media URL
     * @param seekSeconds resume position, 0 for the start
     * @param volume      volume in percent (100 = original)
     * @param filter      optional audio filter, may be null
     * @return the full command line
     */
    public static String[] buildCommand(String streamUrl, int seekSeconds, int volume, Filter filter) {
        return buildCommand(streamUrl, seekSeconds, volume, filter, false);
    }

    /**
     * Same as {@link #buildCommand(String, int, int, Filter)}, with support for
     * pipe input: when {@code pipeInput} is true, {@code input} is read from
     * stdin ({@code pipe:0}, fed by a yt-dlp download) instead of an http(s)
     * URL. A pipe cannot be seeked, so the seek is applied as an output seek
     * after {@code -i} (FFmpeg decodes and drops audio up to the position)
     * instead of the fast input seek used for URLs.
     *
     * @param input       direct media URL, or {@code pipe:0} in pipe mode
     * @param seekSeconds resume position, 0 for the start
     * @param volume      volume in percent (100 = original)
     * @param filter      optional audio filter, may be null
     * @param pipeInput   true when reading the media from stdin
     * @return the full command line
     */
    public static String[] buildCommand(String input, int seekSeconds, int volume, Filter filter, boolean pipeInput) {
        List<String> command = new ArrayList<>();

        command.add(Config.FFMPEG_PATH);

        if (!pipeInput && seekSeconds > 0) {
            command.add("-ss");
            command.add(String.valueOf(seekSeconds));
        }

        // The HTTP reconnect options are demuxer options: FFmpeg only accepts
        // them directly before -i when the input protocol is http(s). With any
        // other input (plain file, pipe, cache) FFmpeg rejects the whole
        // command line with "Option reconnect not found", exits immediately and
        // produces no PCM at all - the buffer then stays empty and the stall
        // watchdog fires. The http options only make sense for http(s) URLs.
        if (!pipeInput && isHttpUrl(input)) {
            Collections.addAll(command,
                    "-reconnect", "1",
                    "-reconnect_streamed", "1",
                    "-reconnect_delay_max", "5");
        }

        // -analyzeduration 0 tells FFmpeg to skip input probing entirely: for
        // HLS/DASH/live inputs it can mis-identify the container and emit
        // undecoded bytes into the PCM pipe, which is heard as bursty white
        // noise at the start of a track. Leave analysis at its default.
        // -loglevel error (not 0/quiet): fatal errors such as an HTTP 403 from
        // the stream server must reach stderr, where PlayStream drains and
        // logs them; quiet mode would hide why a process died instantly.
        Collections.addAll(command,
                "-i", input,
                "-loglevel", "error",
                "-vn");

        if (pipeInput && seekSeconds > 0) {
            // Output seek for the non-seekable pipe input (see above).
            command.add("-ss");
            command.add(String.valueOf(seekSeconds));
        }

        StringBuilder filterChain = new StringBuilder("volume=").append(volume / 100.0);

        if (filter != null) {
            filterChain.append(",").append(filter.getValue());

            if (filter.isNeedPower()) {
                filterChain.append(filter.getPower());
            }
        }

        command.add("-af");
        command.add(filterChain.toString());

        // JDA's AudioSendHandler with isOpus() == false wants 48 kHz signed
        // 16-bit stereo PCM in BIG-endian byte order (AudioSendHandler
        // .INPUT_FORMAT is built with bigEndian = true). Use pcm_s16be / s16be:
        // the LE variants make the encoder byte-swap every sample, which is
        // heard as full-scale white noise.
        Collections.addAll(command,
                "-c:a", "pcm_s16be",
                "-ar", String.valueOf(SAMPLE_RATE),
                "-ac", String.valueOf(CHANNELS),
                "-f", "s16be",
                "pipe:1");

        return command.toArray(new String[0]);
    }

    /**
     * @return true if {@code url} is an http(s) stream, the only case those options
     *         apply to
     */
    private static boolean isHttpUrl(String url) {
        if (url == null) {
            return false;
        }

        String lower = url.toLowerCase(Locale.ROOT);

        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    /*
     * ============================================================
     * AudioSendHandler - hot path, must never block
     * ============================================================
     */

    @Override
    public boolean canProvide() {
        if (!playing.get() || paused.get()) {
            return false;
        }

        if (started.get()) {
            // JDA sends whatever provide20MsAudio() returns; an empty buffer
            // means null, i.e. silence. Do not report that as progress here,
            // otherwise the watchdog could never notice a buffer that stays
            // empty while the track is supposedly running.
            if (!buffer.isEmpty()) {
                return true;
            }

            // The tail has been played out and FFmpeg already reported EOF.
            //
            // This is the *only* reliable place to finish the track: JDA calls
            // provide20MsAudio() only while canProvide() returns true, so once
            // the buffer drains JDA stops asking and the check inside
            // provide20MsAudio() can never run. Leaving the transition there
            // meant "playing, buffer empty, endOfStream set" forever: silence,
            // no onTrackEnd(), so the queue never advanced and the bot sat in
            // the channel doing nothing.
            if (endOfStream.get()) {
                handleEndOfStream();
            }

            return false;
        }

        // Hysteresis: only advertise audio once enough is buffered to survive a
        // hiccup, then keep going until the buffer really drains. Only the very
        // first start of a track waits - a restart continues mid-stream.
        // A track that reached EOF before PRESTART_FRAMES were buffered (very
        // short clip) must still play its remaining tail and end normally,
        // otherwise it would never start and never advance.
        if (audible.get() || buffer.bufferedFrames() >= PRESTART_FRAMES
                || (endOfStream.get() && !buffer.isEmpty())) {
            started.set(true);
            lastProgressAt.set(System.currentTimeMillis());

            return !buffer.isEmpty();
        }

        // EOF with nothing ever buffered (FFmpeg produced no audio at all):
        // report the end so the queue advances instead of hanging silent.
        if (endOfStream.get()) {
            handleEndOfStream();
        }

        return false;
    }

    @Override
    public ByteBuffer provide20MsAudio() {
        ByteBuffer frame = buffer.pollFrame();

        if (frame != null) {
            // JDA's non-Opus encoder (AudioConnection#encodeToOpus) reads the
            // samples as big-endian: `(firstByte << 8) | secondByte`, indexing
            // the backing array and ignoring ByteBuffer.order() entirely. It
            // must therefore stay BIG_ENDIAN, matching FFmpeg's s16be output.
            // Byte order is irrelevant to JDA, but setting it explicitly keeps
            // the buffer honest for anything else that may read it.
            frame.order(ByteOrder.BIG_ENDIAN);
            audible.set(true);
            lastProgressAt.set(System.currentTimeMillis());

            // One frame = FRAME_MS of audio that is now on its way to Discord,
            // which is exactly what the position clock has to follow.
            playedFrames.incrementAndGet();

            return frame;
        }

        // Empty buffer: either FFmpeg is still starting up, or the track ended
        // and its buffered tail has been played out.
        if (endOfStream.get()) {
            handleEndOfStream();
        }

        return null;
    }

    @Override
    public boolean isOpus() {
        return false;
    }

    /*
     * ============================================================
     * Playback controls
     * ============================================================
     */

    /**
     * Starts pumping an already running FFmpeg stdout into the play buffer and
     * enables transmission. Non-blocking.
     *
     * <p>
     * Two situations arrive here and they must behave differently:
     * <ul>
     * <li>a new track (buffer was closed by {@link #stop()}) - it is reopened
     * and {@code audible} is cleared, so the first start waits for the
     * pre-buffer;</li>
     * <li>a restart of the same track (seek, volume, filter, retry) - the buffer
     * is still open and keeps the audio that is queued or in flight, so the
     * seamless switch and the {@code audible} flag are preserved and the
     * watchdog keeps trusting the output instead of waiting for a pre-buffer.</li>
     * </ul>
     *
     * @param ffmpegStdout process stdout configured for raw PCM
     * @param seekOffsetMs audio position in ms this stream logically begins at
     */
    public void startFfmpeg(InputStream ffmpegStdout, long seekOffsetMs) {
        if (ffmpegStdout == null) {
            throw new IllegalArgumentException("ffmpegStdout cannot be null");
        }

        // New generation: any in-flight pump exits on its next iteration.
        //
        // Pre-increment, not post-increment. The pump is handed `generation`
        // and repeatedly checks `isCurrent(generation)`, which compares it to
        // `playerGeneration`. With `playerGeneration++` the local would hold
        // the OLD value while the field jumps to old+1, so the very first
        // isCurrent() check inside pump() would be false and the pump would
        // return before reading a single byte. That is exactly the "bot says
        // Playing but is silent" bug: no frames ever reach the buffer, so
        // canProvide() stays false and JDA sends silence forever.
        long generation = ++playerGeneration;

        boolean continuous = buffer.isOpen();

        if (!continuous) {
            // stop() closed the buffer; each new track needs an open one again
            buffer.reopen();
            audible.set(false);
            producedAudio.set(false);
            announced.set(false);
        }

        // opened before playing is set, so a pump start can never observe the
        // buffer closed (which would end it immediately) and resurrect a track
        endOfStream.set(false);

        // A restart continues an already running stream, so it must not wait for
        // the pre-buffer again (the queued audio would be cut by a hole). A new
        // track, however, has to let canProvide() observe PRESTART_FRAMES of
        // hysteresis before it advertises audio, even though the buffer was just
        // reopened and is therefore "open": setting this to `continuous` is only
        // correct for the restart case.
        started.set(continuous && audible.get());
        baseOffsetMs.set(seekOffsetMs);
        playedFrames.set(0L);

        long now = System.currentTimeMillis();

        trackStartedAt.set(now);
        // Keep the watchdog's idle baseline frozen while paused, so a restart
        // that races a pause is not later mistaken for a stall.
        pausedAt.set(paused.get() ? now : 0L);
        lastProgressAt.set(now);

        // A pause that raced this start must not be undone by it (seek/filter
        // are rejected while paused, but a restart can still overlap a pause).
        playing.set(!paused.get());

        // Arm the watchdog here instead of in every caller: a restart re-arms it
        // for the same generation (idempotent through watchdogArmed) and a new
        // track arms it for its own generation.
        startStallWatchdog(STALL_TIMEOUT_MS);

        try {
            AudioExecutors.runFfmpeg(() -> pump(ffmpegStdout, generation)).whenComplete((ignored, error) -> {
                if (error != null) {
                    if (generation != playerGeneration) {
                        // superseded: the replacement track owns the output now
                        return;
                    }

                    LOGGER.error("PCM pump failed for guild {}", guildId, error);
                    listener.onPlaybackError("⚠️ Error reading the audio stream.");
                    endOfStream.set(true);
                }
            });
        } catch (RuntimeException e) {
            // the FFmpeg pool is saturated or shut down; nothing will ever fill
            // the buffer, so fail the track right away instead of letting the
            // watchdog wait for it.
            LOGGER.error("Cannot start the PCM pump for guild {}", guildId, e);
            listener.onPlaybackError("⚠️ Error reading the audio stream.");
            endOfStream.set(true);
        }
    }

    /**
     * Producer side: reads FFmpeg stdout into the ring buffer.
     *
     * <p>
     * Runs on {@link AudioExecutors#ffmpeg()}. It blocks on {@code read()} only
     * here - never on JDA's audio thread - and exits as soon as a newer
     * generation starts or the handler is stopped.
     *
     * @param pcm        FFmpeg stdout
     * @param generation player generation this pump belongs to
     */
    private void pump(InputStream pcm, long generation) {
        try {
            while (isCurrent(generation)) {
                byte[] frame = buffer.acquire(ACQUIRE_TIMEOUT_MS);

                if (frame == null) {
                    if (!isCurrent(generation)) {
                        break;
                    }

                    // the consumer released nothing for a while although audio
                    // is playing: everything is queued, just keep waiting
                    continue;
                }

                int read;

                try {
                    read = fillFrame(pcm, frame, generation);
                } catch (IOException e) {
                    if (isCurrent(generation)) {
                        LOGGER.debug("FFmpeg stdout closed for guild {}", guildId, e);
                    }

                    break;
                }

                // A newer generation may have taken over while this read was in
                // flight: hand the frame to its pump instead of publishing
                // audio that no longer matches the playing stream.
                if (!isCurrent(generation)) {
                    buffer.release(frame);

                    break;
                }

                // fillFrame() only returns a short count at true EOF, i.e. the
                // final partial frame of the track.
                if (read > 0 && read < FRAME_BYTES) {
                    // last partial frame of a track: pad with silence so Discord
                    // always receives exactly 20 ms of s16be stereo
                    Arrays.fill(frame, read, FRAME_BYTES, (byte) 0);
                    read = FRAME_BYTES;
                }

                if (read < 0) {
                    // EOF: let the consumer play out the already buffered tail.
                    buffer.release(frame);
                    endOfStream.set(true);

                    return;
                }

                if (!buffer.publish(frame, read)) {
                    return;
                }

                producedAudio.set(true);

                // Announce only once real audio exists. startCurrent() used to
                // do this immediately after spawning FFmpeg, so a URL that died
                // on the first byte still produced a misleading "Playing ..."
                // followed by an instant "No more songs in the queue!".
                if (announced.compareAndSet(false, true)) {
                    listener.onTrackStart(null);
                }

                lastProgressAt.set(System.currentTimeMillis());
            }
        } finally {
            // the replacement stream owns its own pipe; closing ours unblocks a
            // thread that no longer belongs to the playing track
            closeQuietly(pcm);

            LOGGER.debug("PCM pump for guild {} finished (generation {})", guildId, generation);
        }
    }

    /**
     * Fills one whole 20 ms frame from FFmpeg's stdout.
     *
     * <p>
     * A single {@code readNBytes(frame, 0, FRAME_BYTES)} call is <b>not</b>
     * enough: {@code readNBytes} returns as soon as the first {@code read()}
     * returns, and that {@code read()} may legally return {@code 0} (it does on
     * a socket/pipe whose data has not arrived yet, which is exactly what a
     * YouTube stream looks like for the first moments of a track). The old code
     * treated that {@code 0} as EOF, set {@code endOfStream} and returned, so the
     * buffer stayed empty forever: the bot announced "Playing" but no audio was
     * ever produced. A short read in the middle of a track would also have
     * desynchronised the stereo sample pairs.
     *
     * <p>
     * This loop keeps reading until the frame is full, the generation is
     * superseded or grows stale, or the stream really ends.
     *
     * @param pcm        FFmpeg stdout
     * @param frame      destination, exactly {@link #FRAME_BYTES} long
     * @param generation player generation this pump belongs to
     * @return {@link #FRAME_BYTES} when the frame is full, a smaller positive
     *         count on the final partial frame, or -1 at end of stream
     * @throws IOException if the pipe itself fails
     */
    private int fillFrame(InputStream pcm, byte[] frame, long generation) throws IOException {
        int total = 0;

        while (total < FRAME_BYTES) {
            int read = pcm.read(frame, total, FRAME_BYTES - total);

            if (read < 0) {
                // end of stream: -1 is the only real EOF signal
                return total == 0 ? -1 : total;
            }

            total += read;

            if (total < FRAME_BYTES) {
                // 0 bytes or a partial frame: an empty read must not be mistaken
                // for EOF, but a superseded pump must not keep looping either
                if (!isCurrent(generation)) {
                    return total;
                }
            }
        }

        return FRAME_BYTES;
    }

    private boolean isCurrent(long generation) {
        return playerGeneration == generation
                && playing.get()
                && !Thread.currentThread().isInterrupted();
    }

    private static void closeQuietly(InputStream pcm) {
        try {
            pcm.close();
        } catch (IOException ignored) {
            // the process is being destroyed anyway
        }
    }

    /**
     * Stops playback and invalidates the pump. Never blocks.
     *
     * <p>
     * The FFmpeg process itself is released by
     * {@link #attachStream(Process)} ({@code null} to just close it): a restart
     * must call {@code stop(); attachStream(null);} before spawning the
     * replacement, otherwise the old process stays registered against a dead
     * generation while the new one is attached.
     *
     * <p>
     * The pump is invalidated <em>before</em> the buffer is closed, so a pump
     * that was just released by the consumer cannot slip one more frame into a
     * buffer that is about to be closed (those frames would never play).
     */
    public void stop() {
        playing.set(false);
        paused.set(false);
        pausedAt.set(0L);
        started.set(false);
        endOfStream.set(false);

        // invalidate the pump before touching the buffer or the stream
        playerGeneration++;

        buffer.close();

        FfmpegStream previous = stream.getAndSet(null);

        if (previous != null) {
            previous.close();
        }

        trackStartedAt.set(0L);
        baseOffsetMs.set(0L);
        playedFrames.set(0L);
        lastProgressAt.set(0L);
    }

    /**
     * Stops the current FFmpeg <b>without</b> losing the audio that is queued,
     * for a seek, volume change or filter change on the same track.
     *
     * <p>
     * Unlike {@link #stop()} this keeps the buffer open and playing: the frames
     * already handed to JDA and the frames queued for it keep flowing while the
     * replacement process is spawned, so the switch is seamless, and the stall
     * watchdog is told that a restart is in flight instead of running while
     * nothing is producing audio.
     *
     * <p>
     * The caller must finish the restart with
     * {@link #attachStream(Process)} + {@link #startFfmpeg(InputStream, long)}
     * followed by {@link #finishRestart()}, or abort it with
     * {@link #finishRestart()}.
     */
    public void beginRestart() {
        // in-flight seek: only from a command thread, never from the audio thread
        restarting.set(true);

        // invalidate the pump first, it must not publish stale audio anymore
        playerGeneration++;

        FfmpegStream previous = stream.getAndSet(null);

        if (previous != null) {
            previous.close();
        }

        endOfStream.set(false);
        started.set(true);
        playing.set(!paused.get());
        lastProgressAt.set(System.currentTimeMillis());
    }

    /**
     * Clears the restart marker set by {@link #beginRestart()}. Idempotent, so a
     * failed restart can always call it in a {@code finally} block.
     */
    public void finishRestart() {
        restarting.set(false);
        lastProgressAt.set(System.currentTimeMillis());
    }

    /**
     * @return true while a seek/volume/filter restart is being prepared
     */
    public boolean isRestarting() {
        return restarting.get();
    }

    public void pause() {
        if (paused.compareAndSet(false, true)) {
            pausedAt.set(System.currentTimeMillis());
        }
    }

    public void resume() {
        if (paused.compareAndSet(true, false)) {
            long pausedSince = pausedAt.getAndSet(0L);

            // Position itself comes from played frames, so a pause freezes it
            // automatically. Only the watchdog's idle baseline needs a nudge:
            // the pause was not a lack of progress.
            lastProgressAt.set(System.currentTimeMillis());

            if (pausedSince > 0L) {
                trackStartedAt.updateAndGet(
                        startedAt -> startedAt == 0L ? 0L : startedAt + (System.currentTimeMillis() - pausedSince));
            }
        }
    }

    public boolean isPlaying() {
        return playing.get();
    }

    /**
     * @return true if the current FFmpeg process already produced at least one
     *         PCM frame; false means the stream ended without any audio and must
     *         be treated as a broken URL rather than a finished track
     */
    public boolean hasProducedAudio() {
        return producedAudio.get();
    }

    /**
     * @return generation of the stream the handler is currently on; it changes
     *         on every stop, restart and new FFmpeg start, so a delayed EOF
     *         callback can detect that a newer track already took over
     */
    public long currentGeneration() {
        return playerGeneration;
    }

    public boolean isPaused() {
        return paused.get();
    }

    public String getGuildId() {
        return guildId;
    }

    public PlaybackSession getSession() {
        return session;
    }

    /**
     * Current playback position in whole seconds.
     *
     * <p>
     * The position is the seek offset plus the audio that was actually handed
     * to Discord ({@link #playedFrames}), <b>not</b> wall-clock time since
     * FFmpeg was spawned. Wall clock counted the FFmpeg/stream startup latency
     * of a new track as playback, so after a slow start {@code !filter},
     * {@code !seek} and {@code !volume} resumed several seconds ahead of the
     * audio the user was hearing. Frame counting also freezes while paused and
     * ignores buffered-but-not-yet-played audio.
     *
     * <p>
     * After a track reaches EOF the counter is frozen in
     * {@link #handleEndOfStream()}, so this keeps returning the position where
     * playback stopped instead of counting up forever.
     *
     * @return position in seconds, or 0 when nothing was ever played
     */
    public int getPlayingTime() {
        long playedMs = baseOffsetMs.get() + playedFrames.get() * FRAME_MS;

        // Floor, not ceil: a restart seeks to this value, and rounding up would
        // skip up to a second of audio the user had not heard yet.
        return (int) (playedMs / 1000L);
    }

    /**
     * Registers the newly started FFmpeg process and immediately closes the
     * previous one. Passing {@code null} only releases the current process.
     *
     * <p>
     * This is the single place that owns the process lifecycle: {@link #stop()}
     * bumps the generation but deliberately does not touch the stream, so a
     * superseded process can only be released here (or by the next attach).
     * The stream is tagged with the generation it was spawned for, never with
     * whatever {@link #playerGeneration} happens to be by then.
     *
     * @param process the newly started process, or null to release the current one
     */
    public void attachStream(Process process) {
        attachStream(process, null);
    }

    /**
     * Same as {@link #attachStream(Process)}, additionally registering the
     * producer process (yt-dlp) that feeds FFmpeg's stdin in pipe mode, so it
     * is destroyed together with FFmpeg when the stream is replaced or stopped.
     *
     * @param process the newly started FFmpeg process, or null to release the current one
     * @param source  producer feeding FFmpeg's stdin, or null in direct-input mode
     */
    public void attachStream(Process process, Process source) {
        FfmpegStream next = (process == null)
                ? null
                : new FfmpegStream(process, process.getInputStream(), playerGeneration, source);
        FfmpegStream previous = stream.getAndSet(next);

        if (previous != null) {
            previous.close();
        }
    }

    /**
     * @return the live FFmpeg process handle, or null
     */
    public FfmpegStream currentStream() {
        return stream.get();
    }

    /**
     * Restarts the stall watchdog.
     *
     * <p>
     * A dead FFmpeg (killed upstream, network gone) closes neither stdout nor
     * the process cleanly, so playback would silently freeze. The watchdog
     * samples the buffer fill and the byte counter on the timer pool and reports
     * a stall to the listener when FFmpeg stopped producing while the consumer
     * still wants data.
     *
     * <p>
     * Every new track calls this again; the previous watchdog for the same
     * generation is superseded by the generation check. The probe re-arms
     * itself, so a seek/volume/filter restart can never stack a second timer
     * next to the one that is still running.
     *
     * @param timeoutMs how long to wait without progress before reporting a stall
     */
    public void startStallWatchdog(long timeoutMs) {
        probeStall(playerGeneration, timeoutMs);
    }

    /**
     * One watchdog sample, re-armed while its generation keeps running.
     *
     * <p>
     * "Buffer empty" alone is not a stall: during a seek/volume/filter restart
     * the replacement FFmpeg needs about a second to spawn, and the buffer is
     * legitimately empty until it does. The real signal is the absence of
     * <em>progress</em>, so a sample only reports a stall when nothing moved for
     * the whole window - no frame published by the pump and no frame consumed by
     * JDA - while a live stream is attached and no restart is in flight.
     */
    private void probeStall(long generation, long timeoutMs) {
        AudioExecutors.timer().schedule(() -> {
            if (generation != playerGeneration || !playing.get() || paused.get() || restarting.get()) {
                return;
            }

            FfmpegStream live = stream.get();

            // No stream attached yet (teardown of a seek/filter restart in
            // flight) or EOF already reported: this is not a stall.
            if (endOfStream.get() || live == null || !live.process().isAlive()) {
                return;
            }

            long now = System.currentTimeMillis();
            long idleSince = Math.max(lastProgressAt.get(), trackStartedAt.get());

            // An empty buffer before the consumer started is the normal FFmpeg
            // start-up window (playback only begins after PRESTART_FRAMES), not
            // a stall: the timeout has not elapsed for this stream yet.
            if (!started.get() || now - idleSince < timeoutMs) {
                return;
            }

            // nothing published and nothing consumed for a full timeout window
            LOGGER.warn("Playback stalled in guild {} ({} frames buffered, idle {} ms)",
                    guildId, buffer.bufferedFrames(), now - idleSince);

            listener.onPlaybackError("⚠️ **Playback stalled, skipping the song.**");

            stop();
            listener.onTrackEnd(null);
        }, timeoutMs, TimeUnit.MILLISECONDS);

        // re-arm while the same generation keeps running
        AudioExecutors.timer().schedule(() -> {
            if (generation == playerGeneration && playing.get()
                    && watchdogArmed.compareAndSet(false, true)) {
                probeStall(generation, timeoutMs);
            }
        }, Math.max(250L, timeoutMs / 4), TimeUnit.MILLISECONDS);
    }

    /**
     * Full teardown, used when the queue is discarded.
     */
    public void destroy() {
        stop();
    }

    /** Called on JDA's audio thread when the buffered tail has been consumed. */
    private void handleEndOfStream() {
        if (!endOfStream.compareAndSet(true, false)) {
            return;
        }

        playing.set(false);
        started.set(false);

        // Freeze the position at the audio that really played. Clearing it
        // would lose the end position; leaving the counter running makes
        // getPlayingTime() keep counting long after the track finished, which
        // seek and filter would then use as a resume point.
        trackStartedAt.set(0L);
        baseOffsetMs.set(baseOffsetMs.get() + playedFrames.get() * FRAME_MS);
        playedFrames.set(0L);
        pausedAt.set(0L);

        listener.onTrackEnd(null);
    }
}
