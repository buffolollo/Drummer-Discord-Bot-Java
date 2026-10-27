package com.audio;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Cancellation token for one {@code !play} invocation.
 *
 * <p>
 * A session is created by {@code Play} and captured by value by every
 * background task started from that command (Spotify paging, yt-dlp
 * resolution, playlist enqueueing). Checking {@link #isCancelled()} lets those
 * tasks abort cleanly when the user runs {@code !disconnect}, gets the bot
 * kicked from voice, or starts a newer {@code !play}.
 *
 * <p>
 * A plain {@code volatile boolean} on the queue is not enough: {@code !play}
 * resets that flag, which would resurrect a stale playlist loop from the
 * previous connection. The monotonically increasing {@link #generation()}
 * plus {@code Queue#isCurrentSession(PlaybackSession)} closes that hole.
 *
 * <p>
 * Thread-safe and lock-free: {@link #cancel()} is idempotent and listeners are
 * registered with {@link #onCancel(Runnable)} so in-flight child processes
 * (yt-dlp) can be destroyed immediately.
 */
public final class PlaybackSession {
    private static final Logger LOGGER = LogManager.getLogger(PlaybackSession.class);

    private final String guildId;
    private final long generation;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final CompletableFuture<Void> cancelledFuture = new CompletableFuture<>();
    private final List<Runnable> cancelListeners = new CopyOnWriteArrayList<>();

    /**
     * @param guildId    the guild this session belongs to
     * @param generation monotonically increasing id assigned by the queue
     */
    public PlaybackSession(String guildId, long generation) {
        this.guildId = guildId;
        this.generation = generation;
    }

    public String getGuildId() {
        return guildId;
    }

    public long generation() {
        return generation;
    }

    public boolean isCancelled() {
        return cancelled.get();
    }

    /**
     * Registers a cleanup action executed exactly when the session is
     * cancelled. If the session is already cancelled the action runs
     * immediately on the calling thread.
     *
     * @param listener cleanup, must be fast and non-blocking
     */
    public void onCancel(Runnable listener) {
        cancelListeners.add(listener);

        if (isCancelled()) {
            runQuietly(listener);
        }
    }

    /**
     * Cancels the session and runs every registered cleanup. Idempotent.
     */
    public void cancel() {
        if (!cancelled.compareAndSet(false, true)) {
            return;
        }

        LOGGER.debug("Cancelling playback session {} (generation {})", guildId, generation);

        cancelledFuture.complete(null);

        // Clear before running: a listener registered concurrently either lands
        // in this snapshot (and runs here) or sees the cancelled flag in
        // onCancel() and runs itself. Clearing after the loop could drop a
        // listener that was added in between and never run it at all.
        List<Runnable> pending = List.copyOf(cancelListeners);
        cancelListeners.clear();

        for (Runnable listener : pending) {
            runQuietly(listener);
        }
    }

    /**
     * @throws CancellationException if the session was cancelled; used to abort
     *                               a {@link CompletableFuture} chain.
     */
    public void throwIfCancelled() {
        if (isCancelled()) {
            throw new CancellationException("Playback session cancelled for guild " + guildId);
        }
    }

    /**
     * Completes when the session is cancelled. Useful for
     * {@code future.applyToEither(session.onCancel(), ...)}.
     */
    public CompletableFuture<Void> onCancelFuture() {
        return cancelledFuture;
    }

    private static void runQuietly(Runnable listener) {
        try {
            listener.run();
        } catch (Exception e) {
            LOGGER.warn("Cancellation listener failed", e);
        }
    }

    @Override
    public String toString() {
        return "PlaybackSession{guild=" + guildId + ", generation=" + generation + ", cancelled=" + isCancelled() + "}";
    }
}
