package com.coastmc.servermanager;

import org.bukkit.Bukkit;

final class BukkitAsync {
    private BukkitAsync() {}
    static void run(Runnable runnable) {
        if (Bukkit.getServer() == null) { runnable.run(); return; }
        Bukkit.getScheduler().runTaskAsynchronously(com.coastmc.core.CoastCorePlugin.instance(), runnable);
    }
}
