package com.utils;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import redis.clients.jedis.Jedis;

public class Redis {
    private static final Logger logger = LogManager.getLogger(Redis.class);

    public static Jedis jedis;
    public static boolean connected = false;

    public static void connect() {
        try {
            jedis = new Jedis("188.228.194.168", 6428);

            jedis.auth("RootRoot");

            String response = jedis.ping();

            if (!response.equals("PONG")) {
                throw new Exception("Failed to connect to Redis.");
            }

            logger.info(Color.print("GREEN", "Successfully connected to Redis cache.", true));

            connected = true;
        } catch (Exception e) {
            String errorMessage = Color.print("RED", "Failed to connect to Redis cache: " + e.getMessage());
            logger.error(errorMessage);
        }
    }
}
