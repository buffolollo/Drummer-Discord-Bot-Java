package com.audio;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * One running FFmpeg process and its PCM stdout pipe.
 *
 * <p>
 * Immutable and generation tagged: the handler holds the live instance in a
 * single {@code AtomicReference} and swaps it out with {@code getAndSet(null)}
 * before starting a new one. That makes it impossible for a concurrent
 * {@code destroy()} (from {@code !disconnect}, voice leave, skip) and a
 * {@code start()} (from seek, volume, next track) to leak one another, which
 * the previous shared mutable {@code Process} field allowed.
 *
 * <p>
 * {@link #close()} is idempotent, closes the pipe first (so the pump thread
 * unblocks with EOF) and then destroys the process, escalating to
 * {@code destroyForcibly()}. The process is always reaped on
 * {@link AudioExecutors#timer()} so no {@code <defunct>} entry can survive on
 * the host and no JVM thread blocks in {@code waitFor()}.
 */
public final class FfmpegStream implements AutoCloseable {
    private static final Logger LOGGER = LogManager.getLogger(FfmpegStream.class);

    /** How long a politely destroyed process gets before SIGKILL. */
    private static final long GRACEFUL_SHUTDOWN_MS = 300;

    private final Process process;
    private final InputStream pcm;
    private final long generation;

    /**
     * Producer feeding FFmpeg's stdin in pipe mode (yt-dlp downloading to
     * stdout), or null when FFmpeg reads its input URL/file directly. Closed
     * together with the FFmpeg process so no downloader outlives its track.
     */
    private final Process source;

    /**
     * @param process    the running FFmpeg process
     * @param pcm        its stdout (raw PCM)
     * @param generation player generation this stream belongs to
     */
    public FfmpegStream(Process process, InputStream pcm, long generation) {
        this(process, pcm, generation, null);
    }

    /**
     * @param process    the running FFmpeg process
     * @param pcm        its stdout (raw PCM)
     * @param generation player generation this stream belongs to
     * @param source     producer process feeding FFmpeg's stdin, or null in direct-input mode
     */
    public FfmpegStream(Process process, InputStream pcm, long generation, Process source) {
        this.process = process;
        this.pcm = pcm;
        this.generation = generation;
        this.source = source;

        // Reap the process as soon as it exits, without blocking any pool
        // thread. On POSIX a child stays <defunct> until the parent collects
        // its status, so exitValue() must be called for the waitpid() to
        // happen; destroying a process that already exited does nothing.
        reapOnExit(process, "FFmpeg");
        reapOnExit(source, "Producer");
    }

    private void reapOnExit(Process process, String label) {
        if (process == null) {
            return;
        }

        process.onExit().thenRunAsync(() -> {
            try {
                LOGGER.debug("{} process {} exited with {}", label, process.pid(), process.exitValue());
            } catch (IllegalThreadStateException e) {
                LOGGER.debug("{} process {} exit status unavailable", label, process.pid(), e);
            }
        }, AudioExecutors.timer());
    }

    public Process process() {
        return process;
    }

    public InputStream pcm() {
        return pcm;
    }

    public long generation() {
        return generation;
    }

    /**
     * Unblocks a pending {@code read()} on the pump thread by closing the pipe.
     */
    public void closePcm() {
        try {
            pcm.close();
        } catch (IOException e) {
            LOGGER.debug("Error closing FFmpeg pipe", e);
        }
    }

    /**
     * Closes the pipe and terminates the process.
     *
     * <p>
     * Returns immediately: the graceful-then-forced escalation is scheduled on
     * {@link AudioExecutors#timer()} so this method never blocks the caller
     * (which may be a command thread or JDA's audio thread). Idempotent.
     */
    @Override
    public void close() {
        closePcm();

        // Destroy the producer first in pipe mode: with its stdout gone the
        // copy thread unblocks, and FFmpeg sees its stdin close either way.
        destroy(source, "Producer");

        if (!process.isAlive()) {
            return;
        }

        destroy(process, "FFmpeg");
    }

    private void destroy(Process process, String label) {
        if (process == null || !process.isAlive()) {
            return;
        }

        process.destroy();

        AudioExecutors.timer().schedule(() -> {
            if (process.isAlive()) {
                process.destroyForcibly();
                LOGGER.debug("{} process {} killed forcibly", label, process.pid());
            }
        }, GRACEFUL_SHUTDOWN_MS, TimeUnit.MILLISECONDS);
    }
}
