package unified.client.fabric;

import java.util.function.Consumer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/** What runs when resources are loaded again, after the languages. */
final class FabricReload {
    private FabricReload() {
    }

    static void register(Identifier id, Consumer<ResourceManager> listener) {
        ResourceLoader resources = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        resources.registerReloadListener(id, (ResourceManagerReloadListener) listener::accept);
        resources.addListenerOrdering(ResourceReloaderKeys.Client.LANGUAGES, id);
    }
}
