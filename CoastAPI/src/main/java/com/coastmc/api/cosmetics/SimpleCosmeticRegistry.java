package com.coastmc.api.cosmetics;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class SimpleCosmeticRegistry implements CosmeticRegistry {
    private final Map<String, Cosmetic> cosmetics = new ConcurrentHashMap<>();
    @Override public void register(Cosmetic c) { cosmetics.put(c.id().toLowerCase(Locale.ROOT), c); }
    @Override public Optional<Cosmetic> get(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(cosmetics.get(id.toLowerCase(Locale.ROOT)));
    }
    @Override public List<Cosmetic> byCategory(CosmeticCategory category) {
        List<Cosmetic> out = new ArrayList<>();
        for (Cosmetic c : cosmetics.values()) if (c.category() == category) out.add(c);
        out.sort(Comparator.comparing(Cosmetic::displayName));
        return out;
    }
    @Override public List<Cosmetic> all() { return List.copyOf(cosmetics.values()); }
}
