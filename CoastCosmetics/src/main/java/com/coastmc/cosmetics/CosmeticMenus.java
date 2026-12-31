package com.coastmc.cosmetics;

import com.coastmc.api.cosmetics.CosmeticCategory;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.gui.GuiContainer;
import com.coastmc.core.gui.Menu;
import com.coastmc.core.gui.PaginatedMenu;
import com.coastmc.core.util.ChatUtil;
import com.coastmc.core.util.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Category picker -> paginated cosmetic catalogue with permission-gated selection. */
public final class CosmeticMenus {
    private final CosmeticsPlugin plugin;
    private final CoastCorePlugin core;

    public CosmeticMenus(CosmeticsPlugin plugin, CoastCorePlugin core) { this.plugin = plugin; this.core = core; }

    public void openCategories(Player player) {
        Menu menu = new Menu() {
            @Override public String title() { return "Cosmetics"; }
            @Override public int size() { return 27; }
            @Override protected void build(GuiContainer gui) {
                gui.border(new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE).name(" ").build());
                int slot = 10;
                for (CosmeticCategory category : CosmeticCategory.values()) {
                    String selected = plugin.manager().selected(viewer().getUniqueId(), category).orElse("");
                    var builder = new ItemBuilder(materialFor(category))
                            .name("<white>" + category.displayName() + "</white>")
                            .lore(List.of("<gray>Selected: <#C084FC>" + (selected.isBlank() ? "None" : selected) + "</#C084FC></gray>", "<gray>Click to browse</gray>"));
                    if (!selected.isBlank()) builder.glow();
                    final CosmeticCategory cat = category;
                    gui.set(slot++, builder.build(), p -> openCatalog(p, cat));
                    if (slot % 9 == 0) slot++;
                }
            }
        };
        menu.open(player);
    }

    private Material materialFor(CosmeticCategory category) {
        return switch (category) {
            case PARTICLE_TRAIL -> Material.BLAZE_POWDER;
            case VICTORY -> Material.NETHER_STAR;
            case PROJECTILE -> Material.SNOWBALL;
            case KILL -> Material.RED_DYE;
            case DEATH -> Material.BLACK_DYE;
            case GADGET -> Material.FIREWORK_ROCKET;
        };
    }

    public void openCatalog(Player player, CosmeticCategory category) {
        var cosmetics = plugin.manager().registry().byCategory(category);
        PaginatedMenu menu = new PaginatedMenu() {
            @Override public String title() { return category.displayName(); }
            @Override protected List<ItemStack> items(Player viewer) {
                List<ItemStack> out = new ArrayList<>();
                String selected = plugin.manager().selected(viewer.getUniqueId(), category).orElse("");
                for (var cosmetic : cosmetics) {
                    boolean owned = plugin.manager().canUse(viewer, cosmetic);
                    var builder = new ItemBuilder(ItemBuilder.material(cosmetic.material(), Material.PAPER))
                            .name("<white>" + cosmetic.displayName() + "</white>")
                            .lore(List.of(owned ? "<green>Click to select</green>" : "<red>Locked (permission: " + cosmetic.permission() + ")</red>",
                                    cosmetic.id().equals(selected) ? "<#C084FC>Selected</#C084FC>" : "<gray></gray>"));
                    if (cosmetic.id().equals(selected)) builder.glow();
                    out.add(builder.build());
                }
                return out;
            }
            @Override protected void onItemClick(Player viewer, int index, ItemStack item) {
                var cosmetic = cosmetics.get(index);
                if (!plugin.manager().canUse(viewer, cosmetic)) {
                    viewer.sendMessage(ChatUtil.message("<red>Locked — requires permission " + cosmetic.permission() + ".</red>"));
                    return;
                }
                plugin.manager().select(viewer.getUniqueId(), category, cosmetic.id());
                viewer.sendMessage(ChatUtil.message("<green>Selected <#C084FC>" + cosmetic.displayName() + "</#C084FC>.</green>"));
                plugin.manager().spawnEffect(viewer.getLocation().add(0, 1.2, 0), cosmetic.effect(), 30, 0.6);
                viewer.closeInventory();
            }
        };
        menu.open(player);
    }
}
