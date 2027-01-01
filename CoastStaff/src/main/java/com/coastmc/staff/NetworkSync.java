package com.coastmc.staff;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.messaging.CustomMessageReceiveEvent;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.MetaNode;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class NetworkSync {
    private static final String KEY = "coast-frozen";
    private static final String BAN_CHANNEL = "coast:banned";

    private final LuckPerms luckPerms = LuckPermsProvider.get();
    private final Map<UUID, Integer> writing = new ConcurrentHashMap<>();
    private CompletableFuture<?> lastWrite = CompletableFuture.completedFuture(null);

    NetworkSync(StaffPlugin plugin, BiConsumer<UUID, Boolean> onChange, Consumer<UUID> onBan) {
        luckPerms.getEventBus().subscribe(plugin, UserDataRecalculateEvent.class, event -> {
            UUID uuid = event.getUser().getUniqueId();
            if (!writing.containsKey(uuid)) onChange.accept(uuid, frozen(event.getUser()));
        });
        luckPerms.getEventBus().subscribe(plugin, CustomMessageReceiveEvent.class, event -> {
            if (event.getChannelId().equals(BAN_CHANNEL)) onBan.accept(UUID.fromString(event.getPayload()));
        });
    }

    void announceBan(UUID uuid) {
        luckPerms.getMessagingService().ifPresent(messages -> messages.sendCustomMessage(BAN_CHANNEL, uuid.toString()));
    }

    private static boolean frozen(User user) {
        return user.getNodes(NodeType.META).stream().anyMatch(node -> node.getMetaKey().equals(KEY));
    }

    boolean isFrozen(UUID uuid) {
        User user = luckPerms.getUserManager().getUser(uuid);
        return user != null && frozen(user);
    }

    synchronized CompletableFuture<Boolean> set(UUID uuid, boolean on) {
        writing.merge(uuid, 1, Integer::sum);
        CompletableFuture<Boolean> write = lastWrite.handle((ok, error) -> null)
                .thenCompose(ignored -> luckPerms.getUserManager().loadUser(uuid))
                .thenCompose(user -> {
                    if (frozen(user) == on) return CompletableFuture.completedFuture(false);
                    user.data().clear(NodeType.META.predicate(node -> node.getMetaKey().equals(KEY)));
                    if (on) user.data().add(MetaNode.builder(KEY, "true").build());
                    return luckPerms.getUserManager().saveUser(user).thenApply(saved -> {
                        luckPerms.getMessagingService().ifPresent(messages -> messages.pushUserUpdate(user));
                        return true;
                    });
                })
                .whenComplete((changed, error) -> writing.computeIfPresent(uuid, (id, count) -> count == 1 ? null : count - 1));
        lastWrite = write;
        return write;
    }

    CompletableFuture<UUID> uuidOf(String name) { return luckPerms.getUserManager().lookupUniqueId(name); }
}
