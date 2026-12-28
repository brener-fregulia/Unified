package unified.client.neoforge;

import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** A listener that runs after the language files were read (1.21.3). */
final class EraReload {
    private EraReload() {
    }

    static void onReload(IEventBus modBus, ResourceLocation id, Consumer<ResourceManager> listener) {
        // Vanilla's own listeners, the language files among them, are registered before the mods'.
        modBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((ResourceManagerReloadListener) listener::accept));
    }
}
