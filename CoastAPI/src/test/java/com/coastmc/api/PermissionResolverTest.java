package com.coastmc.api;

import com.coastmc.api.model.PermissionGroup;
import com.coastmc.api.permission.PermissionResolver;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PermissionResolverTest {
    private PermissionGroup group(String name, boolean def, int prio, String... inherits) {
        PermissionGroup g = new PermissionGroup(name);
        g.setDefaultGroup(def); g.setPriority(prio); g.getInherits().addAll(List.of(inherits));
        return g;
    }

    @Test void inheritanceAndWildcards() {
        PermissionGroup def = group("Default", true, 0);
        def.getPermissions().add("coast.chat");
        PermissionGroup mod = group("Moderator", false, 10, "Default");
        mod.getPermissions().add("coast.mod.*");
        PermissionGroup admin = group("Admin", false, 20, "Moderator");
        admin.getPermissions().add("*");
        Set<String> eff = PermissionResolver.resolve(List.of(def, mod, admin), List.of("Admin"),
                Map.of(), List.of(), Map.of(), 1000L);
        assertTrue(PermissionResolver.hasPermission(eff, "coast.chat"));
        assertTrue(PermissionResolver.hasPermission(eff, "anything.at.all"));
    }

    @Test void expiredTemporaryGroupSkipped() {
        PermissionGroup def = group("Default", true, 0);
        PermissionGroup vip = group("VIP", false, 5);
        vip.getPermissions().add("coast.vip.fly");
        Set<String> eff = PermissionResolver.resolve(List.of(def, vip), List.of("VIP"),
                Map.of("VIP", 500L), List.of(), Map.of(), 1000L);
        assertFalse(PermissionResolver.hasPermission(eff, "coast.vip.fly"));
        Set<String> eff2 = PermissionResolver.resolve(List.of(def, vip), List.of("VIP"),
                Map.of("VIP", 2000L), List.of(), Map.of(), 1000L);
        assertTrue(PermissionResolver.hasPermission(eff2, "coast.vip.fly"));
    }

    @Test void negationWins() {
        PermissionGroup def = group("Default", true, 0);
        def.getPermissions().add("coast.chat");
        Set<String> eff = PermissionResolver.resolve(List.of(def), List.of(),
                Map.of(), List.of("-coast.chat"), Map.of(), 1000L);
        assertFalse(PermissionResolver.hasPermission(eff, "coast.chat"));
    }

    @Test void cycleSafe() {
        PermissionGroup a = group("Default", true, 0, "B");
        PermissionGroup b = group("B", false, 1, "Default");
        b.getPermissions().add("x.y");
        Set<String> eff = PermissionResolver.resolve(List.of(a, b), List.of("B"), Map.of(), List.of(), Map.of(), 0L);
        assertTrue(PermissionResolver.hasPermission(eff, "x.y"));
    }
}
