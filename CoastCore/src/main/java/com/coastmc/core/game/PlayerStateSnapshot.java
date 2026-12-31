package com.coastmc.core.game;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/**
 * Full player state capture/restore used by minigames and staff mode:
 * inventory (incl. armour/offhand), gamemode, XP, health, food and location.
 */
public final class PlayerStateSnapshot {
    private ItemStack[] contents;
    private int heldSlot;
    private GameMode gameMode;
    private int level;
    private float exp;
    private double health;
    private int foodLevel;
    private float saturation;
    private Location location;
    private boolean allowFlight;
    private java.util.Collection<PotionEffect> effects;

    private PlayerStateSnapshot(Player player) {
        this.contents = clone(player.getInventory().getContents());
        this.heldSlot = player.getInventory().getHeldItemSlot();
        this.gameMode = player.getGameMode();
        this.level = player.getLevel();
        this.exp = player.getExp();
        this.health = player.getHealth();
        this.foodLevel = player.getFoodLevel();
        this.saturation = player.getSaturation();
        this.location = player.getLocation().clone();
        this.allowFlight = player.getAllowFlight();
        this.effects = player.getActivePotionEffects().stream().map(e -> new PotionEffect(e.getType(), e.getDuration(), e.getAmplifier(), e.isAmbient(), e.hasParticles(), e.hasIcon())).toList();
    }

    public static PlayerStateSnapshot capture(Player player) { return new PlayerStateSnapshot(player); }

    public void restore(Player player) {
        player.getInventory().setContents(clone(contents));
        player.getInventory().setHeldItemSlot(heldSlot);
        player.setGameMode(gameMode);
        player.setLevel(level);
        player.setExp(exp);
        player.setHealth(Math.min(Math.max(1.0, health), player.getMaxHealth()));
        player.setFoodLevel(foodLevel);
        player.setSaturation(saturation);
        player.setAllowFlight(allowFlight);
        player.getActivePotionEffects().forEach(e -> player.removePotionEffect(e.getType()));
        effects.forEach(player::addPotionEffect);
        if (location != null) player.teleport(location);
        player.updateInventory();
    }

    public Location location() { return location == null ? null : location.clone(); }
    public ItemStack[] contents() { return clone(contents); }
    public int heldSlot() { return heldSlot; }
    public org.bukkit.GameMode gameMode() { return gameMode; }
    public int level() { return level; }
    public float exp() { return exp; }
    public double health() { return health; }
    public int foodLevel() { return foodLevel; }
    public float saturation() { return saturation; }
    public boolean allowFlight() { return allowFlight; }
    public java.util.Collection<PotionEffect> effects() { return effects; }

    /** Rebuilds a snapshot from serialised parts (staff-mode persistence across disconnects). */
    public static PlayerStateSnapshot fromData(ItemStack[] contents, int heldSlot, org.bukkit.GameMode gameMode,
                                               int level, float exp, double health, int foodLevel, float saturation,
                                               Location location, boolean allowFlight,
                                               java.util.Collection<PotionEffect> effects) {
        PlayerStateSnapshot s = new PlayerStateSnapshot();
        s.contents = clone(contents); s.heldSlot = heldSlot; s.gameMode = gameMode; s.level = level; s.exp = exp;
        s.health = health; s.foodLevel = foodLevel; s.saturation = saturation;
        s.location = location == null ? null : location.clone(); s.allowFlight = allowFlight;
        s.effects = effects == null ? java.util.List.of() : java.util.List.copyOf(effects);
        return s;
    }
    private PlayerStateSnapshot() {
        this.contents = new ItemStack[0]; this.heldSlot = 0; this.gameMode = org.bukkit.GameMode.SURVIVAL;
        this.level = 0; this.exp = 0; this.health = 20; this.foodLevel = 20; this.saturation = 5;
        this.location = null; this.allowFlight = false; this.effects = java.util.List.of();
    }

    private static ItemStack[] clone(ItemStack[] in) {
        if (in == null) return new ItemStack[0];
        ItemStack[] out = new ItemStack[in.length];
        for (int i = 0; i < in.length; i++) out[i] = in[i] == null ? null : in[i].clone();
        return out;
    }
}
