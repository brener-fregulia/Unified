package unified.client.fabric;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourceReloadListenerKeys;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

/** What runs when resources are loaded again, after the languages (Fabric API's first resource loader). */
final class FabricReload {
    private FabricReload() {
    }

    static void register(ResourceLocation id, Consumer<ResourceManager> listener) {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return id;
            }

            @Override
            public Collection<ResourceLocation> getFabricDependencies() {
                return List.of(ResourceReloadListenerKeys.LANGUAGES);
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                listener.accept(manager);
            }
        });
    }
}
