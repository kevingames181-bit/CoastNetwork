package com.coastmc.api.permission;

import com.coastmc.api.model.PermissionGroup;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Network permission service implemented by CoastPermissions (Paper) / CoastProxy (Velocity). */
public interface PermissionService {
    CompletableFuture<Set<String>> effectivePermissions(UUID player);
    CompletableFuture<Boolean> hasPermission(UUID player, String node);
    CompletableFuture<List<String>> groupsOf(UUID player);
    CompletableFuture<String> primaryGroup(UUID player);
    CompletableFuture<PermissionGroup> group(String name);
    Collection<PermissionGroup> allGroups();
    CompletableFuture<Void> setGroups(UUID player, List<String> groups);
    CompletableFuture<Void> addGroup(UUID player, String group, Long expiresAtMillis);
    CompletableFuture<Void> removeGroup(UUID player, String group);
    CompletableFuture<Void> grant(UUID player, String permission, Long expiresAtMillis);
    CompletableFuture<Void> revoke(UUID player, String permission);
    void reload();
}
