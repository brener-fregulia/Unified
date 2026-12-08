package unified.uspike.client.neoforge;

import java.nio.file.Path;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import unified.uspike.client.ClientPlatform;
import unified.uspike.client.UniversalClient;

/** NeoForge's only entry into the universal client: the one @Mod class (client dist) in the JAR. */
@Mod(value = UniversalClient.MOD_ID, dist = Dist.CLIENT)
public final class UniversalClientNeoForge implements ClientPlatform {
    static {
        System.setProperty("unified_uspike.adapter.neoforge", "initialized");
    }

    public UniversalClientNeoForge() {
        UniversalClient.init(this, UniversalClientNeoForge.class);
    }

    @Override public String loaderName() { return "neoforge"; }
    @Override public Path configDir() { return FMLPaths.CONFIGDIR.get(); }
    @Override public Path gameDir() { return FMLPaths.GAMEDIR.get(); }
    @Override public boolean isModLoaded(String modId) { return ModList.get().isLoaded(modId); }
    @Override public String platformMixinConfig() { return "unified_uspike.neoforge.mixins.json"; }

    @Override
    public void onClientTick(Runnable action) {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> action.run());
    }

    @Override
    public void onClientStopping(Runnable action) {
        NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> action.run());
    }
}
