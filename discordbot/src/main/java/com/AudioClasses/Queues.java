package com.AudioClasses;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Registry of the per-guild {@link Queue} instances.
 *
 * <p>
 * Backed by a {@link ConcurrentHashMap}: the previous
 * {@code Collections.synchronizedMap(new HashMap<>())} made each individual
 * access atomic but not the check-then-act sequences around it, so two
 * concurrent {@code !play} commands could both see "no queue" and create two
 * queues (one of them leaking a voice connection). {@link #getOrCreate} closes
 * that race with a single atomic {@code computeIfAbsent}.
 */
public final class Queues {
    private static final Map<String, Queue> queues = new ConcurrentHashMap<>();

    private Queues() {
    }

    /**
     * Check if a queue exists for a specific guild.
     * 
     * @param guildId
     * @return
     */
    public static boolean hasQueue(String guildId) {
        return guildId != null && queues.containsKey(guildId);
    }

    /**
     * Get the queue for a specific guild. If the queue does not exist, it will
     * return null.
     * 
     * @param guildId
     * @return Queue
     */
    public static Queue getQueue(String guildId) {
        return guildId == null ? null : queues.get(guildId);
    }

    /**
     * @return an immutable snapshot of every active queue
     */
    public static Map<String, Queue> getQueues() {
        return Map.copyOf(queues);
    }

    /**
     * Returns the existing queue, creating one atomically if absent.
     *
     * @param guildId the guild id
     * @param factory creates the queue; invoked at most once per guild
     * @return the existing or newly created queue
     */
    public static Queue getOrCreate(String guildId, Function<String, Queue> factory) {
        if (guildId == null) {
            throw new IllegalArgumentException("guildId cannot be null");
        }

        return queues.computeIfAbsent(guildId, factory);
    }

    /**
     * Add a queue to the queues map. If a queue already exists for the guild, it
     * will return false.
     * 
     * @param guildId
     * @param queue
     * @return boolean
     */
    public static boolean addQueue(String guildId, Queue queue) {
        if (guildId == null || queue == null) {
            return false;
        }

        return queues.putIfAbsent(guildId, queue) == null;
    }

    /**
     * Remove a queue from the queues map. If the queue does not exist, it will
     * return false.
     * 
     * @param guildId
     * @return boolean
     */
    public static boolean removeQueue(String guildId) {
        return guildId != null && queues.remove(guildId) != null;
    }

    /**
     * Removes a queue only if it is still the given instance, so a stale
     * cleanup task (leave-on-end timer) cannot evict a newer session's queue.
     *
     * @param guildId the guild id
     * @param queue   the expected queue instance
     * @return true if it was removed
     */
    public static boolean removeQueue(String guildId, Queue queue) {
        return guildId != null && queue != null && queues.remove(guildId, queue);
    }

    /**
     * Stops every queue and clears the registry.
     *
     * <p>
     * Called from the JVM shutdown hook: cancels each session (which stops the
     * send handler and therefore destroys its FFmpeg process) and drops the
     * registry so no shutdown-time task can resurrect a queue. Never throws:
     * one failing guild must not prevent the others from being cleaned up.
     */
    public static void shutdownAll() {
        for (Map.Entry<String, Queue> entry : queues.entrySet()) {
            try {
                Queue queue = entry.getValue();

                queue.shutdown();

                queues.remove(entry.getKey(), queue);
            } catch (Exception e) {
                // swallowed on purpose: shutdown must keep going
            }
        }

        queues.clear();
    }
}
