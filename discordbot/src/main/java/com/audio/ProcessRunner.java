package com.audio;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Runs short-lived helper processes (yt-dlp, ffprobe) with a hard timeout.
 *
 * <p>
 * The previous code called {@code process.waitFor()} without a bound: when
 * yt-dlp stalled on a network hiccup or a YouTube challenge page, the calling
 * thread (sometimes a JDA event thread) blocked forever and the bot appeared
 * dead. Every invocation here is bounded, and the child is killed and reaped
 * when the deadline passes.
 *
 * <p>
 * stdout is consumed on the calling thread; stderr is drained on a short-lived
 * daemon thread (bounded buffer, so a verbose tool can never fill its pipe and
 * deadlock) and included in the failure log. Without it, an intermittent
 * yt-dlp exit code 1 (HTTP 403/429, bot check, missing format, ...) is
 * indistinguishable from any other failure.
 */
public final class ProcessRunner {
    private static final Logger LOGGER = LogManager.getLogger(ProcessRunner.class);

    /** Default ceiling for a helper process. */
    public static final long DEFAULT_TIMEOUT_MS = 20_000L;

    private ProcessRunner() {
    }

    /**
     * Runs the command and returns its first stdout line.
     *
     * @param command   command and arguments
     * @param timeoutMs maximum wall-clock time
     * @return the first non-empty trimmed line, or null on failure/timeout
     */
    public static String firstLine(List<String> command, long timeoutMs) {
        String output = run(command, timeoutMs, true);

        if (output == null) {
            return null;
        }

        for (String line : output.split("\\R")) {
            String trimmed = line.trim();

            if (!trimmed.isEmpty()) {
                return trimmed;
            }
        }

        return null;
    }

    /**
     * Runs the command and returns all of its stdout.
     *
     * @param command   command and arguments
     * @param timeoutMs maximum wall-clock time
     * @return stdout, or null on failure/timeout
     */
    public static String output(List<String> command, long timeoutMs) {
        return run(command, timeoutMs, false);
    }

    /**
     * @param command   command and arguments
     * @param timeoutMs maximum wall-clock time
     * @param firstOnly stop reading after the first line
     * @return stdout, or null when the process failed or timed out
     */
    private static String run(List<String> command, long timeoutMs, boolean firstOnly) {
        Process process = null;

        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            // PIPE (not DISCARD, and not merged into stdout): the drain thread
            // below consumes it so the child never blocks on a full pipe, and
            // the text is kept for the failure log only.
            builder.redirectError(ProcessBuilder.Redirect.PIPE);

            process = builder.start();

            StringBuilder err = new StringBuilder();
            Thread errThread = startStderrDrain(process, err);

            StringBuilder out = new StringBuilder();

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;

                while ((line = reader.readLine()) != null) {
                    out.append(line).append('\n');

                    if (firstOnly && !line.isBlank()) {
                        break;
                    }
                }
            }

            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                LOGGER.warn("Command timed out after {} ms: {} stderr: {}", timeoutMs, String.join(" ", command),
                        stderrTail(errThread, err));

                return null;
            }

            String stderr = stderrTail(errThread, err);

            if (process.exitValue() != 0 && out.length() == 0) {
                LOGGER.warn("Command failed with exit code {}: {} stderr: {}", process.exitValue(),
                        String.join(" ", command), stderr);

                return null;
            }

            if (process.exitValue() != 0 && !stderr.isBlank()) {
                LOGGER.debug("Command exited with {} but produced output: {} stderr: {}", process.exitValue(),
                        String.join(" ", command), stderr);
            }

            return out.toString();
        } catch (IOException e) {
            LOGGER.error("Failed to run command: {}", String.join(" ", command), e);

            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while running command: {}", String.join(" ", command));

            return null;
        } finally {
            if (process != null && process.isAlive()) {
                process.destroy();

                try {
                    if (!process.waitFor(300, TimeUnit.MILLISECONDS)) {
                        process.destroyForcibly();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    process.destroyForcibly();
                }
            }
        }
    }

    /**
     * Starts a daemon thread draining the child's stderr into a bounded buffer,
     * so the pipe can never fill up and block the child.
     *
     * @param process the just-started child
     * @param err     buffer to fill (only the tail is kept)
     * @return the drain thread
     */
    private static Thread startStderrDrain(Process process, StringBuilder err) {
        Thread thread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;

                while ((line = reader.readLine()) != null) {
                    synchronized (err) {
                        err.append(line).append('\n');

                        if (err.length() > 16_384) {
                            err.delete(0, err.length() - 16_384);
                        }
                    }
                }
            } catch (IOException ignored) {
                // pipe closed while the process dies: nothing more to collect
            }
        }, "process-stderr");

        thread.setDaemon(true);
        thread.start();

        return thread;
    }

    /**
     * Waits briefly for the drain thread to finish and returns the stderr tail
     * as a single log line (whitespace collapsed, at most 500 characters).
     *
     * @param thread the drain thread returned by {@link #startStderrDrain}
     * @param err    the bounded stderr buffer
     * @return condensed stderr text, or {@code "(no stderr)"}
     */
    private static String stderrTail(Thread thread, StringBuilder err) {
        try {
            thread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        String text;

        synchronized (err) {
            text = err.toString();
        }

        text = text.replaceAll("\\s+", " ").trim();

        if (text.isEmpty()) {
            return "(no stderr)";
        }

        return text.length() > 500 ? "..." + text.substring(text.length() - 497) : text;
    }
}
