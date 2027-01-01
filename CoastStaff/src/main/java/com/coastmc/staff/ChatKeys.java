package com.coastmc.staff;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

final class ChatKeys {
    private final StaffPlugin plugin;
    private boolean broken;

    ChatKeys(StaffPlugin plugin) { this.plugin = plugin; }

    void resend(Player target) {
        int[] runs = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (broken || !target.isOnline() || plugin.manager().isVanished(target.getUniqueId()) || ++runs[0] > 30) {
                task.cancel();
                return;
            }
            try {
                Object packet = packet(handle(target));
                for (Player viewer : Bukkit.getOnlinePlayers())
                    if (!viewer.equals(target) && viewer.canSee(target)) send(viewer, packet);
            } catch (ReflectiveOperationException | RuntimeException ex) {
                broken = true;
                plugin.getLogger().warning("Could not resend chat keys: " + ex);
            }
        }, 1L, 2L);
    }

    private static Object handle(Player player) throws ReflectiveOperationException {
        return player.getClass().getMethod("getHandle").invoke(player);
    }

    private static Object packet(Object handle) throws ReflectiveOperationException {
        ClassLoader loader = handle.getClass().getClassLoader();
        String name = "net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket";
        Class<?> action = Class.forName(name + "$Action", true, loader);
        Constructor<?> constructor = Class.forName(name, true, loader).getConstructor(action, handle.getClass());
        return constructor.newInstance(action.getField("INITIALIZE_CHAT").get(null), handle);
    }

    private static void send(Player viewer, Object packet) throws ReflectiveOperationException {
        Object handle = handle(viewer);
        Object connection = handle.getClass().getField("connection").get(handle);
        Class<?> type = Class.forName("net.minecraft.network.protocol.Packet", true, handle.getClass().getClassLoader());
        Method send = connection.getClass().getMethod("send", type);
        send.invoke(connection, packet);
    }
}
