package unified.test.neoforge;

import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.fabric.impl.client.gametest.util.GameTestSyncPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What Fabric's client game tests register at start (since Minecraft 26.2): the client and the sync payload. */
final class GameTestSync {
    private GameTestSync() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) ->
                ThreadingImpl.unsafeClientInstance = Minecraft.getInstance());
        modBus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").optional().playBidirectional(
                GameTestSyncPayload.TYPE, GameTestSyncPayload.CODEC,
                (payload, context) -> ThreadingImpl.networkSyncReceived = true,
                (payload, context) -> ThreadingImpl.networkSyncReceived = true));
    }
}
