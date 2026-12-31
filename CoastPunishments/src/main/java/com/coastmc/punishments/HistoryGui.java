package com.coastmc.punishments;

import com.coastmc.api.model.Punishment;
import com.coastmc.api.permission.DurationParser;
import com.coastmc.api.util.TimeUtil;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.gui.PaginatedMenu;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Paginated punishment history / reports display. */
public final class HistoryGui extends PaginatedMenu {
    private final String targetName;
    private final List<Punishment> entries;
    private final boolean reports;

    public HistoryGui(String targetName, List<Punishment> entries, boolean reports) {
        this.targetName = targetName; this.entries = entries; this.reports = reports;
    }

    @Override public String title() { return (reports ? "Reports: " : "History: ") + targetName; }

    @Override protected List<ItemStack> items(Player player) {
        return entries.stream().map(p -> {
            Material material = switch (p.getType()) {
                case BAN, TEMPBAN -> Material.TNT;
                case MUTE, TEMPMUTE -> Material.PAPER;
                case KICK -> Material.IRON_BOOTS;
                case WARN -> Material.YELLOW_DYE;
            };
            String status = p.isRevoked() ? "<gray>Revoked by " + p.getRevokedBy() + "</gray>"
                    : p.isActive(System.currentTimeMillis()) ? "<red>Active</red>" : "<gray>Expired/closed</gray>";
            return new ItemBuilder(material)
                    .name("<white>" + p.getType().name() + "</white>")
                    .lore(List.of(
                            "<gray>Reason: <white>" + safe(p.getReason()) + "</white></gray>",
                            "<gray>By: <white>" + safe(p.getIssuerName()) + "</white></gray>",
                            "<gray>Date: <white>" + TimeUtil.formatDate(p.getCreatedAt()) + "</white></gray>",
                            "<gray>Expires: <white>" + DurationParser.formatRemaining(p.getExpiresAt(), System.currentTimeMillis()) + "</white></gray>",
                            status,
                            p.getEvidence() == null || p.getEvidence().isBlank() ? "<gray></gray>" : "<gray>Evidence: <white>" + safe(p.getEvidence()) + "</white></gray>"))
                    .build();
        }).toList();
    }

    @Override protected void onItemClick(Player player, int index, ItemStack item) {
        // Read-only inspection menu.
    }

    private String safe(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }
}
