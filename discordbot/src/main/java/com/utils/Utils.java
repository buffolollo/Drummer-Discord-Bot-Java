package com.utils;

public class Utils {
    public static String formatDuration(int durationInSeconds) {
        int hours = durationInSeconds / 3600;
        int remainingSeconds = durationInSeconds % 3600;
        int minutes = remainingSeconds / 60;
        int seconds = remainingSeconds % 60;

        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        } else {
            return String.format("%02d:%02d", minutes, seconds);
        }
    }
}
