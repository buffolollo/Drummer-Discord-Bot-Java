package com.utils;

public class Color {
    // Text colors
    public static final String RESET = "\033[0m"; // Text Reset
    public static final String BLACK = "\033[0;30m"; // BLACK
    public static final String RED = "\033[0;31m"; // RED
    public static final String GREEN = "\033[0;32m"; // GREEN
    public static final String YELLOW = "\033[0;33m"; // YELLOW
    public static final String BLUE = "\033[0;34m"; // BLUE
    public static final String PURPLE = "\033[0;35m"; // PURPLE
    public static final String CYAN = "\033[0;36m"; // CYAN
    public static final String WHITE = "\033[0;37m"; // WHITE

    // Background colors
    public static final String BLACK_BG = "\033[40m"; // BLACK
    public static final String RED_BG = "\033[41m"; // RED
    public static final String GREEN_BG = "\033[42m"; // GREEN
    public static final String YELLOW_BG = "\033[43m"; // YELLOW
    public static final String BLUE_BG = "\033[44m"; // BLUE
    public static final String PURPLE_BG = "\033[45m"; // PURPLE
    public static final String CYAN_BG = "\033[46m"; // CYAN
    public static final String WHITE_BG = "\033[47m"; // WHITE

    public static String print(String color, String message) {
        color = getColorCode(color);
        return color + message + RESET;
    }

    public static String print(String color, String message, boolean bold) {
        color = getColorCode(color);
        String boldCode = bold ? "\033[1m" : "";
        return color + boldCode + message + RESET;
    }

    public static String print(String color, String backgroundColor, String message) {
        return print(color, backgroundColor, message, false);
    }

    public static String print(String color, String backgroundColor, String message, boolean bold) {
        color = getColorCode(color);
        backgroundColor = getBackgroundColorCode(backgroundColor);
        String boldCode = bold ? "\033[1m" : "";
        return color + backgroundColor + boldCode + message + RESET;
    }

    private static String getColorCode(String color) {
        switch (color.toUpperCase()) {
            case "BLACK":
                return BLACK;
            case "RED":
                return RED;
            case "GREEN":
                return GREEN;
            case "YELLOW":
                return YELLOW;
            case "BLUE":
                return BLUE;
            case "PURPLE":
                return PURPLE;
            case "CYAN":
                return CYAN;
            case "WHITE":
                return WHITE;
            default:
                return RESET;
        }
    }

    private static String getBackgroundColorCode(String backgroundColor) {
        switch (backgroundColor.toUpperCase()) {
            case "BLACK":
                return BLACK_BG;
            case "RED":
                return RED_BG;
            case "GREEN":
                return GREEN_BG;
            case "YELLOW":
                return YELLOW_BG;
            case "BLUE":
                return BLUE_BG;
            case "PURPLE":
                return PURPLE_BG;
            case "CYAN":
                return CYAN_BG;
            case "WHITE":
                return WHITE_BG;
            default:
                return RESET;
        }
    }
}
