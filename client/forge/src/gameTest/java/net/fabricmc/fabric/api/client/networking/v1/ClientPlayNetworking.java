package net.fabricmc.fabric.api.client.networking.v1;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import unified.test.forge.GameTestSync;

/** Facade for the game-test module's synchronization payload. */
public final class ClientPlayNetworking {
    private ClientPlayNetworking() {
    }

    public static void send(CustomPacketPayload payload) {
        GameTestSync.toServer(payload);
    }
}
