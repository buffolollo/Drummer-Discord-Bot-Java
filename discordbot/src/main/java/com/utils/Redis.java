package com.utils;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisConnectionException;

public class Redis {
    private static final Logger logger = LogManager.getLogger(Redis.class);

    private static Jedis jedis;
    public static boolean connected = false;

    public static void connect() {
        try {
            if (jedis != null) {
                try {
                    jedis.close();
                } catch (Exception ignored) {
                }
            }

            jedis = new Jedis("188.228.194.168", 6428);
            jedis.auth("RootRoot");

            String response = jedis.ping();

            if (!"PONG".equals(response)) {
                throw new Exception("Failed to connect to Redis.");
            }

            logger.info(Color.print("GREEN", "Successfully connected to Redis cache.", true));
            connected = true;

        } catch (Exception e) {
            connected = false;
            jedis = null;
            String errorMessage = Color.print("RED", "Failed to connect to Redis cache: " + e.getMessage(), true);
            logger.error(errorMessage);
        }
    }

    private static boolean isConnectionAlive() {
        if (jedis == null)
            return false;
        try {
            return "PONG".equals(jedis.ping());
        } catch (JedisConnectionException e) {
            return false;
        }
    }

    public static Jedis getJedis() {
        if (!isConnectionAlive()) {
            connected = false;
            logger.warn(
                    Color.print("YELLOW", "Redis connection lost or not initialized. Attempting to connect...", true));
            connect();
        }

        if (!connected) {
            logger.warn(Color.print("YELLOW",
                    "Redis cache connection is not available. Falling back to default behavior.", true));
            return null;
        }

        return jedis;
    }
}