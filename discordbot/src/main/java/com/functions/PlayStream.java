package com.functions;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import com.AudioClasses.Filter;
import com.AudioClasses.Queue;
import com.AudioClasses.Queues;
import com.AudioClasses.Song;
import com.audio.AudioExecutors;
import com.audio.Notifier;
import com.audio.PlaybackSession;
import com.audio.SessionListener;
import com.utils.MyAudioSendHandler;
import com.utils.SongType;
import com.utils.Utils;
import com.utils.YoutubeUtils;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.audio.hooks.ConnectionListener;
import net.dv8tion.jda.api.audio.hooks.ConnectionStatus;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.managers.AudioManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Per-guild playback orchestrator.
 *
 * <p>
 * Owns the {@link MyAudioSendHandler} and reacts to its
 * {@link SessionListener} callbacks. Nothing here blocks a Discord gateway
 * thread: URL resolution, FFmpeg spawning and queue advancement all run on
 * {@link AudioExecutors}.
 *
 * <p>
 * Concurrency rules:
 * <ul>
 * <li>{@link #advancing} guarantees at most one track transition at a time, so
 * a natural EOF racing a {@code !skip} cannot advance twice.</li>
 * <li>Every asynchronous step checks its {@link PlaybackSession}, so work
 * belonging to a discarded queue stops instead of touching a dead session.</li>
 * <li>FFmpeg processes are registered with the handler through
 * {@link MyAudioSendHandler#attachStream(Process)}, which closes the previous
 * one - no process outlives its track.</li>
 * </ul>
 */
public class PlayStream implements SessionListener {
    private static final Logger LOGGER = LogManager.getLogger(PlayStream.class);

    /** Seconds to wait with an empty queue before leaving the voice channel. */
    private static final int LEAVE_DELAY_SECONDS = 60;

    /** How often a broken track is retried with a freshly minted URL. */
    private static final int MAX_STREAM_RETRIES = 3;

    /** How long the voice handshake may take before playback is abandoned. */
    private static final long VOICE_CONNECT_TIMEOUT_MS = 15_000L;

    private final JDA jda;
    private final String guildId;
    private final Queue queue;
    private final Notifier notifier;
    private final PlaybackSession session;
    private final MyAudioSendHandler handler;

    private final AtomicBoolean advancing = new AtomicBoolean(false);
    private final AtomicInteger retries = new AtomicInteger();

    /** Song currently owned by FFmpeg, used by the listener callbacks. */
    private volatile Song current;

    /** Active audio filter; applied to the next FFmpeg start. */
    private volatile Filter filter;

    /**
     * True when the current track's direct stream URL was rejected and playback
     * must fall back to downloading through the yt-dlp pipe.
     */
    private volatile boolean pipeFallback;

    private PlayStream(JDA jda, Queue queue, PlaybackSession session, MessageReceivedEvent message) {
        this.jda = jda;
        this.guildId = queue.getGuildId();
        this.queue = queue;
        this.notifier = Notifier.of(message);
        this.session = session;
        this.handler = new MyAudioSendHandler(guildId, session, this);
    }

    /**
     * Publishes this orchestrator to the queue and wires its send handler.
     *
     * <p>
     * Split from the constructor so {@link #playStream} can first arbitrate
     * ownership with {@link Queue#claimPlayback(PlayStream)}: a losing
     * orchestrator must never become visible to the queue.
     */
    private void publish() {
        queue.setAudioHandler(handler);
    }

    /**
     * Connects to voice if needed and starts (or joins) playback for a guild.
     *
     * <p>
     * Must be called from a Discord event thread: only the JDA connection setup
     * happens here, all blocking work is dispatched to
     * {@link AudioExecutors}.
     *
     * @param jda     the bot instance
     * @param queue   the guild queue, already holding at least one song
     * @param message the triggering command
     * @return the orchestrator attached to the queue
     */
    public static PlayStream playStream(JDA jda, Queue queue, MessageReceivedEvent message) {
        PlayStream existing = queue.getPlayback();

        if (existing != null && existing.isUsable()) {
            return existing;
        }

        AudioManager audioManager = message.getGuild().getAudioManager();
        AudioChannel channel = Utils.resolveVoiceChannel(message);

        if (!audioManager.isConnected()) {
            if (channel == null) {
                queue.getNotifier().send("⚠️ **You have to be in a voice channel first!**");

                return null;
            }

            // Do not claim "Joined" (or start FFmpeg) when the bot can never
            // actually join: the old code announced the join before the voice
            // handshake and started playback immediately, so a missing
            // Connect/Speak permission left it "playing" forever, outside the
            // channel, with the queue still alive.
            if (!canConnectAndSpeak(channel)) {
                LOGGER.warn("Missing voice permissions in guild {} for channel {}", queue.getGuildId(),
                        channel.getId());

                queue.setAcceptingRequests(false);
                queue.getNotifier().send("⚠️ **I don't have permission to join or speak in `"
                        + channel.getName() + "`!**");
                Queues.removeQueue(queue.getGuildId(), queue);

                return null;
            }
        }

        PlaybackSession session = queue.newSession();
        PlayStream stream = new PlayStream(jda, queue, session, message);

        // lost the arbitration against a concurrent !play: leave it running
        if (!queue.claimPlayback(stream)) {
            LOGGER.debug("Playback already owned by another session in guild {}", queue.getGuildId());

            session.cancel();

            return queue.getPlayback();
        }

        stream.publish();

        audioManager.setSendingHandler(stream.handler);

        if (audioManager.isConnected()) {
            stream.start();

            return stream;
        }

        if (channel == null) {
            // The bot lost its connection between the two checks and the
            // author's channel is no longer resolvable.
            stream.abortJoin("⚠️ **I couldn't join the voice channel.**");

            return null;
        }

        queue.setAudioChannel(channel);
        stream.connectAndStart(audioManager, channel);

        return stream;
    }

    /**
     * @param channel target voice channel
     * @return true if the bot may connect to and speak in it
     */
    private static boolean canConnectAndSpeak(AudioChannel channel) {
        return channel.getGuild().getSelfMember()
                .hasPermission(channel, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
    }

    /**
     * Opens the voice connection and only starts playback once JDA reports it as
     * established.
     *
     * <p>
     * Starting FFmpeg before {@link ConnectionStatus#CONNECTED} was the other
     * half of the "bot says Playing but never entered the channel" bug: JDA
     * never polls the send handler while disconnected, the buffer filled up and
     * blocked, and the stall watchdog intentionally ignores that state because
     * no audio was ever supposed to play yet. Waiting for the handshake (with a
     * bounded timeout) makes that state impossible: either playback starts in
     * the channel or it is torn down with a clear error.
     *
     * @param audioManager the guild audio manager
     * @param channel      channel to connect to
     */
    private void connectAndStart(AudioManager audioManager, AudioChannel channel) {
        AtomicBoolean settled = new AtomicBoolean(false);

        ConnectionListener listener = new ConnectionListener() {
            @Override
            public void onStatusChange(ConnectionStatus status) {
                // A newer !play or !disconnect owns the guild now: never touch
                // its listener or connection from this stale attempt.
                if (session.isCancelled()) {
                    return;
                }

                if (status == ConnectionStatus.CONNECTED) {
                    if (settled.compareAndSet(false, true)) {
                        audioManager.setConnectionListener(null);
                        notifier.send("**👍 Joined** `" + channel.getName() + "`");
                        start();
                    }
                } else if (isConnectionFailure(status)) {
                    if (settled.compareAndSet(false, true)) {
                        audioManager.setConnectionListener(null);
                        audioManager.closeAudioConnection();
                        abortJoin("⚠️ **I couldn't join `" + channel.getName() + "`** (`" + status + "`).");
                    }
                }
            }
        };

        audioManager.setConnectionListener(listener);

        try {
            audioManager.openAudioConnection(channel);
        } catch (Exception e) {
            LOGGER.error("Failed to open the voice connection in guild {}", guildId, e);

            if (settled.compareAndSet(false, true)) {
                audioManager.setConnectionListener(null);
                abortJoin("⚠️ **I couldn't join the voice channel.**");
            }

            return;
        }

        // The handshake may complete before the listener sees the transition.
        if (audioManager.isConnected() && settled.compareAndSet(false, true)) {
            audioManager.setConnectionListener(null);
            notifier.send("**👍 Joined** `" + channel.getName() + "`");
            start();

            return;
        }

        AudioExecutors.timer().schedule(() -> {
            // Do not tear down a connection a newer session has taken over.
            if (session.isCancelled()) {
                return;
            }

            if (settled.compareAndSet(false, true)) {
                audioManager.setConnectionListener(null);
                audioManager.closeAudioConnection();
                abortJoin("⚠️ **I couldn't join `" + channel.getName() + "` in time.**");
            }
        }, VOICE_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
    }

    /**
     * @param status connection status reported by JDA
     * @return true for statuses that mean the connection attempt is over and
     *         cannot recover on its own
     */
    private static boolean isConnectionFailure(ConnectionStatus status) {
        switch (status) {
            case DISCONNECTED_LOST_PERMISSION:
            case DISCONNECTED_CHANNEL_DELETED:
            case DISCONNECTED_REMOVED_FROM_GUILD:
            case DISCONNECTED_KICKED_FROM_CHANNEL:
            case DISCONNECTED_REMOVED_DURING_RECONNECT:
            case DISCONNECTED_AUTHENTICATION_FAILURE:
            case ERROR_LOST_CONNECTION:
            case ERROR_CANNOT_RESUME:
            case ERROR_WEBSOCKET_UNABLE_TO_CONNECT:
            case ERROR_UNSUPPORTED_ENCRYPTION_MODES:
            case ERROR_UDP_UNABLE_TO_CONNECT:
            case ERROR_CONNECTION_TIMEOUT:
                return true;
            default:
                return false;
        }
    }

    /**
     * Tears down a playback that could not reach the voice channel: cancels the
     * session (stops background playlist loading), releases FFmpeg and removes
     * the half-started queue so it does not linger as "Playing" with no audio.
     *
     * @param message error shown to the user
     */
    private void abortJoin(String message) {
        queue.setAcceptingRequests(false);
        session.cancel();
        handler.stop();

        Guild guild = jda.getGuildById(guildId);

        if (guild != null && guild.getAudioManager().getSendingHandler() == handler) {
            guild.getAudioManager().setSendingHandler(null);
        }

        notifier.send(message);
        Queues.removeQueue(guildId, queue);
    }

    /**
     * @return true if this orchestrator still drives a live session
     */
    public boolean isUsable() {
        return !session.isCancelled() && handler.getSession() == session;
    }

    /** Kicks off the first track without blocking the caller. */
    private void start() {
        AudioExecutors.supplyIo(() -> {
            if (!session.isCancelled()) {
                startFirstTrack();
            }

            return null;
        });
    }

    /*
     * ============================================================
     * Track advancement
     * ============================================================
     */

    /**
     * Starts the first track of a queue that has no FFmpeg running yet.
     *
     * <p>
     * The song is already at index 0 (the queue was just created), so nothing is
     * removed here.
     */
    private void startFirstTrack() {
        if (!advancing.compareAndSet(false, true)) {
            return;
        }

        try {
            retries.set(0);
            current = null;
            pipeFallback = false;

            if (queue.getCurrentSong() == null) {
                finishQueue(false);

                return;
            }

            startCurrent(0L);
        } catch (Exception e) {
            LOGGER.error("Failed to start playback in guild {}", guildId, e);
            notifier.send("⚠️ **Error starting the next song.**");
            finishQueue(true);
        } finally {
            advancing.set(false);
        }
    }

    /**
     * Drops the finished track and starts the following one.
     *
     * <p>
     * This is the only place that calls {@link Queue#removeFirstSong()}, so a
     * natural EOF, a {@code !skip} and a failed track can never remove two
     * entries for one transition. Runs off-thread: yt-dlp may need to mint a
     * fresh stream URL.
     *
     * @param withError true when the finished track did not end normally
     */
    private void advance(boolean withError) {
        if (!advancing.compareAndSet(false, true)) {
            return;
        }

        try {
            retries.set(0);
            current = null;
            pipeFallback = false;

            // Stop only after winning the transition CAS. Stopping before it
            // (as skip() and onTrackEnd() used to do) let the loser of a
            // natural-EOF / !skip race kill the fresh FFmpeg the winner had
            // just started, leaving the next track silent.
            handler.stop();

            Song next = queue.removeFirstSong();

            if (next == null) {
                finishQueue(withError);

                return;
            }

            startCurrent(0L);
        } catch (Exception e) {
            LOGGER.error("Failed to advance the queue in guild {}", guildId, e);
            finishQueue(true);
        } finally {
            advancing.set(false);
        }
    }

    /**
     * Spawns FFmpeg for the current song and hands its output to the handler.
     *
     * <p>
     * This is the "new track" path: the handler's buffer was closed by
     * {@link MyAudioSendHandler#stop()} and is reopened here, so the first
     * frames wait for the pre-buffer. A seek/volume/filter restart of the same
     * track must go through {@link #restartCurrent(long)} instead, otherwise the
     * audio that is already queued for Discord would be thrown away.
     *
     * @param seekSeconds resume position, 0 for the start
     */
    private void startCurrent(long seekSeconds) {
        Song song = queue.getCurrentSong();

        if (song == null) {
            finishQueue(false);

            return;
        }

        current = song;

        try {
            Pipeline pipeline;

            if (usePipeForCurrent(song)) {
                // The direct URL failed earlier for this track: let yt-dlp own
                // extraction and download and pipe the result into FFmpeg.
                pipeline = spawnPipeline(song, (int) seekSeconds);
            } else {
                String streamUrl = resolveDirectStreamUrl(song);

                if (streamUrl == null) {
                    LOGGER.error("No usable stream URL for {}", song.getTitle());
                    handleBrokenTrack(song);

                    return;
                }

                pipeline = new Pipeline(spawn(streamUrl, (int) seekSeconds), null);
            }

            handler.attachStream(pipeline.ffmpeg(), pipeline.producer());
            // startFfmpeg() re-arms the stall watchdog for this generation; it
            // also announces the track once the first PCM frame is buffered
            handler.startFfmpeg(pipeline.ffmpeg().getInputStream(), seekSeconds * 1000L);
        } catch (IOException e) {
            LOGGER.error("Failed to start FFmpeg for {}", song.getTitle(), e);
            handleBrokenTrack(song);
        }
    }

    /**
     * Restarts FFmpeg for the <em>current</em> song without stopping playback,
     * used by seek, volume change and filter change.
     *
     * <p>
     * Unlike {@link #startCurrent(long)} this never announces the track again,
     * never touches the queue position bookkeeping beyond the seek offset and
     * leaves the buffer open, so the audio already queued for Discord bridges the
     * spawn window of the replacement process. The restart marker set by
     * {@link MyAudioSendHandler#beginRestart()} is always cleared, also when the
     * replacement cannot be started.
     *
     * @param seekSeconds absolute position in seconds
     * @return true if the replacement process was started and handed over
     */
    private boolean restartCurrent(long seekSeconds) {
        Song song = current;

        if (song == null) {
            handler.finishRestart();

            return false;
        }

        try {
            // The replacement position is absolute, so the offset accumulated by
            // earlier seeks is replaced instead of added to.
            Pipeline pipeline;

            if (usePipeForCurrent(song)) {
                pipeline = spawnPipeline(song, (int) seekSeconds);
            } else {
                String streamUrl = resolveDirectStreamUrl(song);

                if (streamUrl == null) {
                    LOGGER.error("No usable stream URL for {} while restarting", song.getTitle());
                    handler.finishRestart();

                    return false;
                }

                pipeline = new Pipeline(spawn(streamUrl, (int) seekSeconds), null);
            }

            handler.attachStream(pipeline.ffmpeg(), pipeline.producer());
            handler.startFfmpeg(pipeline.ffmpeg().getInputStream(), seekSeconds * 1000L);

            return true;
        } catch (IOException e) {
            LOGGER.error("Failed to restart FFmpeg for {} at {}s", song.getTitle(), seekSeconds, e);

            return false;
        } finally {
            // idempotent: also runs on the success path, where it tells the
            // watchdog that the spawn window is over and normal probing resumes
            handler.finishRestart();
        }
    }

    /**
     * Starts an FFmpeg process producing raw PCM on stdout.
     *
     * <p>
     * stderr gets its own pipe drained by a daemon thread that logs it (at
     * error level, since the command runs with {@code -loglevel error}):
     * merging it into stdout with {@code redirectErrorStream(true)} would
     * corrupt the PCM pipe, discarding it made instant failures (HTTP 403
     * from the stream server, bad URL) invisible, and leaving it undrained
     * could fill up and block FFmpeg forever.
     *
     * @param streamUrl   direct media URL
     * @param seekSeconds resume position
     * @return the running process
     * @throws IOException if FFmpeg cannot be started
     */
    private Process spawn(String streamUrl, int seekSeconds) throws IOException {
        String[] cmd = MyAudioSendHandler.buildCommand(streamUrl, seekSeconds, queue.getVolume(), filter);

        ProcessBuilder builder = new ProcessBuilder(cmd);
        builder.redirectError(ProcessBuilder.Redirect.PIPE);

        LOGGER.debug("Starting FFmpeg for guild {}: {}s seek", guildId, seekSeconds);

        Process process = builder.start();
        drainStderr(process, "FFmpeg");

        return process;
    }

    /**
     * A started FFmpeg process plus, in pipe mode, the yt-dlp producer feeding
     * its stdin (null in direct-input mode).
     *
     * @param ffmpeg   the FFmpeg process producing PCM on stdout
     * @param producer yt-dlp download process, or null for direct URL/file input
     */
    private record Pipeline(Process ffmpeg, Process producer) {
    }

    /**
     * @param song the song to check
     * @return true for YouTube/SoundCloud tracks, which can be downloaded
     *         through yt-dlp when a direct stream URL is unavailable or rejected
     */
    private static boolean canUseYtDlpPipe(Song song) {
        return song != null && (song.getType() == SongType.Types.YOUTUBE
                || song.getType() == SongType.Types.SOUNDCLOUD);
    }

    /**
     * @param song the song being started
     * @return true when this track already failed on its direct URL and must be
     *         played through the yt-dlp pipe
     */
    private boolean usePipeForCurrent(Song song) {
        return canUseYtDlpPipe(song) && (pipeFallback || song.isPipeOnly());
    }

    /**
     * Returns a non-expired direct stream URL for the song, minting a fresh one
     * only when the cached one is missing or expired.
     *
     * @param song the song to resolve
     * @return the usable direct URL, or null if extraction failed
     */
    private static String resolveDirectStreamUrl(Song song) {
        String streamUrl = song.getStreamUrl();

        if (streamUrl == null || streamUrl.isBlank() || YoutubeUtils.isStreamUrlExpired(streamUrl)) {
            streamUrl = YoutubeUtils.getStreamUrlByUrl(song.getUrl());

            if (streamUrl == null || streamUrl.isBlank()) {
                return null;
            }

            song.setStreamUrl(streamUrl);
        }

        return streamUrl;
    }

    /**
     * Starts yt-dlp downloading the song to stdout, FFmpeg reading that pipe
     * ({@code pipe:0}), and a copier thread between the two.
     *
     * <p>
     * This is the mode that matches a terminal {@code yt-dlp -f bestaudio <url>}
     * download, which works where extracting a URL for FFmpeg to fetch gets
     * HTTP 403 (PO-token/SABR formats from the default player clients): yt-dlp
     * owns the download protocol, retries, cookies and JS challenges itself,
     * and FFmpeg only demuxes the resulting audio stream.
     *
     * @param song        the song whose page URL yt-dlp should download
     * @param seekSeconds resume position (applied as an output seek)
     * @return the started pipeline, producer included for lifecycle management
     * @throws IOException if either process cannot be started
     */
    private Pipeline spawnPipeline(Song song, int seekSeconds) throws IOException {
        ProcessBuilder producerBuilder = new ProcessBuilder(
                YoutubeUtils.ytDlpDownloadCommand(song.getUrl()));
        producerBuilder.redirectError(ProcessBuilder.Redirect.PIPE);

        LOGGER.debug("Starting yt-dlp pipe for guild {}: {}s seek", guildId, seekSeconds);

        Process producer = producerBuilder.start();
        drainStderr(producer, "yt-dlp");

        String[] cmd = MyAudioSendHandler.buildCommand("pipe:0", seekSeconds, queue.getVolume(), filter, true);

        ProcessBuilder ffmpegBuilder = new ProcessBuilder(cmd);
        ffmpegBuilder.redirectError(ProcessBuilder.Redirect.PIPE);

        Process ffmpeg;

        try {
            ffmpeg = ffmpegBuilder.start();
        } catch (IOException e) {
            producer.destroyForcibly();

            throw e;
        }

        drainStderr(ffmpeg, "FFmpeg");

        Thread copier = new Thread(() -> copyProducerToFfmpeg(producer, ffmpeg), "yt-dlp-pipe-" + guildId);
        copier.setDaemon(true);
        copier.start();

        return new Pipeline(ffmpeg, producer);
    }

    /**
     * Copies the producer's stdout (the downloaded media) into FFmpeg's stdin
     * until EOF, then closes FFmpeg's stdin so it ends the track naturally.
     * Runs on its own daemon thread; a broken pipe (FFmpeg destroyed on
     * stop/skip) terminates the producer.
     *
     * @param producer yt-dlp process writing media to its stdout
     * @param ffmpeg   FFmpeg process reading media from its stdin
     */
    private void copyProducerToFfmpeg(Process producer, Process ffmpeg) {
        try (InputStream in = producer.getInputStream(); OutputStream out = ffmpeg.getOutputStream()) {
            in.transferTo(out);
            out.flush();
        } catch (IOException e) {
            LOGGER.debug("yt-dlp pipe copy ended for guild {}: {}", guildId, e.toString());
        } finally {
            if (producer.isAlive()) {
                producer.destroy();
            }
        }
    }

    /**
     * Drains a process's stderr on a daemon thread and logs each line.
     * Lines are truncated: fatal FFmpeg lines embed the full signed stream
     * URL ("Error opening input file https://..."), flooding the log.
     *
     * @param process the process whose stderr should be drained
     * @param label   short name used in the log prefix
     */
    private void drainStderr(Process process, String label) {
        Thread drain = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;

                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        String text = line.trim();

                        if (text.length() > 300) {
                            text = text.substring(0, 297) + "...";
                        }

                        LOGGER.error("{} (guild {}): {}", label, guildId, text);
                    }
                }
            } catch (IOException ignored) {
                // pipe closed while the process is being destroyed
            }
        }, label.toLowerCase(Locale.ROOT) + "-stderr-" + guildId);

        drain.setDaemon(true);
        drain.start();
    }

    /*
     * ============================================================
     * SessionListener
     * ============================================================
     */

    @Override
    public void onTrackStart(Song song) {
        Song playing = current;

        if (playing == null || session.isCancelled()) {
            return;
        }

        notifier.send("**Playing** 🎶 `" + playing.getTitle() + "` Now!");

        // The track is really producing audio now, so its stream URL has
        // proven itself: only now is it written to the Redis cache. URLs are
        // no longer cached at fetch/search time, which used to leave dead
        // (403) URLs in the cache for the next play of the same song.
        if (!usePipeForCurrent(playing)) {
            Song toCache = playing;

            AudioExecutors.supplyIo(() -> {
                YoutubeUtils.updateCachedStreamUrl(toCache);

                return null;
            });
        }
    }

    @Override
    public void onTrackEnd(Song song) {
        // Capture the stream this callback belongs to before leaving the audio
        // thread: a !skip or a retry can start a new generation while the IO
        // task below is still queued, and that newer stream must not be stopped
        // or advanced by this stale callback.
        long generation = handler.currentGeneration();
        Song ended = current;

        // The buffered tail has been played out; advance off the audio thread.
        AudioExecutors.supplyIo(() -> {
            if (session.isCancelled() || handler.currentGeneration() != generation || ended == null) {
                return null;
            }

            boolean producedAudio = handler.hasProducedAudio();

            if (!producedAudio) {
                // FFmpeg reached EOF without writing a single PCM frame: the
                // direct URL was rejected (typically HTTP 403 on YouTube).
                // Evict that dead URL and immediately fall back to the yt-dlp
                // pipe for this track instead of dropping it or replaying the
                // same rejected URL.
                boolean switchedToPipe = false;

                if (canUseYtDlpPipe(ended) && !usePipeForCurrent(ended)) {
                    pipeFallback = true;
                    switchedToPipe = true;
                    // Keep the metadata cache but remember that this track must
                    // use the yt-dlp pipe; the rejected URL is cleared so it is
                    // not tried again on the next play.
                    YoutubeUtils.markCachedSongForPipe(ended);
                    LOGGER.warn("Direct stream for '{}' produced no audio in guild {}; falling back to yt-dlp pipe",
                            ended.getTitle(), guildId);
                } else {
                    LOGGER.warn("Stream for '{}' produced no audio in guild {}; retrying with a fresh URL",
                            ended.getTitle(), guildId);
                }

                handleBrokenTrack(ended, switchedToPipe);

                return null;
            }

            advance(false);

            return null;
        });
    }

    @Override
    public void onQueueEnd(boolean withError) {
        finishQueue(withError);
    }

    @Override
    public void onPlaybackError(String message) {
        notifier.send(message);
    }

    /*
     * ============================================================
     * Failure handling
     * ============================================================
     */

    /**
     * Handles a track whose stream cannot be resolved: retries with a fresh URL
     * a couple of times, then skips.
     *
     * @param song the failing song
     */
    private void handleBrokenTrack(Song song) {
        handleBrokenTrack(song, false);
    }

    /**
     * Same as {@link #handleBrokenTrack(Song)}, optionally retrying right away
     * (used when switching from a rejected direct URL to the yt-dlp pipe).
     *
     * @param song      the failing song
     * @param immediate true to skip the exponential backoff
     */
    private void handleBrokenTrack(Song song, boolean immediate) {
        if (song == null) {
            advance(true);

            return;
        }

        if (session.isCancelled()) {
            return;
        }

        int attempt = retries.incrementAndGet();

        if (attempt > MAX_STREAM_RETRIES) {
            LOGGER.error("Giving up on {} after {} attempts", song.getTitle(), attempt - 1);

            // Do not leave this song's (dead) stream URL in the Redis cache:
            // evict it so the next play re-extracts instead of replaying the
            // exact URL that just failed every retry.
            YoutubeUtils.evictCachedSong(song);

            notifier.send("⚠️ **Could not play** `" + song.getTitle() + "`. Skipping.");

            advance(true);

            return;
        }

        LOGGER.warn("Retry {}/{} for {}", attempt, MAX_STREAM_RETRIES, song.getTitle());

        AudioExecutors.timer().schedule(
                () -> AudioExecutors.supplyIo(() -> {
                    // the queue was discarded or moved on while we waited:
                    // drop the retry instead of restarting a different song
                    if (session.isCancelled() || queue.getCurrentSong() != song) {
                        return null;
                    }

                    if (!usePipeForCurrent(song)) {
                        String fresh = YoutubeUtils.getStreamUrlByUrl(song.getUrl());

                        if (fresh == null || fresh.isBlank()) {
                            handleBrokenTrack(song);

                            return null;
                        }

                        song.setStreamUrl(fresh);
                    }

                    // Piped (YouTube/SoundCloud) retries need no fresh URL:
                    // startCurrent respawns yt-dlp, which re-extracts and
                    // downloads in one step.

                    if (!advancing.compareAndSet(false, true)) {
                        return null;
                    }

                    try {
                        handler.stop();
                        startCurrent(0L);
                    } finally {
                        advancing.set(false);
                    }

                    return null;
                }),
                // exponential backoff (1s, 2s, 4s): transient yt-dlp/YouTube
                // failures often clear within a few seconds
                immediate ? 0L : (1L << Math.min(attempt - 1, 3)) * 1_000L, TimeUnit.MILLISECONDS);
    }

    /**
     * Ends playback: drops the queue and disconnects after the configured grace
     * period. The delayed task only acts if no newer session re-registered the
     * guild, so a fresh {@code !play} during the delay keeps its queue.
     *
     * @param withError whether the end was caused by a playback failure
     */
    private void finishQueue(boolean withError) {
        // a newer session already took over this guild: never tear it down
        if (session.isCancelled()) {
            return;
        }

        handler.stop();
        session.cancel();

        notifier.send(withError
                ? "**Error playing the last song!**"
                : "**No more songs in the queue!**");

        Queues.removeQueue(guildId, queue);

        AudioExecutors.timer().schedule(() -> {
            try {
                // a newer session re-registered the queue: leave it alone
                if (Queues.getQueue(guildId) != null) {
                    return;
                }

                Guild guild = jda.getGuildById(guildId);

                if (guild == null || guild.getAudioManager().getConnectedChannel() == null) {
                    return;
                }

                guild.getAudioManager().closeAudioConnection();
                guild.getAudioManager().setSendingHandler(null);

                LOGGER.info("Left the voice channel in guild {}", guildId);
            } catch (Exception e) {
                LOGGER.error("Error leaving the voice channel in guild {}", guildId, e);
            }
        }, LEAVE_DELAY_SECONDS, TimeUnit.SECONDS);
    }

    /*
     * ============================================================
     * Controls (called from commands)
     * ============================================================
     */

    /**
     * Skips the current track.
     *
     * @param withError true when the skip is caused by a playback failure
     */
    public void skip(boolean withError) {
        // advance() stops the handler once it wins the transition CAS, so a
        // skip racing a natural EOF cannot kill the winner's new FFmpeg.
        AudioExecutors.supplyIo(() -> {
            advance(withError);

            return null;
        });
    }

    /**
     * Jumps to a queue position and plays it immediately.
     *
     * @param index 1-based position in the upcoming list
     */
    public void gotoIndex(int index) {
        AudioExecutors.supplyIo(() -> {
            if (session.isCancelled()) {
                return null;
            }

            // the jump moves the selected song to index 0 (it replaces the
            // current one), so nothing else may advance concurrently
            if (!advancing.compareAndSet(false, true)) {
                return null;
            }

            try {
                Song selected = queue.gotoSong(index);

                if (selected == null) {
                    notifier.send("⚠️ **Invalid song index.**");

                    return null;
                }

                handler.stop();
                current = null;
                pipeFallback = false;
                startCurrent(0L);
            } finally {
                advancing.set(false);
            }

            return null;
        });
    }

    /**
     * Restarts FFmpeg at a given position of the current track.
     *
     * <p>
     * Guarded by {@link #advancing} so a concurrent EOF cannot advance the
     * queue while the replacement process is being spawned.
     *
     * <p>
     * This restarts the <em>same</em> song, so it goes through
     * {@link MyAudioSendHandler#beginRestart()} + {@link #restartCurrent(long)}
     * rather than {@link MyAudioSendHandler#stop()} + {@link #startCurrent(long)}:
     * the audio already buffered for Discord keeps playing while the replacement
     * FFmpeg spawns, and the watchdog ignores the empty-buffer window.
     *
     * @param seconds absolute position in seconds
     */
    private void restartAt(long seconds) {
        if (!advancing.compareAndSet(false, true)) {
            return;
        }

        try {
            Song playing = queue.getCurrentSong();

            if (session.isCancelled() || playing == null) {
                return;
            }

            long target = Math.max(0L, seconds);

            // Seeking to or past the end makes FFmpeg exit at once (instant EOF)
            // and, because the position clock is absolute, would leave an
            // impossible position behind. Clamp to the last playable second.
            int duration = playing.getDuration();

            if (duration > 0) {
                target = Math.min(target, duration - 1L);
            }

            // Release the old FFmpeg but keep playing: beginRestart() invalidates
            // the pump and closes the old process, while the buffer keeps the
            // audio that is already queued for Discord. handler.stop() would close
            // the buffer as well, cutting a hole into the live audio and - since
            // it leaves "playing + stream + empty buffer" behind - firing the
            // stall watchdog during the whole spawn window. That false positive
            // skipped the song and, on an empty queue, ended playback.
            handler.beginRestart();

            if (!restartCurrent(target)) {
                // The replacement could not be started (dead URL, FFmpeg refused
                // the seek). Treat the track as broken instead of leaving the
                // output silent until the watchdog notices.
                handleBrokenTrack(current);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to restart playback in guild {}", guildId, e);
            handleBrokenTrack(current);
        } finally {
            advancing.set(false);
        }
    }

    /**
     * Seeks within the current track.
     *
     * @param seconds absolute position in seconds
     */
    public void seek(int seconds) {
        AudioExecutors.supplyIo(() -> {
            restartAt(seconds);

            return null;
        });
    }

    /**
     * Restarts FFmpeg at the current position so a volume change takes effect.
     */
    public void restartWithCurrentTime() {
        seek(handler.getPlayingTime());
    }

    /**
     * Applies (or clears) an audio filter, keeping the current position.
     *
     * @param newFilter the filter, or null to remove it
     */
    public void setFilter(Filter newFilter) {
        this.filter = newFilter;

        // getPlayingTime() is absolute (seek offset + frames actually played),
        // so no add-time correction is needed. The old "- 1" compensated for
        // the wall-clock startup drift in the position; with frame-based timing
        // it would rewind the track by a second on every filter toggle.
        seek(handler.getPlayingTime());

        notifier.send(newFilter != null
                ? "✅ **Filter applied:** `" + newFilter.getName() + "`"
                        + (newFilter.isNeedPower() ? " (power: `" + newFilter.getPower() + "`)" : "")
                : "✅ **Filters removed!** Normal playback resumed.");
    }

    /**
     * @return the filter currently applied to playback, or null if none is active
     */
    public Filter getFilter() {
        return filter;
    }

    /**
     * Stops everything and releases the FFmpeg process.
     */
    public void shutdown() {
        // cancel first: listener callbacks must not advance the queue anymore
        session.cancel();
        handler.destroy();
    }

    public MyAudioSendHandler getHandler() {
        return handler;
    }
}