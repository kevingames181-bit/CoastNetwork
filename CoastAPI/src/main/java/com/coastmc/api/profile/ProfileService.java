package com.coastmc.api.profile;

import com.coastmc.api.model.PlayerProfile;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Player profile access. Implementations must key everything by UUID, never by username. */
public interface ProfileService {
    CompletableFuture<Optional<PlayerProfile>> get(UUID uuid);
    CompletableFuture<PlayerProfile> getOrCreate(UUID uuid, String username);
    CompletableFuture<Void> save(PlayerProfile profile);
    CompletableFuture<Optional<UUID>> uuidByName(String username);
    CompletableFuture<Optional<PlayerProfile>> byName(String username);
    Optional<PlayerProfile> cached(UUID uuid);
    void invalidate(UUID uuid);
}
