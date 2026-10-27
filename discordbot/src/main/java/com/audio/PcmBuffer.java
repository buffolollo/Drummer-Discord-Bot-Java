package com.audio;

import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Bounded hand-off between the FFmpeg pump thread (producer) and JDA's audio
 * sending thread (consumer).
 *
 * <p>
 * The producer fills it with preallocated 20 ms PCM frames; the consumer
 * {@link #pollFrame() polls} without ever blocking, which is the whole point:
 * before, {@code provide20MsAudio()} did a blocking {@code readNBytes()} on
 * JDA's audio thread, so a slow upstream stalled Discord audio for the entire
 * bot.
 *
 * <p>
 * Frames are recycled so steady-state playback allocates nothing per frame.
 *
 * <p>
 * Frame ownership, in short: the producer owns everything in {@link #frames}
 * plus the payload of a {@link #publish published} frame until it is recycled,
 * and the consumer owns exactly one payload - the one it took last and that
 * JDA may still be encoding. Only the consumer recycles that payload, while it
 * takes the next frame, so the pool is never bigger than {@link #capacity}.
 * The watchdog may look at these counters from another thread, but it never
 * touches the pool.
 */
public final class PcmBuffer {
    /** Safety net for a producer that waits for a free frame. */
    public static final long ACQUIRE_TIMEOUT_MS = 2_000L;

    /** 24 frames x 20 ms = 480 ms of jitter absorption. */
    public static final int DEFAULT_CAPACITY = 24;

    private final ArrayBlockingQueue<Frame> frames;
    private final int frameSize;
    private final int capacity;

    /** Preallocated empty frames waiting to be filled by the producer. */
    private final ArrayBlockingQueue<byte[]> free;

    /** Scratch slot used to recycle the payload after the consumer is done. */
    private final ThreadLocal<byte[]> lastConsumed = new ThreadLocal<>();

    private volatile boolean closed = false;

    /**
     * @param capacity  number of frames worth of buffering
     * @param frameSize bytes per 20 ms PCM frame
     */
    public PcmBuffer(int capacity, int frameSize) {
        this.frames = new ArrayBlockingQueue<>(capacity + 1);
        this.free = new ArrayBlockingQueue<>(capacity);
        this.frameSize = frameSize;
        this.capacity = capacity;

        for (int i = 0; i < capacity; i++) {
            free.add(new byte[frameSize]);
        }
    }

    public int frameSize() {
        return frameSize;
    }

    /**
     * Produces a fresh byte array to read into, blocking while the consumer is
     * behind. Only ever called from the pump thread.
     *
     * @return a writable buffer of {@link #frameSize()} bytes, or {@code null}
     *         when the buffer is closed or the producer was interrupted
     */
    public byte[] acquire() {
        return acquire(ACQUIRE_TIMEOUT_MS);
    }

    /**
     * Same as {@link #acquire()}, but gives up after {@code timeoutMs}.
     *
     * <p>
     * The timeout is what lets a pump notice that its generation was superseded
     * while it was waiting for a free frame, instead of sitting on a pooled
     * thread for as long as playback stays quiet.
     *
     * @param timeoutMs maximum wait for a free frame
     * @return a writable buffer of {@link #frameSize()} bytes, or {@code null}
     *         when the buffer is closed, the wait timed out or the producer was
     *         interrupted
     */
    public byte[] acquire(long timeoutMs) {
        try {
            byte[] target = free.poll(timeoutMs, TimeUnit.MILLISECONDS);

            return (target == null || closed) ? null : target;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            return null;
        }
    }

    /**
     * Returns a frame that was acquired but not published (EOF, closed buffer
     * or a superseded generation). Only ever called from the pump thread.
     *
     * @param frame a buffer previously obtained from {@link #acquire()}
     */
    public void release(byte[] frame) {
        if (frame != null) {
            free.offer(frame);
        }
    }

    /**
     * Publishes a filled frame. Only ever called from the pump thread.
     *
     * @param frame a buffer obtained from {@link #acquire()}
     * @param bytes how many bytes were actually read
     * @return false if the frame was not published (buffer closed or consumer
     *         stuck); the payload is back in the pool in that case
     */
    public boolean publish(byte[] frame, int bytes) {
        if (bytes <= 0 || closed) {
            release(frame);

            return false;
        }

        boolean added;

        try {
            added = frames.offer(new Frame(frame, bytes), 2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            added = false;
        }

        if (!added) {
            release(frame);
        }

        return added;
    }

    /**
     * Non-blocking consume for the audio thread.
     *
     * <p>
     * The returned view points at the recycled payload, so it is only valid
     * until the next call. JDA consumes it immediately in
     * {@code AudioConnection} (it encrypts/copies it before asking for the next
     * frame), and every frame is full 20 ms audio except the very last one of a
     * track, so this is safe and allocation free in steady state.
     *
     * @return the next 20 ms frame, or {@code null} if nothing is buffered yet
     */
    public ByteBuffer pollFrame() {
        // the previous payload is no longer referenced by JDA at this point
        byte[] previous = lastConsumed.get();

        if (previous != null) {
            boolean ok = free.offer(previous);
            lastConsumed.remove();

            if (!ok) {
                // Only the consumer recycles payloads and publish() removes one,
                // so the pool cannot be full unless a frame was published
                // without being taken from acquire(). Dropping the payload here
                // is harmless (the GC frees it) whereas keeping it in this slot
                // would hold the array alive and silently shrink the pool.
                lastConsumed.set(null);
            }
        }

        Frame frame = frames.poll();

        if (frame == null) {
            return null;
        }

        lastConsumed.set(frame.payload);

        return ByteBuffer.wrap(frame.payload, 0, frame.length);
    }

    /**
     * @return bytes currently available to the audio thread
     */
    public int bufferedFrames() {
        return frames.size();
    }

    public int freeFrames() {
        return free.size();
    }

    /**
     * @return the number of frames the pool can hold; a steady state pool plus
     *         the frame currently held by the consumer always adds up to this
     */
    public int capacity() {
        return capacity;
    }

    public int holdCount() {
        return lastConsumed.get() == null ? 0 : 1;
    }

    public boolean isEmpty() {
        return frames.isEmpty();
    }

    /**
     * @return true while the buffer still accepts frames, i.e. the current track
     *         is running (or being restarted) rather than stopped
     */
    public boolean isOpen() {
        return !closed;
    }

    /**
     * Stops all further hand-off and unblocks a producer waiting in
     * {@link #acquire()}. Idempotent.
     *
     * <p>
     * Every queued payload is returned to the pool instead of being dropped.
     * During steady playback the queue holds almost the whole pool, so calling
     * {@code frames.clear()} here leaked those buffers permanently: a
     * {@code !skip} closes the buffer and reopens it for the next track, and
     * after one skip {@link #acquire()} had nothing left to hand out - the new
     * track produced no audio at all while the watchdog saw no stall because
     * playback had never become audible.
     */
    public void close() {
        closed = true;

        // Drain rather than clear: the consumer must not read stale audio from
        // a dead track, but the payloads still belong to the pool.
        Frame pending;

        while ((pending = frames.poll()) != null) {
            free.offer(pending.payload);
        }
    }

    /**
     * Reopens the buffer for the next track.
     *
     * <p>
     * {@link #close()} is terminal by design (it must stop the current pump),
     * so a skip or a seek - which closes the buffer on the way out - has to
     * reopen it before the new process starts, otherwise every track after the
     * first would publish nothing and stay silent.
     *
     * <p>
     * Any payload still sitting in {@link #frames} is returned to the pool here
     * as a safety net ({@link #close()} already drains the queue, so normally
     * there is nothing left). The payload of the frame the audio thread may
     * still be sending (kept in {@link #lastConsumed}) is left alone - it is
     * recycled on that thread's next {@link #pollFrame()}.
     */
    public void reopen() {
        Frame leftover;

        while ((leftover = frames.poll()) != null) {
            free.offer(leftover.payload);
        }

        closed = false;
    }

    /** A published PCM frame: recycled payload plus its real length. */
    private static final class Frame {
        private final byte[] payload;
        private final int length;

        private Frame(byte[] payload, int length) {
            this.payload = payload;
            this.length = length;
        }
    }
}
