package com.coastmc.api.cosmetics;

public record Cosmetic(String id, CosmeticCategory category, String displayName, String permission,
                       String material, String effect) {
    public boolean isFree() { return permission == null || permission.isBlank(); }
}
