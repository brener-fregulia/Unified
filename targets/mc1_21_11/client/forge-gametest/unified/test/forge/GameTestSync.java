package unified.test.forge;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** 1.21.x and 26.1.x: Fabric's client game tests synchronise with Mixins on the connection and send no payload. */
public final class GameTestSync {
    private GameTestSync() {
    }

    static void register() {
    }

    static void clientStarted() {
    }

    public static void toServer(CustomPacketPayload payload) {
        throw new UnsupportedOperationException("no synchronization payload before 26.2");
    }

    public static void toPlayer(ServerPlayer player, CustomPacketPayload payload) {
        throw new UnsupportedOperationException("no synchronization payload before 26.2");
    }
}
