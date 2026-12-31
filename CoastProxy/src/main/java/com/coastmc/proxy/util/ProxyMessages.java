package com.coastmc.proxy.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

public final class ProxyMessages {
    public static final TextColor PURPLE = TextColor.color(0xA855F7);
    public static final TextColor LAVENDER = TextColor.color(0xC084FC);
    private ProxyMessages() {}

    public static Component prefix() {
        return Component.text("CoastMC", PURPLE).append(Component.text(" » ", NamedTextColor.DARK_GRAY));
    }
    public static Component info(String text) { return prefix().append(Component.text(text, NamedTextColor.GRAY)); }
    public static Component success(String text) { return prefix().append(Component.text(text, NamedTextColor.GREEN)); }
    public static Component error(String text) { return prefix().append(Component.text(text, NamedTextColor.RED)); }
    public static Component accent(String text) { return Component.text(text, LAVENDER); }
}
