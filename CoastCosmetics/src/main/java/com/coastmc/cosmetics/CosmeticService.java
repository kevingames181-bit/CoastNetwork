package com.coastmc.cosmetics;

import com.coastmc.api.cosmetics.Cosmetic;
import com.coastmc.api.cosmetics.CosmeticCategory;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.UUID;

/** API other CoastMC modules (gamemodes, lobby) call for cosmetic effects. */
public interface CosmeticService {
    void select(UUID player, CosmeticCategory category, String cosmeticId);
    Optional<String> selected(UUID player, CosmeticCategory category);
    Optional<Cosmetic> cosmetic(String id);
    void playVictory(Player player);
    void playKill(Player killer, Player victim);
    void playDeath(Player victim);
}
