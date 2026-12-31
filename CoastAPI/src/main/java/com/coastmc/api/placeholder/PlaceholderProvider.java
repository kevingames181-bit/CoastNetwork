package com.coastmc.api.placeholder;

/** A custom placeholder provider registered by any CoastMC module or third-party plugin. */
@FunctionalInterface
public interface PlaceholderProvider {
    /** @return replacement text, or null when this provider cannot resolve the key. */
    String resolve(String key, PlaceholderContext context);
}
