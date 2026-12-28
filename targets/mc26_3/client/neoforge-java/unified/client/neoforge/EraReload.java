package unified.client.neoforge;

import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;

/** A listener that runs after the language files were read (version adapter). */
final class EraReload {
    private EraReload() {
    }

    static void onReload(IEventBus modBus, Identifier id, Consumer<ResourceManager> listener) {
        modBus.addListener((AddClientReloadListenersEvent event) -> {
            event.addListener(id, (ResourceManagerReloadListener) listener::accept);
            event.addDependency(VanillaClientListeners.LANGUAGE, id);
        });
    }
}
