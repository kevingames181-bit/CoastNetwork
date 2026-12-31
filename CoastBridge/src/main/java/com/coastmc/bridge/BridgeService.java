package com.coastmc.bridge;

import com.coastmc.core.bridge.BridgeClient;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;

/** Facade other backend modules can use instead of depending on core internals directly. */
public interface BridgeService {
    Map<String, BridgeClient.ServerStatus> statusSnapshot();
    long statusAgeMillis();
    boolean connected();
    Optional<BridgeClient.QueueState> queueState(Player player);
    void requestStatus(Player player);
    void transfer(Player player, String target, boolean isGroup);
    void queueJoin(Player player, String group);
    void queueLeave(Player player, String group);
    boolean broadcast(Player player, String message, boolean alert);
}
