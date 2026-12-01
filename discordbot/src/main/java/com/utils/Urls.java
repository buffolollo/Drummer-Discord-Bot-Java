package com.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Urls {
    // Regular expression to match a YouTube URL
    private static final String YOUTUBE_URL_REGEX = "^(https?://)?(www\\.|music\\.)?(youtube\\.com|youtu\\.?be)/.+$";
    // Compiling the regular expression pattern
    private static final Pattern YOUTUBE_URL_PATTERN = Pattern.compile(YOUTUBE_URL_REGEX, Pattern.CASE_INSENSITIVE);
    // Regular expression for SoundCloud
    private static final String SOUNDCLOUD_URL_REGEX = "^https?://soundcloud\\.com/[^/]+/[^/]+$";
    private static final Pattern SOUNDCLOUD_URL_PATTERN = Pattern.compile(SOUNDCLOUD_URL_REGEX, Pattern.CASE_INSENSITIVE);
    // Regular expression to extract video ID
    private static final String VIDEO_ID_REGEX = "([\\?&]v=([^&]+))";
    // Compiling the video ID extraction pattern
    private static final Pattern VIDEO_ID_PATTERN = Pattern.compile(VIDEO_ID_REGEX);

    // Methods

    /**
     * Extracts the video ID from a YouTube URL.
     *
     * @param url the YouTube URL
     * @return the video ID or null if not found
     */
    public static String extractVideoId(String url) {
        Matcher matcher = VIDEO_ID_PATTERN.matcher(url);
        
        if (matcher.find()) {
            return matcher.group(2);
        } else {
            return null;
        }
    }

    /**
     * Checks if the given string is a valid SoundCloud URL.
     *
     * @param url the string to check
     * @return true if the string is a valid SoundCloud URL, false otherwise
     */
    public static boolean isSoundCloudURL(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }

        Matcher matcher = SOUNDCLOUD_URL_PATTERN.matcher(url);

        return matcher.matches();
    }

    /**
     * Checks if the given string is a valid YouTube video URL.
     *
     * @param url the string to check
     * @return true if the string is a valid YouTube video URL, false otherwise
     */
    public static boolean isYouTubeURL(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }

        Matcher matcher = YOUTUBE_URL_PATTERN.matcher(url);

        return matcher.matches();
    }
}
