package com.coastmc.punishments;

import com.coastmc.api.model.PunishmentType;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.util.ChatUtil;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Step-by-step /punish flow: type -> duration -> configured reason template -> confirm. */
public final class PunishGui {
    private PunishGui() {}

    public static void openType(PunishmentsPlugin plugin, Player staff, String targetName) {
        Menu menu = new Menu() {
            @Override public String title() { return "Punish: " + targetName; }
            @Override public int size() { return 27; }
            @Override protected void build(GuiContainer gui) {
                gui.fill(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
                if (PunishmentCommands.mayPunish(staff, PunishmentType.BAN, true)) gui.set(10, new ItemBuilder(Material.TNT).name("<red>Ban</red>").build(), p -> openDuration(plugin, p, targetName, PunishmentType.BAN, null));
                if (PunishmentCommands.mayPunish(staff, PunishmentType.MUTE, true)) gui.set(12, new ItemBuilder(Material.PAPER).name("<gold>Mute</gold>").build(), p -> openDuration(plugin, p, targetName, PunishmentType.MUTE, null));
                if (PunishmentCommands.mayPunish(staff, PunishmentType.KICK, false)) gui.set(14, new ItemBuilder(Material.IRON_BOOTS).name("<yellow>Kick</yellow>").build(), p -> execute(plugin, p, targetName, PunishmentType.KICK, null, ""));
                if (PunishmentCommands.mayPunish(staff, PunishmentType.WARN, false)) gui.set(16, new ItemBuilder(Material.YELLOW_DYE).name("<gray>Warn</gray>").build(), p -> execute(plugin, p, targetName, PunishmentType.WARN, null, ""));
            }
        };
        menu.open(staff);
    }

    private static void openDuration(PunishmentsPlugin plugin, Player staff, String targetName, PunishmentType type, String ignoredType) {
        Menu menu = new Menu() {
            @Override public String title() { return "Duration"; }
            @Override public int size() { return 27; }
            @Override protected void build(GuiContainer gui) {
                gui.fill(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
                if (PunishmentCommands.mayPunish(staff, type, false)) gui.set(11, new ItemBuilder(Material.CLOCK).name("<white>Permanent</white>").build(), p -> openReason(plugin, p, targetName, type, null));
                gui.set(13, new ItemBuilder(Material.CLOCK).name("<white>7 days</white>").build(), p -> openReason(plugin, p, targetName, type, 7L * 24 * 3600 * 1000));
                gui.set(15, new ItemBuilder(Material.CLOCK).name("<white>30 days</white>").build(), p -> openReason(plugin, p, targetName, type, 30L * 24 * 3600 * 1000));
            }
        };
        menu.open(staff);
    }

    private static void openReason(PunishmentsPlugin plugin, Player staff, String targetName, PunishmentType type, Long durationMillis) {
        var templates = plugin.getConfig().getMapList("templates");
        Menu menu = new Menu() {
            @Override public String title() { return "Reason"; }
            @Override public int size() { return 54; }
            @Override protected void build(GuiContainer gui) {
                gui.fill(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
                int slot = 9;
                for (var t : templates) {
                    Object nameObj = t.get("name"); String name = nameObj == null ? "Reason" : String.valueOf(nameObj);
                    Object reasonObj = t.get("reason"); String reason = reasonObj == null ? "" : String.valueOf(reasonObj);
                    Object typeObj = t.get("type"); String tType = typeObj == null ? type.name() : String.valueOf(typeObj);
                    gui.set(slot++, new ItemBuilder(Material.PAPER).name("<white>" + name + "</white>")
                            .lore(List.of("<gray>Type: " + tType + "</gray>", "<gray>" + reason + "</gray>")).build(),
                            p -> execute(plugin, p, targetName, type, durationMillis, reason));
                    if (slot % 9 == 8) slot++;
                }
                gui.set(49, new ItemBuilder(Material.PAPER).name("<gray>Custom (use /" + type.name().toLowerCase() + ")</gray>").build(), p -> p.closeInventory());
            }
        };
        menu.open(staff);
    }

    static void execute(PunishmentsPlugin plugin, Player staff, String targetName, PunishmentType type, Long durationMillis, String reason) {
        plugin.commands().applyPunishment(staff, targetName, type, durationMillis, reason, "");
    }
}
