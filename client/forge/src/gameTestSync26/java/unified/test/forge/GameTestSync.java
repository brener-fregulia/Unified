package unified.test.forge;

import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.fabric.impl.client.gametest.util.GameTestSyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;

/** What Fabric's client game tests need at start since Minecraft 26.2: the client and the synchronization payload. */
public final class GameTestSync {
    private static final Channel<CustomPacketPayload> SYNC = ChannelBuilder.named(GameTestSyncPayload.TYPE.id())
            .networkProtocolVersion(1).optional().payloadChannel().play().bidirectional()
            .addMain(GameTestSyncPayload.TYPE, GameTestSyncPayload.CODEC.<RegistryFriendlyByteBuf>cast(),
                    (payload, context) -> ThreadingImpl.networkSyncReceived = true).build();

    private GameTestSync() {
    }

    /** Called while mods are constructed: loading this class creates the channel. */
    static void register() {
    }

    static void clientStarted() {
        ThreadingImpl.unsafeClientInstance = Minecraft.getInstance();
    }

    public static void toServer(CustomPacketPayload payload) {
        SYNC.send(payload, PacketDistributor.SERVER.noArg());
    }

    public static void toPlayer(ServerPlayer player, CustomPacketPayload payload) {
        SYNC.send(payload, PacketDistributor.PLAYER.with(player));
    }
}
