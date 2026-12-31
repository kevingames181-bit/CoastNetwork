package com.coastmc.api;

import com.coastmc.api.placeholder.PlaceholderContext;
import com.coastmc.api.placeholder.SimplePlaceholderService;
import com.coastmc.api.storage.YamlStorageProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StorageAndPlaceholderTest {
    @Test void yamlRoundTrip(@TempDir Path dir) {
        YamlStorageProvider storage = new YamlStorageProvider(dir);
        try {
            UUID id = UUID.randomUUID();
            storage.saveSync("players/" + id, Map.of("uuid", id.toString(), "username", "Steve", "playtime-seconds", 3661L));
            Map<String, Object> loaded = storage.loadSync("players/" + id);
            assertEquals("Steve", loaded.get("username"));
            assertEquals(List.of(id.toString()), storage.listSections("players"));
            // overwrite keeps backup
            storage.saveSync("players/" + id, Map.of("uuid", id.toString(), "username", "Alex"));
            assertTrue(java.nio.file.Files.exists(dir.resolve("players/" + id + ".yml.bak")));
            assertEquals("Alex", storage.loadSync("players/" + id).get("username"));
        } finally { storage.shutdown(); }
    }

    @Test void pathTraversalRejected(@TempDir Path dir) {
        YamlStorageProvider storage = new YamlStorageProvider(dir);
        try {
            assertThrows(Exception.class, () -> storage.saveSync("../escape", Map.of("a", 1)));
        } finally { storage.shutdown(); }
    }

    @Test void placeholderResolution() {
        SimplePlaceholderService svc = new SimplePlaceholderService();
        svc.registerProvider((key, ctx) -> key.equals("server_name") ? "Lobby-01" : null);
        PlaceholderContext ctx = new PlaceholderContext(UUID.randomUUID()).put("player_name", "Steve");
        String out = svc.resolve("%player_name% @ %server_name% (%unknown%)", ctx);
        assertEquals("Steve @ Lobby-01 (%unknown%)", out);
    }
}
