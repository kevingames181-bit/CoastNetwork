package com.coastmc.core.util;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Fluent ItemStack builder honouring CoastMC MiniMessage naming. */
public final class ItemBuilder {
    private final ItemStack item;

    public ItemBuilder(Material material) { this(material, 1); }
    public ItemBuilder(Material material, int amount) { this.item = new ItemStack(material, Math.max(1, amount)); }
    public ItemBuilder(String materialName) { this(parseMaterialName(materialName)); }
    public ItemBuilder(ItemStack item) { this.item = item.clone(); }

    public static Material material(String name, Material fallback) {
        if (name == null) return fallback;
        try { return Material.valueOf(name.trim().toUpperCase()); }
        catch (Exception ex) { return fallback; }
    }
    private static Material parseMaterialName(String name) { return material(name, Material.PAPER); }

    public ItemBuilder name(String miniMessage) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) { meta.displayName(ChatUtil.parse(miniMessage)); item.setItemMeta(meta); }
        return this;
    }
    public ItemBuilder name(String miniMessage, Map<String, String> placeholders) {
        return name(placeholders == null ? miniMessage : replace(miniMessage, placeholders));
    }
    public ItemBuilder lore(List<String> lines) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            for (String line : lines) lore.add(ChatUtil.parse(line));
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return this;
    }
    public ItemBuilder lore(String... lines) { return lore(List.of(lines)); }
    public ItemBuilder glow() {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return this;
    }
    public ItemBuilder amount(int amount) { item.setAmount(Math.max(1, amount)); return this; }
    public ItemStack build() { return item.clone(); }

    private static String replace(String s, Map<String, String> placeholders) {
        String out = s;
        for (Map.Entry<String, String> e : placeholders.entrySet())
            out = out.replace("%" + e.getKey() + "%", e.getValue() == null ? "" : e.getValue());
        return out;
    }
}
