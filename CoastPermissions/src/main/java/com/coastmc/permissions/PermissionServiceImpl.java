package com.coastmc.permissions;

import com.coastmc.api.model.PermissionGroup;
import com.coastmc.api.permission.PermissionService;

import java.util.*;
import java.util.concurrent.CompletableFuture;

public final class PermissionServiceImpl implements PermissionService {
    private final PermissionDataManager data;
    public PermissionServiceImpl(PermissionDataManager data) { this.data = data; }

    @Override public CompletableFuture<Set<String>> effectivePermissions(UUID player) {
        return CompletableFuture.supplyAsync(() -> data.effective(player));
    }
    @Override public CompletableFuture<Boolean> hasPermission(UUID player, String node) {
        return CompletableFuture.supplyAsync(() -> data.has(player, node));
    }
    @Override public CompletableFuture<List<String>> groupsOf(UUID player) {
        return CompletableFuture.supplyAsync(() -> new ArrayList<>(data.loadSync(player).groups));
    }
    @Override public CompletableFuture<String> primaryGroup(UUID player) {
        return CompletableFuture.supplyAsync(() -> data.primaryGroupName(player));
    }
    @Override public CompletableFuture<PermissionGroup> group(String name) {
        return CompletableFuture.completedFuture(data.group(name).orElse(null));
    }
    @Override public Collection<PermissionGroup> allGroups() { return data.groups(); }
    @Override public CompletableFuture<Void> setGroups(UUID player, List<String> groups) {
        return CompletableFuture.runAsync(() -> data.setGroups(player, groups));
    }
    @Override public CompletableFuture<Void> addGroup(UUID player, String group, Long expiresAtMillis) {
        return CompletableFuture.runAsync(() -> data.addGroup(player, group, expiresAtMillis));
    }
    @Override public CompletableFuture<Void> removeGroup(UUID player, String group) {
        return CompletableFuture.runAsync(() -> data.removeGroup(player, group));
    }
    @Override public CompletableFuture<Void> grant(UUID player, String permission, Long expiresAtMillis) {
        return CompletableFuture.runAsync(() -> data.grant(player, permission, expiresAtMillis));
    }
    @Override public CompletableFuture<Void> revoke(UUID player, String permission) {
        return CompletableFuture.runAsync(() -> data.revoke(player, permission));
    }
    @Override public void reload() { data.loadGroups(); data.reapplyAll(); }
}
