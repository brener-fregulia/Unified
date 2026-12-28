package net.fabricmc.fabric.api.networking.v1;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import unified.test.forge.GameTestSync;

/** Facade for the game-test module's synchronization payload. */
public final class ServerPlayNetworking {
    private ServerPlayNetworking() {
    }

    public static void send(ServerPlayer player, CustomPacketPayload payload) {
        GameTestSync.toPlayer(player, payload);
    }
}
