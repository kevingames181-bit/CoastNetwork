package com.coastmc.api.bridge;

/**
 * Backend <-> proxy plugin-messaging protocol carried on channel {@code coast:main}.
 * Field order per type is defined by {@link BridgeProtocol}.
 */
public enum BridgeMessageType {
    BROADCAST,          // proxy -> backends: [message]
    ALERT,              // proxy -> backends: [message]
    STAFF_CHAT,         // backends -> proxy -> other backends: [senderName, message]
    TRANSFER_REQUEST,   // backend -> proxy: [playerUuid, playerName, targetServerOrGroup, kind(SERVER|GROUP)]
    QUEUE_JOIN,         // backend -> proxy: [playerUuid, playerName, targetGroup]
    QUEUE_LEAVE,        // backend -> proxy: [playerUuid, targetGroup]
    QUEUE_POSITION,     // proxy -> backend: [playerUuid, targetGroup, position, size]
    STATUS_REQUEST,     // backend -> proxy: [requestingServer]
    STATUS_SNAPSHOT,    // proxy -> backend: [serverGroupPairs...] encoded as name=group:online:max:maintenance,... (see BridgeProtocol)
    HEARTBEAT,          // backend -> proxy: [serverName, onlinePlayers, maxPlayers]
    RELOAD_MODULE,      // proxy -> backends: [moduleName]  ("" = reload core configs)
    KICK_REQUEST,       // backend -> proxy: [playerUuid, reason] (proxy performs the disconnect)
    TELEPORT_REQUEST    // backend -> proxy: [playerUuid, serverName] (move player to server without queue)
}
