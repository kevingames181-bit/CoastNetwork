package com.coastmc.api.model;

import com.coastmc.api.storage.YamlMaps;

import java.util.*;

/** A rank/permission group with inheritance. */
public class PermissionGroup {
    private String name;
    private String displayName;
    private String prefix = "";
    private String suffix = "";
    private int priority = 0;
    private boolean defaultGroup = false;
    private final List<String> inherits = new ArrayList<>();
    private final Set<String> permissions = new LinkedHashSet<>();

    public PermissionGroup(String name) { this.name = name; this.displayName = name; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String v) { this.displayName = v; }
    public String getPrefix() { return prefix; }
    public void setPrefix(String v) { this.prefix = v == null ? "" : v; }
    public String getSuffix() { return suffix; }
    public void setSuffix(String v) { this.suffix = v == null ? "" : v; }
    public int getPriority() { return priority; }
    public void setPriority(int v) { this.priority = v; }
    public boolean isDefaultGroup() { return defaultGroup; }
    public void setDefaultGroup(boolean v) { this.defaultGroup = v; }
    public List<String> getInherits() { return inherits; }
    public Set<String> getPermissions() { return permissions; }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("display-name", displayName);
        m.put("prefix", prefix);
        m.put("suffix", suffix);
        m.put("priority", priority);
        m.put("default", defaultGroup);
        m.put("inherits", new ArrayList<>(inherits));
        m.put("permissions", new ArrayList<>(permissions));
        return m;
    }

    public static PermissionGroup fromMap(String name, Map<String, Object> m) {
        PermissionGroup g = new PermissionGroup(name);
        g.displayName = YamlMaps.getString(m, "display-name", name);
        g.prefix = YamlMaps.getString(m, "prefix", "");
        g.suffix = YamlMaps.getString(m, "suffix", "");
        g.priority = YamlMaps.getInt(m, "priority", 0);
        g.defaultGroup = YamlMaps.getBoolean(m, "default", false);
        g.inherits.addAll(YamlMaps.getStringList(m, "inherits"));
        for (String p : YamlMaps.getStringList(m, "permissions")) g.permissions.add(p.toLowerCase(Locale.ROOT));
        return g;
    }
}
