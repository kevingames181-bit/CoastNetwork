package com.coastmc.core.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.ChatColor;

import java.util.Locale;
import java.util.Map;

/**
 * CoastMC text handling: MiniMessage authoring with legacy &-code fallback,
 * brand colours (Royal Purple #A855F7 / Lavender #C084FC / Dark Purple #24143A).
 */
public final class ChatUtil {
    public static final String PURPLE_HEX = "A855F7";
    public static final String LAVENDER_HEX = "C084FC";
    public static final String DARK_PURPLE_HEX = "24143A";
    public static final TextColor PURPLE = TextColor.color(0xA855F7);
    public static final TextColor LAVENDER = TextColor.color(0xC084FC);
    public static final TextColor DARK_PURPLE = TextColor.color(0x24143A);

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private ChatUtil() {}

    public static Component parse(String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        String normalised = convertLegacyAmpersands(text);
        try {
            return MINI.deserialize(normalised);
        } catch (Exception ex) {
            return Component.text(text);
        }
    }

    public static Component parse(String text, Map<String, String> placeholders) {
        String resolved = text == null ? "" : text;
        if (placeholders != null) {
            for (Map.Entry<String, String> e : placeholders.entrySet())
                resolved = resolved.replace("%" + e.getKey() + "%", e.getValue() == null ? "" : e.getValue())
                                   .replace("%" + e.getKey().toUpperCase(Locale.ROOT) + "%", e.getValue() == null ? "" : e.getValue());
        }
        return parse(resolved);
    }

    public static String toLegacy(Component component) {
        return LEGACY.serialize(component);
    }

    public static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    public static String colorizeLegacy(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    public static Component prefix() {
        return Component.text("CoastMC", PURPLE).append(Component.text(" » ", TextColor.color(0x555555)));
    }

    public static Component message(String template) {
        return prefix().append(parse(template == null ? "" : template));
    }

    public static Component message(String template, Map<String, String> placeholders) {
        return prefix().append(parse(template == null ? "" : template, placeholders));
    }

    /**
     * Converts classic &amp; colour/format codes to MiniMessage tags so either style
     * works in YAML. Existing MiniMessage tags are left untouched.
     */
    static String convertLegacyAmpersands(String input) {
        if (input == null || !input.contains("&")) return input == null ? "" : input;
        StringBuilder out = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '&' && i + 1 < input.length()) {
                char code = Character.toLowerCase(input.charAt(i + 1));
                String tag = switch (code) {
                    case '0' -> "<#000000>"; case '1' -> "<#0000AA>"; case '2' -> "<#00AA00>";
                    case '3' -> "<#00AAAA>"; case '4' -> "<#AA0000>"; case '5' -> "<#AA00AA>";
                    case '6' -> "<#FFAA00>"; case '7' -> "<#AAAAAA>"; case '8' -> "<#555555>";
                    case '9' -> "<#5555FF>"; case 'a' -> "<#55FF55>"; case 'b' -> "<#55FFFF>";
                    case 'c' -> "<#FF5555>"; case 'd' -> "<#FF55FF>"; case 'e' -> "<#FFFF55>";
                    case 'f' -> "<#FFFFFF>"; case 'k' -> "<obfuscated>"; case 'l' -> "<bold>";
                    case 'm' -> "<strikethrough>"; case 'n' -> "<underlined>"; case 'o' -> "<italic>";
                    case 'r' -> "<reset>"; default -> null;
                };
                if (tag != null) {
                    out.append(tag);
                    i++;
                    continue;
                }
                if (code == 'x' && i + 13 < input.length() && input.charAt(i + 2) == '&') {
                    String hex = input.substring(i + 3, i + 15).replace("&", "");
                    if (hex.matches("[0-9A-Fa-f]{6}")) {
                        out.append("<#").append(hex).append(">");
                        i += 13;
                        continue;
                    }
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
