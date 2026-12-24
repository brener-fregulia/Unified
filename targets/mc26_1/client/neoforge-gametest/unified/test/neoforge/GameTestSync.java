package unified.test.neoforge;

import net.neoforged.bus.api.IEventBus;

/** Minecraft 26.1.x: Fabric's client game tests synchronise with Mixins on the connection and register nothing. */
final class GameTestSync {
    private GameTestSync() {}

    static void register(IEventBus modBus) {}
}
