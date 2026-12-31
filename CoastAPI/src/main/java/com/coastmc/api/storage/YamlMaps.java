package com.coastmc.api.storage;

import java.util.*;

/** Null-safe typed readers/writers for YAML section maps. */
public final class YamlMaps {
    private YamlMaps() {}

    public static String getString(Map<String, Object> map, String key, String def) {
        Object v = map.get(key);
        return v == null ? def : String.valueOf(v);
    }
    public static long getLong(Map<String, Object> map, String key, long def) {
        Object v = map.get(key);
        if (v instanceof Number n) return n.longValue();
        if (v instanceof String s) { try { return Long.parseLong(s); } catch (NumberFormatException ignored) {} }
        return def;
    }
    public static int getInt(Map<String, Object> map, String key, int def) { return (int) getLong(map, key, def); }
    public static double getDouble(Map<String, Object> map, String key, double def) {
        Object v = map.get(key);
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s) { try { return Double.parseDouble(s); } catch (NumberFormatException ignored) {} }
        return def;
    }
    public static boolean getBoolean(Map<String, Object> map, String key, boolean def) {
        Object v = map.get(key);
        if (v instanceof Boolean b) return b;
        if (v instanceof String s) return Boolean.parseBoolean(s);
        return def;
    }
    @SuppressWarnings("unchecked")
    public static Map<String, Object> getMap(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v instanceof Map) return new LinkedHashMap<>((Map<String, Object>) v);
        return new LinkedHashMap<>();
    }
    public static List<String> getStringList(Map<String, Object> map, String key) {
        Object v = map.get(key);
        List<String> out = new ArrayList<>();
        if (v instanceof Iterable<?> it) for (Object o : it) out.add(String.valueOf(o));
        else if (v instanceof String s && !s.isBlank()) out.add(s);
        return out;
    }
    public static List<Long> getLongList(Map<String, Object> map, String key) {
        List<Long> out = new ArrayList<>();
        for (String s : getStringList(map, key)) { try { out.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {} }
        return out;
    }
}
