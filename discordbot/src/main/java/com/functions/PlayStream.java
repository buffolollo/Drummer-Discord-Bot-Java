package com.functions;

import java.io.IOException;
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
import com.utils.Utils;
import com.utils.YoutubeUtils;
import net.dv8tion.jda.api.JDA;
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
    private static final int MAX_STREAM_RETRIES = 2;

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

        if (!audioManager.isConnected()) {
            AudioChannel channel = Utils.resolveVoiceChannel(message);

            if (channel == null) {
                queue.getNotifier().send("⚠️ **You have to be in a voice channel first!**");

                return null;
            }

            queue.setAudioChannel(channel);
            audioManager.openAudioConnection(channel);

            Resmessage.send(message, "**👍 Joined** `" + channel.getName() + "`");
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

        stream.start();

        return stream;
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

        String streamUrl = song.getStreamUrl();

        if (streamUrl == null || streamUrl.isBlank()) {
            streamUrl = YoutubeUtils.getStreamUrlByUrl(song.getUrl());

            if (streamUrl == null || streamUrl.isBlank()) {
                LOGGER.error("No usable stream URL for {}", song.getTitle());
                handleBrokenTrack(song);

                return;
            }

            song.setStreamUrl(streamUrl);
        }

        try {
            Process process = spawn(streamUrl, (int) seekSeconds);

            handler.attachStream(process);
            // startFfmpeg() re-arms the stall watchdog for this generation
            handler.startFfmpeg(process.getInputStream(), seekSeconds * 1000L);

            listenerTrackStart(song);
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

        String streamUrl = song.getStreamUrl();

        if (streamUrl == null || streamUrl.isBlank()) {
            streamUrl = YoutubeUtils.getStreamUrlByUrl(song.getUrl());

            if (streamUrl == null || streamUrl.isBlank()) {
                LOGGER.error("No usable stream URL for {} while restarting", song.getTitle());
                handler.finishRestart();

                return false;
            }

            song.setStreamUrl(streamUrl);
        }

        try {
            // The replacement position is absolute, so the offset accumulated by
            // earlier seeks is replaced instead of added to.
            Process process = spawn(streamUrl, (int) seekSeconds);

            handler.attachStream(process);
            handler.startFfmpeg(process.getInputStream(), seekSeconds * 1000L);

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

    /** Announces the track that just started, unless the session died. */
    private void listenerTrackStart(Song song) {
        if (session.isCancelled()) {
            return;
        }

        try {
            onTrackStart(song);
        } catch (Exception e) {
            LOGGER.warn("Track start callback failed for guild {}", guildId, e);
        }
    }

    /**
     * Starts an FFmpeg process producing raw PCM on stdout.
     *
     * <p>
     * stderr is redirected to {@code DISCARD}: previously
     * {@code redirectErrorStream(true)} merged FFmpeg's log into the PCM pipe,
     * corrupting the audio, and an undrained stderr pipe could fill up and
     * block FFmpeg forever.
     *
     * @param streamUrl   direct media URL
     * @param seekSeconds resume position
     * @return the running process
     * @throws IOException if FFmpeg cannot be started
     */
    private Process spawn(String streamUrl, int seekSeconds) throws IOException {
        String[] cmd = MyAudioSendHandler.buildCommand(streamUrl, seekSeconds, queue.getVolume(), filter);

        ProcessBuilder builder = new ProcessBuilder(cmd);
        builder.redirectError(ProcessBuilder.Redirect.DISCARD);

        LOGGER.debug("Starting FFmpeg for guild {}: {}s seek", guildId, seekSeconds);

        return builder.start();
    }

    /*
     * ============================================================
     * SessionListener
     * ============================================================
     */

    @Override
    public void onTrackStart(Song song) {
        Song playing = current;

        if (playing == null) {
            return;
        }

        notifier.send("**Playing** 🎶 `" + playing.getTitle() + "` Now!");
    }

    @Override
    public void onTrackEnd(Song song) {
        // The buffered tail has been played out; advance off the audio thread.
        AudioExecutors.supplyIo(() -> {
            if (session.isCancelled()) {
                return null;
            }

            handler.stop();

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
            notifier.send("⚠️ **Could not play** `" + song.getTitle() + "`. Skipping.");

            advance(true);

            return;
        }

        LOGGER.warn("Retry {}/{} for {}", attempt, MAX_STREAM_RETRIES, song.getTitle());

        AudioExecutors.timer().schedule(
                () -> AudioExecutors.supplyIo(() -> {
                    // the queue was discarded while we waited: drop the retry
                    if (session.isCancelled()) {
                        return null;
                    }

                    String fresh = YoutubeUtils.getStreamUrlByUrl(song.getUrl());

                    if (fresh == null || fresh.isBlank()) {
                        handleBrokenTrack(song);

                        return null;
                    }

                    song.setStreamUrl(fresh);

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
                1L, TimeUnit.SECONDS);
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
        AudioExecutors.supplyIo(() -> {
            handler.stop();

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
                : "✅ **Filters removed!** Normal playback resumed.");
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