package com.coastmc.menus;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.bridge.BridgeClient;
import com.coastmc.core.config.CoastConfigManager;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.util.ChatUtil;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * YAML-driven menus (menus section of config.yml). Buttons support explicit
 * slots or sequential placement, permission gating and actions:
 * OPEN_MENU:id, SERVER:name, GROUP:name, QUEUE:group, COMMAND:cmd, MESSAGE:text.
 * The special "server-selector" menu is generated live from the proxy status
 * snapshot (bridge), falling back to configured groups before the first snapshot.
 */
public final class MenuDefinitionManager {
    private final MenusPlugin plugin;
    private final CoastCorePlugin core;
    private final CoastConfigManager configs;

    public MenuDefinitionManager(MenusPlugin plugin, CoastCorePlugin core, CoastConfigManager configs) {
        this.plugin = plugin; this.core = core; this.configs = configs;
    }

    public boolean hasMenu(String id) {
        return configs.get("config.yml").contains("menus." + id.toLowerCase(Locale.ROOT));
    }

    public Set<String> menuIds() {
        var section = configs.get("config.yml").getConfigurationSection("menus");
        return section == null ? Set.of() : new TreeSet<>(section.getKeys(false));
    }

    public void open(Player player, String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (key.equals("server-selector")) { openServerSelector(player); return; }
        var cfg = configs.get("config.yml");
        String path = "menus." + key;
        if (!cfg.contains(path)) {
            player.sendMessage(ChatUtil.message("<red>Unknown menu: " + id + "</red>"));
            return;
        }
        String title = cfg.getString(path + ".title", key);
        int size = cfg.getInt(path + ".size", 54);
        List<Map<String, Object>> items = (List<Map<String, Object>>) (List<?>) cfg.getMapList(path + ".items");
        Menu menu = new Menu() {
            @Override public String title() { return title; }
            @Override public int size() { return size; }
            @Override protected void build(GuiContainer gui) {
                gui.border(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
                int sequential = 9;
                for (Map<String, Object> raw : items) {
                    String permission = raw.get("permission") == null ? "" : String.valueOf(raw.get("permission"));
                    if (!permission.isBlank() && !viewer().hasPermission(permission)) continue;
                    int slot = raw.get("slot") instanceof Number n ? n.intValue() : sequential;
                    if (!raw.containsKey("slot")) {
                        while (slot % 9 == 0 || slot % 9 == 8) slot++;
                        sequential = slot + 1;
                    }
                    Material material = ItemBuilder.material(String.valueOf(raw.getOrDefault("material", "PAPER")), Material.PAPER);
                    String name = String.valueOf(raw.getOrDefault("name", " "));
                    @SuppressWarnings("unchecked") List<String> lore = raw.get("lore") instanceof List<?> l
                            ? l.stream().map(String::valueOf).toList() : List.of();
                    String action = raw.get("action") == null ? "" : String.valueOf(raw.get("action"));
                    var builder = new ItemBuilder(material).name(name).lore(lore);
                    if (Boolean.TRUE.equals(raw.get("glow"))) builder.glow();
                    final String act = action;
                    gui.set(slot, builder.build(), p -> execute(p, act));
                }
                gui.set(size() - 1, new ItemBuilder(Material.BARRIER).name("<#FF5555>Close</#FF5555>").build(), Player::closeInventory);
            }
        };
        menu.open(player);
    }

    private void openServerSelector(Player player) {
        core.bridgeClient().requestStatus(player);
        Menu menu = new Menu() {
            @Override public String title() { return "<#A855F7><bold>Servers</bold>"; }
            @Override public int size() { return 54; }
            @Override protected void build(GuiContainer gui) {
                gui.border(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
                var snapshot = core.bridgeClient().statusSnapshot();
                int slot = 9;
                if (snapshot.isEmpty()) {
                    for (String group : plugin.getConfig().getStringList("fallback-groups")) {
                        Material material = groupMaterial(group);
                        final String g = group;
                        gui.set(slot++, new ItemBuilder(material).name("<white>" + group + "</white>")
                                .lore(List.of("<gray>Connecting…</gray>", "<gray>Click to connect</gray>")).build(),
                                p -> { p.closeInventory(); execute(p, "GROUP:" + g); });
                        if (slot % 9 == 8) slot++;
                    }
                } else {
                    for (BridgeClient.ServerStatus status : snapshot.values()) {
                        Material material = groupMaterial(status.group());
                        String state = status.maintenance() ? "<yellow>Maintenance</yellow>"
                                : status.online() ? "<green>Online</green> <gray>" + status.players() + "/" + status.max() + "</gray>" : "<red>Offline</red>";
                        final String serverName = status.name();
                        final String groupName = status.group();
                        var builder = new ItemBuilder(material).name("<white>" + status.name() + "</white>")
                                .lore(List.of("<gray>Group: <white>" + status.group() + "</white></gray>", state, "<gray>Click to connect</gray>"));
                        if (status.online()) builder.glow();
                        gui.set(slot++, builder.build(), p -> { p.closeInventory(); execute(p, "SERVER:" + serverName); });
                        if (slot % 9 == 8) slot++;
                        if (slot >= 45) break;
                    }
                }
            }
        };
        menu.open(player);
    }

    private Material groupMaterial(String group) {
        String name = plugin.getConfig().getString("server-item-materials." + group.toUpperCase(Locale.ROOT), "PAPER");
        return ItemBuilder.material(name, Material.PAPER);
    }

    public void execute(Player player, String action) {
        if (action == null || action.isBlank()) return;
        int split = action.indexOf(':');
        String type = (split > 0 ? action.substring(0, split) : action).trim().toUpperCase(Locale.ROOT);
        String value = split > 0 ? action.substring(split + 1).trim() : "";
        switch (type) {
            case "OPEN_MENU", "MENU" -> open(player, value);
            case "SERVER" -> { player.closeInventory(); core.bridgeClient().transfer(player, value, false); }
            case "GROUP" -> { player.closeInventory(); core.bridgeClient().transfer(player, value, true); }
            case "QUEUE" -> { player.closeInventory(); core.bridgeClient().queueJoin(player, value); }
            case "COMMAND" -> player.performCommand(value.startsWith("/") ? value.substring(1) : value);
            case "MESSAGE" -> player.sendMessage(ChatUtil.parse(value, Map.of("player_name", player.getName())));
            case "CLOSE" -> player.closeInventory();
            default -> player.sendMessage(ChatUtil.message("<red>Unknown menu action: " + type + "</red>"));
        }
    }
}
