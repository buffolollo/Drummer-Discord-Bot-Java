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
     * @param process    the running FFmpeg process
     * @param pcm        its stdout (raw PCM)
     * @param generation player generation this stream belongs to
     */
    public FfmpegStream(Process process, InputStream pcm, long generation) {
        this.process = process;
        this.pcm = pcm;
        this.generation = generation;

        // Reap the process as soon as it exits, without blocking any pool
        // thread. On POSIX a child stays <defunct> until the parent collects
        // its status, so exitValue() must be called for the waitpid() to
        // happen; destroying a process that already exited does nothing.
        process.onExit().thenRunAsync(() -> {
            try {
                LOGGER.debug("FFmpeg process {} exited with {}", process.pid(), process.exitValue());
            } catch (IllegalThreadStateException e) {
                LOGGER.debug("FFmpeg process {} exit status unavailable", process.pid(), e);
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

        if (!process.isAlive()) {
            return;
        }

        process.destroy();

        AudioExecutors.timer().schedule(() -> {
            if (process.isAlive()) {
                process.destroyForcibly();
                LOGGER.debug("FFmpeg process {} killed forcibly", process.pid());
            }
        }, GRACEFUL_SHUTDOWN_MS, TimeUnit.MILLISECONDS);
    }
}
