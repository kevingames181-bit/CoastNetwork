package com.coastmc.api.cosmetics;

import java.util.List;
import java.util.Optional;

public interface CosmeticRegistry {
    void register(Cosmetic cosmetic);
    Optional<Cosmetic> get(String id);
    List<Cosmetic> byCategory(CosmeticCategory category);
    List<Cosmetic> all();
}
