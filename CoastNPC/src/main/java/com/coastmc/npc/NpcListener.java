package com.coastmc.npc;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

public final class NpcListener implements Listener {
    private final NpcManager manager;
    public NpcListener(NpcManager manager) { this.manager = manager; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) { handle(event); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractAt(PlayerInteractAtEntityEvent event) { handle(event); }

    private void handle(org.bukkit.event.player.PlayerInteractEvent event) {}

    private void handle(PlayerInteractEntityEvent event) {
        String id = manager.npcIdOf(event.getRightClicked());
        if (id == null) return;
        event.setCancelled(true);
        manager.get(id).ifPresent(def -> manager.execute(event.getPlayer(), def));
    }

    private void handle(PlayerInteractAtEntityEvent event) {
        String id = manager.npcIdOf(event.getRightClicked());
        if (id == null) return;
        event.setCancelled(true);
        manager.get(id).ifPresent(def -> manager.execute(event.getPlayer(), def));
    }
}
