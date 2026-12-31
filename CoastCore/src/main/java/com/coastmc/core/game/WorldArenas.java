package com.coastmc.core.game;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.data.BlockData;

import java.util.Locale;

/** Dedicated-world / arena-slot helpers shared by the gamemodes. */
public final class WorldArenas {
    private WorldArenas() {}

    public static World ensureWorld(String name) {
        World world = Bukkit.getWorld(name);
        if (world != null) return world;
        WorldCreator creator = new WorldCreator(name);
        creator.type(WorldType_FLAT);
        creator.generatorSettings("{\"layers\":[{\"block\":\"air\",\"height\":1},{\"block\":\"bedrock\",\"height\":1}],\"biome\":\"minecraft:the_void\"}");
        world = creator.createWorld();
        if (world != null) {
            world.setAutoSave(false);
            world.setGameRule(org.bukkit.GameRule.KEEP_INVENTORY, false);
        }
        return world;
    }

    private static final org.bukkit.WorldType WorldType_FLAT = org.bukkit.WorldType.FLAT;

    /** Arena origin (floor corner) for an instance index in the dedicated world. */
    public static Location arenaOrigin(World world, int instance, int size, int floorY) {
        int offsetX = instance * (size + 32);
        return new Location(world, offsetX, floorY, 0);
    }

    public static Location center(Location origin, int size, int heightAboveFloor) {
        return new Location(origin.getWorld(),
                origin.getX() + size / 2.0 + 0.5, origin.getY() + heightAboveFloor, origin.getZ() + size / 2.0 + 0.5,
                origin.getYaw(), origin.getPitch());
    }

    public static void buildFloor(Location origin, int size, Material material) {
        clearBox(origin, size, 12);
        BlockData data = material.createBlockData();
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++)
                origin.getWorld().getBlockAt(origin.getBlockX() + x, origin.getBlockY(), origin.getBlockZ() + z).setBlockData(data, false);
    }

    public static void clearBox(Location origin, int size, int height) {
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++)
                for (int y = 0; y <= height; y++) {
                    var block = origin.getWorld().getBlockAt(origin.getBlockX() + x, origin.getBlockY() + y, origin.getBlockZ() + z);
                    if (y > 0) block.setType(Material.AIR, false);
                }
    }

    public static void setBlock(Location origin, int dx, int dy, int dz, Material material) {
        if (origin.getWorld() == null) return;
        origin.getWorld().getBlockAt(origin.getBlockX() + dx, origin.getBlockY() + dy, origin.getBlockZ() + dz)
                .setType(material, false);
    }

    public static Material material(String name, Material fallback) {
        if (name == null) return fallback;
        try { return Material.valueOf(name.trim().toUpperCase(Locale.ROOT)); }
        catch (Exception ex) { return fallback; }
    }
}
