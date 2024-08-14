package com.AudioClasses;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class Queues {
    private static Map<String, Queue> queues = Collections.synchronizedMap(new HashMap<>());

    public static boolean hasQueue(String guildId) {
        return queues.containsKey(guildId);
    }

    public static Queue getQueue(String guildId) {
        return queues.get(guildId);
    }

    public static Map<String, Queue> getQueues() {
        return queues;
    }

    public static boolean addQueue(String guildId, Queue queue) {
        if (hasQueue(guildId)) {
            return false;
        }

        queues.put(guildId, queue);
        return true;
    }

    public static boolean removeQueue(String guildId) {
        if (!hasQueue(guildId)) {
            return false;
        }

        queues.remove(guildId);
        return true;
    }
}
