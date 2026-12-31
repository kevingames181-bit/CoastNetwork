package com.coastmc.api.voting;

/** World-time options for environment voting. Values are Minecraft world times. */
public enum EnvironmentOption {
    DAY(1000L, "Day"),
    SUNSET(12000L, "Sunset"),
    NIGHT(17500L, "Night");

    private final long worldTime;
    private final String displayName;
    EnvironmentOption(long worldTime, String displayName) { this.worldTime = worldTime; this.displayName = displayName; }
    public long worldTime() { return worldTime; }
    public String displayName() { return displayName; }
    public static EnvironmentOption fromString(String s) {
        for (EnvironmentOption e : values()) if (e.name().equalsIgnoreCase(s)) return e;
        return DAY;
    }
}
