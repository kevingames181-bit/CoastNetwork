package com.coastmc.proxy.util;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.LinkedHashMap;
import java.util.Map;

/** Small YAML file helper for Velocity-side config files living directly in the data folder. */
public final class YamlFiles {
    private static final Yaml YAML = new Yaml();
    private YamlFiles() {}

    @SuppressWarnings("unchecked")
    public static Map<String, Object> read(Path file) {
        if (!Files.exists(file)) return new LinkedHashMap<>();
        try (InputStream in = Files.newInputStream(file)) {
            Object loaded = YAML.load(in);
            return loaded instanceof Map ? new LinkedHashMap<>((Map<String, Object>) loaded) : new LinkedHashMap<>();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + file, e);
        }
    }

    public static void write(Path file, Map<String, Object> data) {
        try {
            Files.createDirectories(file.getParent());
            DumperOptions options = new DumperOptions();
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            String text = new Yaml(options).dump(data);
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            try { Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write " + file, e);
        }
    }

    /** Copies a bundled default resource to disk when the file does not exist yet. */
    public static void ensureDefault(Path file, String resource) throws IOException {
        if (Files.exists(file)) return;
        Files.createDirectories(file.getParent());
        try (InputStream in = YamlFiles.class.getResourceAsStream(resource)) {
            if (in == null) throw new IOException("Missing bundled resource " + resource);
            Files.copy(in, file);
        }
    }
}
