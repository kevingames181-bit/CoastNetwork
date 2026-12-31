package com.coastmc.core.scoreboard;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player sidebar scoreboards. Layouts are YAML templates (registered by
 * CoastCore defaults or by CoastScoreboard for server-specific variants),
 * placeholders are resolved per refresh, lines can be permission-conditional
 * with a leading "[perm:node]" / "[perm:!node]" marker and animated by
 * separating frames with " | ".
 */
public final class ScoreboardManager {
    public record Layout(String title, List<String> lines, boolean animated) {}

    private static final String[] ENTRIES = {"§0","§1","§2","§3","§4","§5","§6","§7","§8","§9","§a","§b","§c","§d","§e"};

    private final CoastCorePlugin plugin;
    private final Map<String, Layout> layouts = new ConcurrentHashMap<>();
    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();
    private final Set<UUID> shown = ConcurrentHashMap.newKeySet();
    private volatile String activeLayout = "default";
    private long refreshCounter = 0;

    public ScoreboardManager(CoastCorePlugin plugin) { this.plugin = plugin; }

    public void registerLayout(String name, Layout layout) { layouts.put(name.toLowerCase(Locale.ROOT), layout); }
    public void setActiveLayout(String name) { this.activeLayout = name == null ? "default" : name.toLowerCase(Locale.ROOT); }
    public String activeLayout() { return activeLayout; }
    public Set<String> layoutNames() { return Set.copyOf(layouts.keySet()); }

    public void loadDefaults() {
        var config = plugin.configManager().get("scoreboard.yml");
        String configured = plugin.getConfig().getString("scoreboard.layout", "default");
        if (configured != null) setActiveLayout(configured);
        var section = config.getConfigurationSection("layouts");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                String path = "layouts." + name;
                layouts.put(name.toLowerCase(Locale.ROOT), new Layout(
                        config.getString(path + ".title", "<#A855F7><bold>CoastMC</bold>"),
                        config.getStringList(path + ".lines"),
                        config.getBoolean(path + ".animated", true)));
            }
        }
        if (!layouts.containsKey("default")) {
            layouts.put("default", new Layout("<#A855F7><bold>CoastMC</bold>",
                    List.of("<gray>Player: <#C084FC>%player_name%</gray>", "<gray>Online: <#C084FC>%server_online%</gray>"), true));
        }
    }

    public void shutdownPlayer(UUID uuid) {
        boards.remove(uuid);
        shown.remove(uuid);
    }

    public void refreshAll() {
        refreshCounter++;
        if (!plugin.getConfig().getBoolean("scoreboard.enabled", true)) return;
        Layout layout = layouts.getOrDefault(activeLayout, layouts.get("default"));
        if (layout == null) return;
        for (Player player : Bukkit.getOnlinePlayers()) refresh(player, layout);
    }

    public void refresh(Player player) {
        Layout layout = layouts.getOrDefault(activeLayout, layouts.get("default"));
        if (layout != null) refresh(player, layout);
    }

    private void refresh(Player player, Layout layout) {
        boolean prefVisible = plugin.profiles().cached(player.getUniqueId())
                .map(p -> p.getPreferences().isScoreboardVisible()).orElse(true);
        if (!prefVisible) {
            if (shown.remove(player.getUniqueId())) player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            return;
        }
        Scoreboard board = boards.computeIfAbsent(player.getUniqueId(), id -> Bukkit.getScoreboardManager().getNewScoreboard());
        Objective objective = board.getObjective("coast_sidebar");
        if (objective == null) {
            objective = board.registerNewObjective("coast_sidebar", Criteria.DUMMY,
                    ChatUtil.parse(plugin.resolve(layout.title(), player), placeholdersFor(player)));
            objective.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.SIDEBAR);
        } else {
            objective.displayName(ChatUtil.parse(plugin.resolve(layout.title(), player), placeholdersFor(player)));
        }

        List<String> visible = new ArrayList<>();
        for (String raw : layout.lines()) {
            String line = raw;
            if (line.startsWith("[perm:")) {
                int end = line.indexOf(']');
                if (end > 0) {
                    String condition = line.substring(6, end);
                    boolean negate = condition.startsWith("!");
                    String node = negate ? condition.substring(1) : condition;
                    boolean pass = player.hasPermission(node.trim());
                    if (negate) pass = !pass;
                    if (!pass) continue;
                    line = line.substring(end + 1).trim();
                }
            }
            if (layout.animated() && line.contains(" | ")) {
                String[] frames = line.split(" \\| ");
                line = frames[(int) (refreshCounter % frames.length)];
            }
            visible.add(line);
            if (visible.size() >= 15) break;
        }

        int score = visible.size();
        for (int i = 0; i < ENTRIES.length; i++) {
            String entry = ENTRIES[i];
            Team team = board.getTeam("coast_" + i);
            if (team == null) team = board.registerNewTeam("coast_" + i);
            if (!team.hasEntry(entry)) team.addEntry(entry);
            if (i < visible.size()) {
                Component rendered = ChatUtil.parse(plugin.resolve(visible.get(i), player), placeholdersFor(player));
                team.prefix(rendered);
                team.suffix(Component.empty());
                objective.getScore(entry).setScore(score - i);
            } else {
                team.prefix(Component.empty());
                board.resetScores(entry);
            }
        }
        if (shown.add(player.getUniqueId()) || player.getScoreboard() != board) player.setScoreboard(board);
    }

    private Map<String, String> placeholdersFor(Player player) {
        return plugin.placeholderValues(player, Map.of());
    }
}
