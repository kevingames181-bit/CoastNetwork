package com.coastmc.api;

import com.coastmc.api.placeholder.SimplePlaceholderService;
import com.coastmc.api.storage.StorageProvider;

/**
 * Central access point for shared CoastMC services.
 * Initialised by CoastProxy (Velocity) and CoastCore (Paper) on startup.
 */
public final class CoastAPI {
    private static volatile StorageProvider storage;
    private static volatile SimplePlaceholderService placeholders;
    private static final EventBus EVENT_BUS = new EventBus();

    private CoastAPI() {}

    public static void initialize(StorageProvider storageProvider) {
        storage = storageProvider;
        placeholders = new SimplePlaceholderService();
    }

    public static StorageProvider storage() {
        StorageProvider s = storage;
        if (s == null) throw new IllegalStateException("CoastAPI has not been initialised");
        return s;
    }

    public static SimplePlaceholderService placeholders() {
        SimplePlaceholderService p = placeholders;
        if (p == null) throw new IllegalStateException("CoastAPI has not been initialised");
        return p;
    }

    public static EventBus events() { return EVENT_BUS; }
}
