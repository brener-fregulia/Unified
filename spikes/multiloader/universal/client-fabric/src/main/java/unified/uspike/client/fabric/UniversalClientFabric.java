package unified.uspike.client.fabric;

import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import unified.uspike.client.ClientPlatform;
import unified.uspike.client.UniversalClient;

/** Fabric's only entry into the universal client: a "client" entrypoint named in fabric.mod.json. */
public final class UniversalClientFabric implements ClientModInitializer, ClientPlatform {
    static {
        System.setProperty("unified_uspike.adapter.fabric", "initialized");
    }

    @Override
    public void onInitializeClient() {
        UniversalClient.init(this, UniversalClientFabric.class);
    }

    @Override public String loaderName() { return "fabric"; }
    @Override public Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
    @Override public Path gameDir() { return FabricLoader.getInstance().getGameDir(); }
    @Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }
    @Override public String platformMixinConfig() { return "unified_uspike.fabric.mixins.json"; }

    @Override
    public void onClientTick(Runnable action) {
        ClientTickEvents.END_CLIENT_TICK.register(client -> action.run());
    }

    @Override
    public void onClientStopping(Runnable action) {
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> action.run());
    }
}
