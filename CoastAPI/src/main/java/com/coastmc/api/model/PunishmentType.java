package com.coastmc.api.model;

public enum PunishmentType {
    BAN(true), TEMPBAN(true), MUTE(true), TEMPMUTE(true), KICK(false), WARN(false);
    private final boolean enforcing;
    PunishmentType(boolean enforcing) { this.enforcing = enforcing; }
    public boolean isEnforcing() { return enforcing; }
    public boolean isBan() { return this == BAN || this == TEMPBAN; }
    public boolean isMute() { return this == MUTE || this == TEMPMUTE; }
    public boolean isTemporary() { return this == TEMPBAN || this == TEMPMUTE; }
    public static PunishmentType fromString(String s) {
        for (PunishmentType t : values()) if (t.name().equalsIgnoreCase(s)) return t;
        throw new IllegalArgumentException("Unknown punishment type: " + s);
    }
}
