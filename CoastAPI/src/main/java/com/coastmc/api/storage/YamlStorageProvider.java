package com.coastmc.api.storage;

import org.yaml.snakeyaml.Yaml;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * YAML-file storage provider.
 * - One file per entity (never one giant file for all players).
 * - Async writes on a small worker pool, per-section locking.
 * - Atomic writes (temp file + ATOMIC_MOVE) with a .bak copy of the previous version.
 * - Corrupt files fall back to the .bak copy once; failures are reported, never silently swallowed.
 */
public final class YamlStorageProvider implements StorageProvider {
    private final Path root;
    private final ExecutorService executor;
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();
    private final Yaml yaml = new Yaml();

    public YamlStorageProvider(Path root) {
        this.root = root.toAbsolutePath().normalize();
        try { Files.createDirectories(this.root); }
        catch (IOException e) { throw new StorageException("Cannot create storage root " + root, e); }
        this.executor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "coast-storage");
            t.setDaemon(true);
            return t;
        });
    }

    @Override public Path root() { return root; }

    private Path pathFor(String section) {
        if (section == null || section.isBlank()) throw new StorageException("Section must not be blank");
        String normalised = section.replace('\\', '/');
        if (normalised.contains("..") || normalised.startsWith("/") || normalised.contains(":"))
            throw new StorageException("Illegal storage section: " + section);
        Path p = root.resolve(normalised + ".yml").normalize();
        if (!p.startsWith(root)) throw new StorageException("Section escapes storage root: " + section);
        return p;
    }

    private Object lockFor(String section) { return locks.computeIfAbsent(section, k -> new Object()); }

    @Override
    public CompletableFuture<Map<String, Object>> load(String section) {
        return CompletableFuture.supplyAsync(() -> loadSync(section), executor);
    }

    @Override
    public Map<String, Object> loadSync(String section) {
        synchronized (lockFor(section)) {
            Path file = pathFor(section);
            if (!Files.exists(file)) return new LinkedHashMap<>();
            try { return readMap(file); }
            catch (Exception primary) {
                Path bak = file.resolveSibling(file.getFileName() + ".bak");
                if (Files.exists(bak)) {
                    try {
                        Map<String, Object> recovered = readMap(bak);
                        System.err.println("[CoastMC] Corrupt storage file " + file + " recovered from backup");
                        return recovered;
                    } catch (Exception ignored) { /* fall through */ }
                }
                throw new StorageException("Failed to read " + file + ": " + primary.getMessage(), primary);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readMap(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            Object loaded = yaml.load(in);
            if (loaded == null) return new LinkedHashMap<>();
            if (loaded instanceof Map) return new LinkedHashMap<>((Map<String, Object>) loaded);
            throw new StorageException("Expected a YAML mapping in " + file);
        }
    }

    @Override
    public CompletableFuture<Void> save(String section, Map<String, Object> data) {
        Map<String, Object> snapshot = new LinkedHashMap<>(data);
        return CompletableFuture.runAsync(() -> saveSync(section, snapshot), executor);
    }

    public void saveSync(String section, Map<String, Object> data) {
        synchronized (lockFor(section)) {
            Path file = pathFor(section);
            try {
                Files.createDirectories(file.getParent());
                Path tmp = file.resolveSibling(file.getFileName() + ".tmp-" + UUID.randomUUID());
                String text;
                synchronized (yaml) { text = yaml.dump(new LinkedHashMap<>(data)); }
                Files.writeString(tmp, text, StandardCharsets.UTF_8);
                if (Files.exists(file)) {
                    Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
                }
                try {
                    Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                throw new StorageException("Failed to save " + file, e);
            }
        }
    }

    @Override
    public CompletableFuture<Void> delete(String section) {
        return CompletableFuture.runAsync(() -> {
            synchronized (lockFor(section)) {
                try { Files.deleteIfExists(pathFor(section)); }
                catch (IOException e) { throw new StorageException("Failed to delete " + section, e); }
            }
        }, executor);
    }

    @Override
    public boolean exists(String section) { return Files.exists(pathFor(section)); }

    @Override
    public List<String> listSections(String directory) {
        Path dir = directory == null || directory.isBlank() ? root : root.resolve(directory.replace('\\', '/')).normalize();
        if (!Files.isDirectory(dir)) return List.of();
        List<String> result = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.yml")) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                result.add(name.substring(0, name.length() - 4));
            }
        } catch (IOException e) { throw new StorageException("Failed to list " + dir, e); }
        Collections.sort(result);
        return result;
    }

    @Override public void shutdown() {
        executor.shutdown();
        try { executor.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
