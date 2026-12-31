package com.coastmc.api.permission;

import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses punishment / temporary-permission durations such as {@code 30d},
 * {@code 12h30m}, {@code 2w}, {@code 45s}, {@code 1mo}, {@code 1y}.
 * {@code perm}, {@code permanent} and {@code forever} return {@link Optional#empty() empty}
 * via {@link #parseNullable(String)}.
 */
public final class DurationParser {
    private static final Pattern PART = Pattern.compile("(\\d+)\\s*(mo|ms|s|m|h|d|w|y)", Pattern.CASE_INSENSITIVE);
    private DurationParser() {}

    public static boolean isPermanentToken(String input) {
        if (input == null) return true;
        String s = input.trim().toLowerCase(Locale.ROOT);
        return s.isEmpty() || s.equals("perm") || s.equals("permanent") || s.equals("forever") || s.equals("-1");
    }

    /** @return duration, or null for permanent tokens. @throws IllegalArgumentException on malformed input. */
    public static Duration parseNullable(String input) {
        if (isPermanentToken(input)) return null;
        String s = input.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        Matcher matcher = PART.matcher(s);
        long totalMillis = 0;
        int matched = 0;
        while (matcher.find()) {
            long amount = Long.parseLong(matcher.group(1));
            long unitMillis = switch (matcher.group(2).toLowerCase(Locale.ROOT)) {
                case "ms" -> 1L;
                case "s" -> 1000L;
                case "m" -> 60_000L;
                case "h" -> 3_600_000L;
                case "d" -> 86_400_000L;
                case "w" -> 604_800_000L;
                case "mo" -> 30L * 86_400_000L;
                case "y" -> 365L * 86_400_000L;
                default -> throw new IllegalArgumentException("Unknown duration unit in: " + input);
            };
            totalMillis += amount * unitMillis;
            matched++;
        }
        if (matched == 0 || totalMillis <= 0) throw new IllegalArgumentException("Invalid duration '" + input + "'. Examples: 30d, 12h, 7d12h, perm");
        return Duration.ofMillis(totalMillis);
    }

    public static Duration parse(String input) {
        Duration d = parseNullable(input);
        if (d == null) throw new IllegalArgumentException("Duration must not be permanent: " + input);
        return d;
    }

    /** Human readable remaining time, e.g. "2d 4h", "35m", "12s", "Permanent". */
    public static String formatRemaining(Long expiresAtMillis, long nowMillis) {
        if (expiresAtMillis == null) return "Permanent";
        long remaining = Math.max(0, expiresAtMillis - nowMillis);
        if (remaining <= 0) return "Expired";
        long seconds = remaining / 1000;
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + minutes + "m";
        if (minutes > 0) return minutes + "m " + secs + "s";
        return secs + "s";
    }

    public static String formatDurationLong(long millis) {
        if (millis < 0) return "Permanent";
        long seconds = millis / 1000;
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hours > 0) sb.append(hours).append("h ");
        if (minutes > 0) sb.append(minutes).append("m ");
        if (secs > 0 || sb.isEmpty()) sb.append(secs).append("s");
        return sb.toString().trim();
    }
}
