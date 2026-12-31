package com.coastmc.api.permission;

import com.coastmc.api.model.PermissionGroup;

import java.util.*;

/**
 * Pure permission resolution: group inheritance (cycle-safe), default group,
 * temporary group membership, direct permissions and wildcard support
 * ({@code *}, {@code coast.admin.*}), plus negation with a leading {@code -}.
 */
public final class PermissionResolver {
    private PermissionResolver() {}

    public static Set<String> resolve(Collection<PermissionGroup> allGroups,
                                      Collection<String> memberGroups,
                                      Map<String, Long> groupExpiries,
                                      Collection<String> directPermissions,
                                      Map<String, Long> directExpiries,
                                      long nowMillis) {
        Map<String, PermissionGroup> byName = new HashMap<>();
        String defaultGroup = null;
        for (PermissionGroup g : allGroups) {
            byName.put(g.getName().toLowerCase(Locale.ROOT), g);
            if (g.isDefaultGroup()) defaultGroup = g.getName();
        }
        Set<String> granted = new LinkedHashSet<>();
        Set<String> denied = new HashSet<>();

        Deque<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        if (defaultGroup != null) queue.add(defaultGroup);
        if (memberGroups != null) queue.addAll(memberGroups);

        while (!queue.isEmpty()) {
            String name = queue.poll().toLowerCase(Locale.ROOT);
            if (!visited.add(name)) continue;
            PermissionGroup group = byName.get(name);
            if (group == null) continue;
            Long expiry = groupExpiries == null ? null : groupExpiries.get(group.getName());
            if (expiry != null && expiry <= nowMillis) continue; // expired temporary membership
            for (String perm : group.getPermissions()) apply(perm, granted, denied);
            queue.addAll(group.getInherits());
        }
        if (directPermissions != null) {
            for (String perm : directPermissions) {
                String key = stripNegation(perm);
                Long expiry = directExpiries == null ? null : directExpiries.get(key.toLowerCase(Locale.ROOT));
                if (expiry != null && expiry <= nowMillis) continue;
                apply(perm, granted, denied);
            }
        }
        granted.removeAll(denied);
        return granted;
    }

    private static String stripNegation(String perm) { return perm.startsWith("-") ? perm.substring(1) : perm; }

    private static void apply(String raw, Set<String> granted, Set<String> denied) {
        String perm = raw.trim().toLowerCase(Locale.ROOT);
        if (perm.isEmpty()) return;
        if (perm.startsWith("-")) denied.add(perm.substring(1));
        else granted.add(perm);
    }

    public static boolean hasPermission(Set<String> effective, String node) {
        if (effective == null || node == null) return false;
        String wanted = node.toLowerCase(Locale.ROOT);
        if (effective.contains(wanted) || effective.contains("*")) return true;
        for (String granted : effective) {
            if (granted.endsWith(".*")) {
                String prefix = granted.substring(0, granted.length() - 1); // keeps trailing dot
                if (wanted.startsWith(prefix)) return true;
            }
        }
        return false;
    }

    /** Highest-priority active group name for a member (for prefixes/tab), or the default group. */
    public static String primaryGroup(Collection<PermissionGroup> allGroups, Collection<String> memberGroups,
                                      Map<String, Long> groupExpiries, long nowMillis) {
        Map<String, PermissionGroup> byName = new HashMap<>();
        PermissionGroup best = null;
        for (PermissionGroup g : allGroups) byName.put(g.getName().toLowerCase(Locale.ROOT), g);
        if (memberGroups != null) {
            for (String name : memberGroups) {
                PermissionGroup g = byName.get(name.toLowerCase(Locale.ROOT));
                if (g == null) continue;
                Long expiry = groupExpiries == null ? null : groupExpiries.get(g.getName());
                if (expiry != null && expiry <= nowMillis) continue;
                if (best == null || g.getPriority() > best.getPriority()) best = g;
            }
        }
        if (best != null) return best.getName();
        for (PermissionGroup g : allGroups) if (g.isDefaultGroup()) return g.getName();
        return allGroups.isEmpty() ? "" : allGroups.iterator().next().getName();
    }
}
