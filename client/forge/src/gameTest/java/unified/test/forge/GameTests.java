package unified.test.forge;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;
import unified.client.forge.DevelopmentAdditions;
import unified.qol.dev.DevFixtures;
import unified.qol.dev.DevKeyMappings;
import unified.qol.dev.DevSearchItems;
import unified.qol.dev.DevStats;
import unified.qol.preview.PreviewFeatures;
import unified.settings.forgetest.TestMods;

/**
 * The start-up registrations of Fabric's client game tests and of the scenarios, through Forge's events, as
 * {@code tests/neoforge-gametest} does on NeoForge. Development only.
 */
@Mod("unified_forge_gametest")
public final class GameTests {
    private static RegisterKeyMappingsEvent keys;

    public GameTests(FMLJavaModLoadingContext context) {
        if (System.getProperty("qol_unified.dev.scenario") != null) {
            DevelopmentAdditions.add("qol_unified:dev_features", new DevFixtures());
            DevelopmentAdditions.add("qol_unified:preview_features", new PreviewFeatures());
        }
        TestMods.keys().addListener(event -> {
            // A failed test ends the render thread with its exception. Idle pool threads would keep the process alive.
            Thread.currentThread().setUncaughtExceptionHandler((thread, failure) -> {
                failure.printStackTrace();
                Runtime.getRuntime().halt(1);
            });
            GameTestSync.clientStarted();
            if (System.getProperty("qol_unified.dev.scenario") != null) {
                keys = event;
                new DevKeyMappings().onInitializeClient();
                DevFixtures.registerDebugEntry(); // a production client never asks DevFixtures for its features
                keys = null;
            }
        });
        // Forge opens each registry it wraps only while it asks for that registry's entries.
        RegisterEvent.getBus(context.getModBusGroup()).addListener(event -> {
            if (event.getRegistryKey().equals(Registries.STAT_TYPE)) {
                new DevStats().onInitialize(); // its custom statistic goes to a registry Forge leaves open
            } else if (event.getRegistryKey().equals(Registries.ITEM)) {
                new DevSearchItems().onInitialize();
            }
        });
        GameTestSync.register();
        CreativeModeTabEvents.install();
    }

    public static void registerKey(KeyMapping mapping) {
        keys.register(mapping);
    }
}
