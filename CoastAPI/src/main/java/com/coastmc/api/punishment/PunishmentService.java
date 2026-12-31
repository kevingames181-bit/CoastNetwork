package com.coastmc.api.punishment;

import com.coastmc.api.model.Punishment;
import com.coastmc.api.model.PunishmentType;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Moderation service implemented by CoastPunishments. All actions are appended to persistent history. */
public interface PunishmentService {
    CompletableFuture<Punishment> punish(UUID target, String targetName, PunishmentType type, String reason,
                                         String issuerName, UUID issuerUuid, Duration duration, String evidence);
    CompletableFuture<Boolean> revoke(UUID target, PunishmentType type, String revokedBy);
    CompletableFuture<List<Punishment>> history(UUID target);
    CompletableFuture<Optional<Punishment>> activeBan(UUID target);
    CompletableFuture<Optional<Punishment>> activeMute(UUID target);
    CompletableFuture<List<Punishment>> activeBans();
    CompletableFuture<Optional<UUID>> uuidByName(String name);
}
