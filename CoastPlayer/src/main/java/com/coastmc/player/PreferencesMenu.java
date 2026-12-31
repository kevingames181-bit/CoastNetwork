package com.coastmc.player;

import com.coastmc.api.model.PlayerProfile;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.function.Consumer;

/** /settings: toggles persisted on the core profile (scoreboard/tab/chat/cosmetics/visibility). */
public final class PreferencesMenu extends Menu {
    private final CoastCorePlugin core;

    public PreferencesMenu(CoastCorePlugin core) { this.core = core; }

    @Override public String title() { return "Settings"; }
    @Override public int size() { return 27; }

    @Override protected void build(GuiContainer gui) {
        Player player = viewer();
        PlayerProfile profile = core.profiles().cached(player.getUniqueId()).orElseGet(() -> {
            PlayerProfile p = new PlayerProfile(player.getUniqueId(), player.getName());
            return p;
        });
        var prefs = profile.getPreferences();
        int slot = 10;
        slot = toggle(gui, slot, Material.BARRIER, "Scoreboard", prefs.isScoreboardVisible(), p -> {
            prefs.setScoreboardVisible(!prefs.isScoreboardVisible());
            core.profiles().save(profile);
            core.scoreboards().refresh(p);
            reopen();
        });
        slot = toggle(gui, slot, Material.PLAYER_HEAD, "Tab list", prefs.isTabVisible(), p -> {
            prefs.setTabVisible(!prefs.isTabVisible());
            core.profiles().save(profile);
            core.tab().refreshAll();
            reopen();
        });
        slot = toggle(gui, slot, Material.BOOK, "Private messages", prefs.isPrivateMessages(), p -> {
            prefs.setPrivateMessages(!prefs.isPrivateMessages());
            core.profiles().save(profile);
            reopen();
        });
        toggle(gui, slot, Material.OAK_SIGN, "Player visibility", prefs.isPlayerVisibility(), p -> {
            prefs.setPlayerVisibility(!prefs.isPlayerVisibility());
            core.profiles().save(profile);
            core.profiles().refreshVisibility();
            reopen();
        });
        toggle(gui, 15, Material.PAPER, "Global chat", prefs.isGlobalChat(), p -> {
            prefs.setGlobalChat(!prefs.isGlobalChat());
            core.profiles().save(profile);
            reopen();
        });
        toggle(gui, 16, Material.BLAZE_POWDER, "Cosmetics visible", prefs.isCosmeticsVisible(), p -> {
            prefs.setCosmeticsVisible(!prefs.isCosmeticsVisible());
            core.profiles().save(profile);
            reopen();
        });
    }

    private int toggle(GuiContainer gui, int slot, Material material, String label, boolean value, Consumer<Player> click) {
        var builder = new ItemBuilder(material)
                .name("<white>" + label + "</white>")
                .lore(java.util.List.of(value ? "<green>Enabled</green>" : "<red>Disabled</red>", "<gray>Click to toggle</gray>"));
        if (value) builder.glow();
        gui.set(slot, builder.build(), click);
        return slot + 1;
    }
}
