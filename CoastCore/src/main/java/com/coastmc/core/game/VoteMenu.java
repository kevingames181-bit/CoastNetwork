package com.coastmc.core.game;

import com.coastmc.api.voting.VotingService;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.Function;

/**
 * Live GUI voting shared by all gamemodes (map / environment / team / modifier votes).
 * Counts refresh every second while the menu is open; clicking changes your ballot.
 */
public final class VoteMenu extends Menu {
    public record Option(String id, String display, Material material, List<String> description) {}

    private final String title;
    private final String sessionId;
    private final List<Option> options;
    private final VotingService voting;
    private final Function<Player, Integer> weightFunction;
    private final Runnable onVoted;

    public VoteMenu(String title, String sessionId, List<Option> options, VotingService voting,
                    Function<Player, Integer> weightFunction, Runnable onVoted) {
        this.title = title;
        this.sessionId = sessionId;
        this.options = options;
        this.voting = voting;
        this.weightFunction = weightFunction;
        this.onVoted = onVoted;
    }

    @Override public String title() { return title; }
    @Override public int size() { return 27; }

    @Override protected void build(GuiContainer gui) {
        var session = voting.session(sessionId);
        Map<String, Integer> counts = session == null ? Map.of() : session.countsSnapshot();
        int total = session == null ? 0 : session.voterCount();
        int start = 13 - (options.size() - 1);
        if (start < 2) start = Math.max(2, (27 - options.size() * 2) / 2);
        for (int i = 0; i < options.size(); i++) {
            Option option = options.get(i);
            int slot = Math.min(25, start + i * 2);
            List<String> lore = new ArrayList<>(option.description());
            lore.add("<gray>Votes: <#C084FC>" + counts.getOrDefault(option.id(), 0) + "</#C084FC></gray>");
            String chosen = session != null ? session.choicesSnapshot().get(viewer().getUniqueId()) : null;
            if (option.id().equals(chosen)) lore.add("<green>Your vote</green>");
            ItemBuilder builder = new ItemBuilder(option.material()).name(option.display()).lore(lore);
            if (option.id().equals(chosen)) builder.glow();
            final String optionId = option.id();
            gui.set(slot, builder.build(), player -> {
                int weight = weightFunction == null ? 1 : Math.max(1, weightFunction.apply(player));
                try {
                    voting.vote(sessionId, player.getUniqueId(), optionId, weight);
                    if (onVoted != null) onVoted.run();
                    reopen();
                } catch (IllegalArgumentException ex) {
                    player.sendMessage(com.coastmc.core.util.ChatUtil.message("<red>" + ex.getMessage() + "</red>"));
                }
            });
        }
        gui.set(26, new ItemBuilder(Material.CLOCK).name("<gray>Voters: " + total + "</gray>").build());
    }
}
