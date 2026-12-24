package unified.test.neoforge;

import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
import unified.client.neoforge.DevelopmentAdditions;
import unified.qol.dev.DevFixtures;
import unified.qol.dev.DevKeyMappings;
import unified.qol.dev.DevSearchItems;
import unified.qol.dev.DevStats;
import unified.qol.preview.PreviewFeatures;

/** The start-up registrations of Fabric's client game tests and of the scenarios, through NeoForge's events. */
@Mod(value = "unified_neoforge_gametest", dist = Dist.CLIENT)
public final class GameTests {
    private boolean registered;

    public GameTests(IEventBus modBus) {
        GameTestSync.register(modBus);
        if (System.getProperty("qol_unified.dev.scenario") != null) {
            DevelopmentAdditions.add("qol_unified:dev_features", new DevFixtures());
            DevelopmentAdditions.add("qol_unified:preview_features", new PreviewFeatures());
        }
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            if (System.getProperty("qol_unified.dev.scenario") != null) {
                new DevKeyMappings().onInitializeClient();
            }
        });
        // Every registry is open while NeoForge asks for the first one, as in a Fabric initializer.
        modBus.addListener((RegisterEvent event) -> {
            if (!registered) {
                registered = true;
                for (ModInitializer initializer : List.of(new DevStats(), new DevSearchItems())) {
                    initializer.onInitialize();
                }
            }
            // Since 26.4 a client registry, which NeoForge opens later and closes again before features load.
            if (event.getRegistryKey().identifier().getPath().equals("debug_screen_entry")) {
                DevFixtures.registerDebugEntry();
            }
        });
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.install(modBus);
    }
}
