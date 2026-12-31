package com.coastmc.core;

import com.coastmc.api.placeholder.PlaceholderService;

/** Exposes the unified CoastAPI placeholder service through Bukkit's ServicesManager. */
public final class PlaceholderServiceFacade implements PlaceholderService {
    private final CoastCorePlugin plugin;
    public PlaceholderServiceFacade(CoastCorePlugin plugin) { this.plugin = plugin; }
    @Override public void registerProvider(com.coastmc.api.placeholder.PlaceholderProvider provider) {
        com.coastmc.api.CoastAPI.placeholders().registerProvider(provider);
    }
    @Override public String resolve(String template, com.coastmc.api.placeholder.PlaceholderContext context) {
        return com.coastmc.api.CoastAPI.placeholders().resolve(template, context);
    }
}
