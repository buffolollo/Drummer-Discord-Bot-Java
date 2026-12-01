package com.utils;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Config {
    private static final Logger logger = LogManager.getLogger(Config.class);

    // Required
    public static final String DISCORD_TOKEN = getEnvRequired("DISCORD_TOKEN");
    
    // Bot Settings
    public static final String BOT_PREFIX = getEnvRequired("BOT_PREFIX");
    public static final long LEAVE_ON_END_QUEUE = getEnvLongRequired("LEAVE_ON_END_QUEUE");
    public static final long CACHE_DURATION = getEnvLongRequired("CACHE_DURATION");
    public static final String BOT_OWNER_ID = getEnvRequired("BOT_OWNER_ID");
    public static final String FFMPEG_PATH = getEnvRequired("FFMPEG_PATH");
    public static final String FFPROBE_PATH = getEnvRequired("FFPROBE_PATH");

    // Redis Configuration
    public static final String REDIS_HOST = getEnvRequired("REDIS_HOST");
    public static final int REDIS_PORT = getEnvIntRequired("REDIS_PORT");
    public static final String REDIS_PASSWORD = getEnvRequired("REDIS_PASSWORD");
    public static final int REDIS_TIMEOUT_MS = getEnvIntRequired("REDIS_TIMEOUT_MS");
    public static final int REDIS_MAX_TOTAL = getEnvIntRequired("REDIS_MAX_TOTAL");
    public static final int REDIS_MAX_IDLE = getEnvIntRequired("REDIS_MAX_IDLE");

    // Spotify Configuration
    public static final String SPOTIFY_CLIENT_ID = getEnvRequired("SPOTIFY_CLIENT_ID");
    public static final String SPOTIFY_CLIENT_SECRET = getEnvRequired("SPOTIFY_CLIENT_SECRET");
    public static final int SPOTIFY_CONNECT_TIMEOUT_MS = getEnvIntRequired("SPOTIFY_CONNECT_TIMEOUT_MS");
    public static final int SPOTIFY_SOCKET_TIMEOUT_MS = getEnvIntRequired("SPOTIFY_SOCKET_TIMEOUT_MS");

    private static String getEnvRequired(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Required environment variable '" + key + "' is not set");
        }
        return value;
    }

    private static int getEnvIntRequired(String key) {
        String value = getEnvRequired(key);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Environment variable '" + key + "' must be an integer, got: " + value);
        }
    }

    private static long getEnvLongRequired(String key) {
        String value = getEnvRequired(key);
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Environment variable '" + key + "' must be a long, got: " + value);
        }
    }

    public static void validate() {
        // All required vars are already validated during static initialization
        logger.info("Configuration loaded from environment variables");
        logger.info("Bot prefix: {}", BOT_PREFIX);
        logger.info("Redis: {}:{}", REDIS_HOST, REDIS_PORT);
    }
}