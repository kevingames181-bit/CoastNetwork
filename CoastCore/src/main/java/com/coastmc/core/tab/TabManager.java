package com.coastmc.core.tab;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.api.RankInfoProvider;
import com.coastmc.core.util.ChatUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicesManager;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tab list: MiniMessage header/footer layouts from tablist.yml, rank prefixes
 * and suffixes plus sorting via RankInfoProvider (registered by CoastTab /
 * CoastPermissions), player-list names per player.
 */
public final class TabManager {
    public record Layout(List<String> header, List<String> footer) {}

    private final CoastCorePlugin plugin;
    private final Map<String, Layout> layouts = new ConcurrentHashMap<>();
    private volatile String activeLayout = "default";

    public TabManager(CoastCorePlugin plugin) { this.plugin = plugin; }

    public void registerLayout(String name, Layout layout) { layouts.put(name.toLowerCase(Locale.ROOT), layout); }
    public void setActiveLayout(String name) { this.activeLayout = name == null ? "default" : name.toLowerCase(Locale.ROOT); }
    public String activeLayout() { return activeLayout; }

    public RankInfoProvider rankProvider() {
        ServicesManager services = Bukkit.getServicesManager();
        return services.load(RankInfoProvider.class);
    }

    public void loadDefaults() {
        var config = plugin.configManager().get("tablist.yml");
        String configured = plugin.getConfig().getString("tab.layout", "default");
        if (configured != null) setActiveLayout(configured);
        var section = config.getConfigurationSection("layouts");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                String path = "layouts." + name;
                layouts.put(name.toLowerCase(Locale.ROOT), new Layout(
                        config.getStringList(path + ".header"), config.getStringList(path + ".footer")));
            }
        }
        if (!layouts.containsKey("default")) {
            layouts.put("default", new Layout(List.of("<#A855F7><bold>CoastMC</bold>"),
                    List.of("<gray>%server_online% online</gray>")));
        }
    }

    public void refreshAll() {
        if (!plugin.getConfig().getBoolean("tab.enabled", true)) return;
        Layout layout = layouts.getOrDefault(activeLayout, layouts.get("default"));
        if (layout == null) return;
        RankInfoProvider ranks = rankProvider();
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean prefVisible = plugin.profiles().cached(player.getUniqueId())
                    .map(p -> p.getPreferences().isTabVisible()).orElse(true);
            if (!prefVisible) {
                player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
                player.playerListName(player.displayName());
                continue;
            }
            Component header = join(layout.header(), player);
            Component footer = join(layout.footer(), player);
            player.sendPlayerListHeaderAndFooter(header, footer);

            for (Player target : Bukkit.getOnlinePlayers()) {
                String prefix = ranks == null ? "" : safePrefix(ranks, target);
                String suffix = ranks == null ? "" : safeSuffix(ranks, target);
                Component listName = ChatUtil.parse(prefix)
                        .append(ChatUtil.parse(suffix.isEmpty() ? "%player_name%" : "%player_name%" + suffix,
                                Map.of("player_name", target.getName())));
                target.playerListName(listName);
                int weight = ranks == null ? 0 : safeWeight(ranks, target);
                target.setPlayerListOrder(1000 - weight);
            }
        }
    }

    private Component join(List<String> lines, Player viewer) {
        Component out = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) out = out.append(Component.newline());
            out = out.append(ChatUtil.parse(plugin.resolve(lines.get(i), viewer), plugin.placeholderValues(viewer, Map.of())));
        }
        return out;
    }

    private String safePrefix(RankInfoProvider ranks, Player p) { try { return ranks.prefix(p) == null ? "" : ranks.prefix(p); } catch (Exception e) { return ""; } }
    private String safeSuffix(RankInfoProvider ranks, Player p) { try { return ranks.suffix(p) == null ? "" : ranks.suffix(p); } catch (Exception e) { return ""; } }
    private int safeWeight(RankInfoProvider ranks, Player p) { try { return ranks.sortWeight(p); } catch (Exception e) { return 0; } }
}
