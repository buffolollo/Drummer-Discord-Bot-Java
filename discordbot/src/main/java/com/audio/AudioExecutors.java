package com.audio;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Central owner of every thread used by the music pipeline.
 *
 * <p>
 * Rules enforced by this class:
 * <ul>
 * <li>No heavy I/O (network, Redis, yt-dlp, FFmpeg) ever runs on the JDA
 * gateway thread nor on JDA's audio sending thread.</li>
 * <li>Every thread is a daemon, so a stuck task can never keep the JVM
 * alive.</li>
 * <li>Pools are bounded, so command spam cannot exhaust the host.</li>
 * </ul>
 *
 * <p>
 * Pools:
 * <ul>
 * <li>{@link #io()} - blocking metadata I/O: Jedis, Spotify HTTP, yt-dlp
 * metadata, ffprobe. Bounded queue, non-blocking rejection.</li>
 * <li>{@link #ffmpeg()} - FFmpeg process lifecycle only:
 * {@code ProcessBuilder.start()}, the PCM pump thread, destroy/reap.</li>
 * <li>{@link #timer()} - the single shared scheduler (leave-on-end, buffer
 * watchdog, process reaper).</li>
 * </ul>
 */
public final class AudioExecutors {
    private static final Logger LOGGER = LogManager.getLogger(AudioExecutors.class);

    /**
     * Maximum number of concurrent blocking metadata operations. A playlist
     * resolution fans out to this many yt-dlp processes at most.
     */
    public static final int IO_THREADS = Math.max(4, Runtime.getRuntime().availableProcessors() * 2);

    /** Bounded queue: protects the host if a user spams !play repeatedly. */
    private static final int IO_QUEUE_CAPACITY = 256;

    /**
     * Maximum number of concurrent FFmpeg processes / pump threads. One process
     * per guild playing, plus short lived restarts (seek, volume, filter).
     */
    private static final int FFMPEG_MAX_THREADS = 32;

    private static final ThreadPoolExecutor IO = new ThreadPoolExecutor(
            IO_THREADS,
            IO_THREADS,
            60L,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(IO_QUEUE_CAPACITY),
            new NamedDaemonThreadFactory("music-io-"),
            // Never block the caller: if we are saturated, fail the task instead.
            new ThreadPoolExecutor.AbortPolicy());

    private static final ThreadPoolExecutor FFMPEG = new ThreadPoolExecutor(
            0,
            FFMPEG_MAX_THREADS,
            30L,
            TimeUnit.SECONDS,
            new SynchronousQueue<>(),
            new NamedDaemonThreadFactory("music-ffmpeg-"),
            new ThreadPoolExecutor.AbortPolicy());

    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(
            new NamedDaemonThreadFactory("music-timer-"));

    static {
        // let idle IO threads die so a shrunken load frees memory
        IO.allowCoreThreadTimeOut(true);
    }

    private AudioExecutors() {
    }

    /** Blocking metadata I/O pool (Spotify, Redis, yt-dlp metadata, ffprobe). */
    public static ExecutorService io() {
        return IO;
    }

    /** FFmpeg process lifecycle pool (ProcessBuilder.start, PCM pump, reaping). */
    public static ExecutorService ffmpeg() {
        return FFMPEG;
    }

    /** The single shared scheduler used by the whole audio pipeline. */
    public static ScheduledExecutorService timer() {
        return TIMER;
    }

    /**
     * Runs a blocking metadata task on the IO pool.
     *
     * @param supplier the blocking work
     * @return future completed on the IO pool; never blocks the caller
     */
    public static <T> CompletableFuture<T> supplyIo(Supplier<T> supplier) {
        return supply(IO, supplier, "io");
    }

    /**
     * Runs an FFmpeg lifecycle task (usually void work).
     *
     * @param runnable the process work
     * @return future completed on the FFmpeg pool
     */
    public static CompletableFuture<Void> runFfmpeg(Runnable runnable) {
        return supply(FFMPEG, () -> {
            runnable.run();
            return null;
        }, "ffmpeg");
    }

    private static <T> CompletableFuture<T> supply(ExecutorService executor, Supplier<T> supplier, String kind) {
        CompletableFuture<T> future = new CompletableFuture<>();

        try {
            executor.execute(() -> {
                try {
                    future.complete(supplier.get());
                } catch (Throwable t) {
                    future.completeExceptionally(t);
                }
            });
        } catch (RejectedExecutionException e) {
            LOGGER.warn("Rejected {} task: pool saturated", kind);
            future.completeExceptionally(e);
        }

        return future;
    }

    /**
     * Graceful shutdown, called from the bot shutdown hook.
     */
    public static void shutdown() {
        LOGGER.info("Shutting down audio executors");

        TIMER.shutdownNow();
        IO.shutdownNow();
        FFMPEG.shutdownNow();

        try {
            if (!IO.awaitTermination(2, TimeUnit.SECONDS)) {
                LOGGER.warn("music-io did not terminate in time");
            }

            if (!FFMPEG.awaitTermination(2, TimeUnit.SECONDS)) {
                LOGGER.warn("music-ffmpeg did not terminate in time");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Thread factory producing named daemon threads with incrementing ids. */
    private static final class NamedDaemonThreadFactory implements ThreadFactory {
        private final String prefix;
        private final AtomicInteger counter = new AtomicInteger(1);

        private NamedDaemonThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, prefix + counter.getAndIncrement());
            thread.setDaemon(true);

            return thread;
        }
    }
}
