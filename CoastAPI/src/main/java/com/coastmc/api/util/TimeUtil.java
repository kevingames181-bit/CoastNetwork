package com.coastmc.api.util;

import java.util.Locale;

/** Duration formatting helpers shared by all modules. */
public final class TimeUtil {
    private TimeUtil() {}

    public static String formatPlaytime(long seconds) {
        if (seconds < 60) return seconds + "s";
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + "m";
        long hours = minutes / 60;
        if (hours < 24) return String.format(Locale.ROOT, "%dh %02dm", hours, minutes % 60);
        long days = hours / 24;
        return String.format(Locale.ROOT, "%dd %dh", days, hours % 24);
    }

    public static String formatMillisAsTime(long millis) {
        long seconds = millis / 1000;
        long minutes = seconds / 60;
        long secs = seconds % 60;
        long ms = millis % 1000;
        return String.format(Locale.ROOT, "%d:%02d.%03d", minutes, secs, ms);
    }

    public static String formatDate(long epochMillis) {
        if (epochMillis <= 0) return "Never";
        java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
        return fmt.format(new java.util.Date(epochMillis));
    }
}
