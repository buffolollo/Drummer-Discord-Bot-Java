package com.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Urls {
    // Regular expression to match a YouTube URL
    private static final String YOUTUBE_URL_REGEX = "^(https?://)?(www\\.)?(youtube\\.com|youtu\\.?be)/.+$";
    // Compiling the regular expression pattern
    private static final Pattern YOUTUBE_URL_PATTERN = Pattern.compile(YOUTUBE_URL_REGEX, Pattern.CASE_INSENSITIVE);

    // Methods

    public static String extractVideoId(String url) {
        String[] parts = url.split("v=");
        return parts[1];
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
