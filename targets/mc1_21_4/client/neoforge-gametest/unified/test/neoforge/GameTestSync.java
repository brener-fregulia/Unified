package unified.test.neoforge;

import net.neoforged.bus.api.IEventBus;

/** Up to Minecraft 1.21.4: as in 26.1.x nothing to synchronise, but the defaults of late keys are missing. */
final class GameTestSync {
    private GameTestSync() {}

    static void register(IEventBus modBus) {
        // Up to 1.21.4 NeoForge adds the mods' keys to the options after Fabric's module noted every default, and that
        // module then restores a key it does not know to nothing.
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            try {
                var field = net.fabricmc.fabric.impl.client.gametest.context.ClientGameTestContextImpl.class
                        .getDeclaredField("DEFAULT_GAME_OPTIONS");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                var defaults = (java.util.Map<String, Object>) field.get(null);
                for (var key : net.minecraft.client.Minecraft.getInstance().options.keyMappings) {
                    var modifier = key.getDefaultKeyModifier();
                    defaults.putIfAbsent("key_" + key.getName(), key.getDefaultKey().getName()
                            + (modifier == net.neoforged.neoforge.client.settings.KeyModifier.NONE ? "" : ":" + modifier));
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }));
    }
}
