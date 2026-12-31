package com.coastmc.api.cosmetics;

public enum CosmeticCategory {
    PARTICLE_TRAIL("Particle Trail"),
    VICTORY("Victory Effect"),
    PROJECTILE("Projectile Effect"),
    KILL("Kill Effect"),
    DEATH("Death Effect"),
    GADGET("Gadget");

    private final String displayName;
    CosmeticCategory(String displayName) { this.displayName = displayName; }
    public String displayName() { return displayName; }
}
