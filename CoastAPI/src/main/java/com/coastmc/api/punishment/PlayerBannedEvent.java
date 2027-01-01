package com.coastmc.api.punishment;

import java.util.UUID;

public record PlayerBannedEvent(UUID uuid, String name) {}
