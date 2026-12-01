package com.utils;

import com.AudioClasses.SongData;
import java.util.ArrayList;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;
import redis.clients.jedis.exceptions.JedisConnectionException;

public class Redis {
    private static final Logger logger = LogManager.getLogger(Redis.class);

    private static JedisPool jedisPool;
    public static boolean connected = false;

    public static void connect() {
        try {
            if (jedisPool != null && !jedisPool.isClosed()) {
                jedisPool.close();
            }

            JedisPoolConfig poolConfig = new JedisPoolConfig();
            poolConfig.setMaxTotal(Config.REDIS_MAX_TOTAL);
            poolConfig.setMaxIdle(Config.REDIS_MAX_IDLE);
            poolConfig.setTestOnBorrow(true);

            jedisPool = new JedisPool(poolConfig, Config.REDIS_HOST, Config.REDIS_PORT, Config.REDIS_TIMEOUT_MS, Config.REDIS_PASSWORD);

            try (Jedis testJedis = jedisPool.getResource()) {
                String response = testJedis.ping();
                if (!"PONG".equals(response)) {
                    throw new Exception("Failed to connect to Redis.");
                }
            }

            logger.info(Color.print("GREEN", "Successfully connected to Redis cache via JedisPool.", true));
            connected = true;
        } catch (Exception e) {
            connected = false;
            jedisPool = null;
            String errorMessage = Color.print("RED", "Failed to connect to Redis cache: " + e.getMessage(), true);
            logger.error(errorMessage);
        }
    }

    public static Jedis getJedis() {
        if (jedisPool == null || jedisPool.isClosed()) {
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

        try {
            return jedisPool.getResource();
        } catch (JedisConnectionException e) {
            logger.error("Impossibile ottenere una connessione dal pool Redis", e);
            return null;
        }
    }

    public static List<SongData> getCachedSongs() {
        List<SongData> cachedList = new ArrayList<>();
        java.util.Set<String> processedIds = new java.util.HashSet<>();

        try (Jedis jedis = Redis.getJedis()) {
            if (jedis != null) {
                java.util.Set<String> keys = jedis.keys("youtube:*");

                for (String key : keys) {
                    String json = jedis.get(key);
                    if (json != null) {
                        SongData songData = Utils.gson.fromJson(json, SongData.class);
                        // Skip malformed entries and de-duplicate: the same track
                        // is stored under both its search query and its video id,
                        // so the raw key set contains duplicates.
                        if (songData != null && processedIds.add(songData.dedupeKey())) {
                            cachedList.add(songData);
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Errore durante il recupero della cache da Redis", e);
        }

        return cachedList;
    }

    }