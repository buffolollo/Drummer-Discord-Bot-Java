package com.AudioClasses;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class Queues {
    private static Map<String, Queue> queues = Collections.synchronizedMap(new HashMap<>());

    /**
     * Check if a queue exists for a specific guild.
     * 
     * @param guildId
     * @return 
     */
    public static boolean hasQueue(String guildId) {
        return queues.containsKey(guildId);
    }

    /**
     * Get the queue for a specific guild. If the queue does not exist, it will
     * return null.
     * 
     * @param guildId
     * @return Queue
     */
    public static Queue getQueue(String guildId) {
        return queues.get(guildId);
    }

    public static Map<String, Queue> getQueues() {
        return queues;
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
        if (hasQueue(guildId)) {
            return false;
        }

        queues.put(guildId, queue);
        return true;
    }

    /**
     * Remove a queue from the queues map. If the queue does not exist, it will
     * return false.
     * 
     * @param guildId
     * @return boolean
     */
    public static boolean removeQueue(String guildId) {
        if (!hasQueue(guildId)) {
            return false;
        }

        queues.remove(guildId);
        return true;
    }
}
