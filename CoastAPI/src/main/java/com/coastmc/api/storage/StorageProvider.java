package com.coastmc.api.storage;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Persistence abstraction. The initial release ships {@link YamlStorageProvider};
 * MySQL/MariaDB/Redis implementations can be dropped in behind this interface
 * without touching service code.
 */
public interface StorageProvider {
    Path root();
    /** Loads a section (path without .yml extension, e.g. "players/&lt;uuid&gt;"). Returns empty map if absent. */
    CompletableFuture<Map<String, Object>> load(String section);
    Map<String, Object> loadSync(String section);
    /** Atomically writes a section (temp file + atomic move, previous file kept as .bak). */
    CompletableFuture<Void> save(String section, Map<String, Object> data);
    /** Blocking save convenience for shutdown paths; default joins the async save. */
    default void saveSync(String section, Map<String, Object> data) { save(section, data).join(); }
    CompletableFuture<Void> delete(String section);
    boolean exists(String section);
    /** Lists section names directly under a directory (without .yml). */
    List<String> listSections(String directory);
    void shutdown();
}
