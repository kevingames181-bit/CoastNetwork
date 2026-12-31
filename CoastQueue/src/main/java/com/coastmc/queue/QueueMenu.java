package com.coastmc.queue;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Backend queue menu: joining delegates to the proxy queue over the bridge. */
public final class QueueMenu extends Menu {
    private final CoastCorePlugin core;
    private final QueuePlugin plugin;

    public QueueMenu(CoastCorePlugin core, QueuePlugin plugin) { this.core = core; this.plugin = plugin; }

    @Override public String title() { return "Queues"; }
    @Override public int size() { return 27; }

    @Override protected void build(GuiContainer gui) {
        gui.border(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
        var queues = plugin.getConfig().getMapList("queues");
        int slot = 10;
        for (Map<String, Object> raw : (List<Map<String, Object>>) (List<?>) queues) {
            String group = String.valueOf(raw.getOrDefault("group", "LOBBY")).toUpperCase(java.util.Locale.ROOT);
            String display = String.valueOf(raw.getOrDefault("display", group));
            Material material = ItemBuilder.material(String.valueOf(raw.getOrDefault("material", "PAPER")), Material.PAPER);
            var state = core.bridgeClient().queueState(viewer().getUniqueId())
                    .filter(s -> s.group().equalsIgnoreCase(group));
            List<String> lore = new ArrayList<>();
            if (state.isPresent()) lore.add("<gray>Position: <#C084FC>" + state.get().position() + "/" + state.get().size() + "</#C084FC></gray>");
            lore.add("<gray>Click to " + (state.isPresent() ? "leave" : "join") + "</gray>");
            final String g = group;
            var builder = new ItemBuilder(material).name("<white>" + display + "</white>").lore(lore);
            if (state.isPresent()) builder.glow();
            gui.set(slot++, builder.build(), p -> {
                if (state.isPresent()) core.bridgeClient().queueLeave(p, g);
                else core.bridgeClient().queueJoin(p, g);
                p.closeInventory();
            });
            if (slot % 9 == 8) slot++;
        }
    }
}
