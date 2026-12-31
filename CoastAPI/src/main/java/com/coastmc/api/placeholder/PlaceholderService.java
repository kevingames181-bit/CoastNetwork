package com.coastmc.api.placeholder;

public interface PlaceholderService {
    void registerProvider(PlaceholderProvider provider);
    String resolve(String template, PlaceholderContext context);
}
