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

    /**
     * A failed test ends the render thread with an exception, and any other thread that is no daemon then keeps the
     * process, and its memory, until the time limit. End it once that thread is gone.
     */
    private static void endWithTheGame() {
        Thread watcher = new Thread(() -> {
            try {
                Thread game = null;
                while (game == null) {
                    Thread.sleep(200);
                    game = Thread.getAllStackTraces().keySet().stream()
                            .filter(thread -> thread.getName().equals("Render thread")).findFirst().orElse(null);
                }
                while (game.isAlive()) {
                    Thread.sleep(200);
                    // NeoForge 21.9 to 21.11 show a failed game's error in a window whatever CI says, and wait there for a
                    // click. The failure is already in the log.
                    for (StackTraceElement frame : game.getStackTrace()) {
                        if (frame.getClassName().endsWith(".FatalErrorReporting")) {
                            Runtime.getRuntime().halt(1);
                        }
                    }
                }
                Thread.sleep(15_000); // the evidence is written
                Runtime.getRuntime().halt(1);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }, "unified-test-end");
        watcher.setDaemon(true);
        watcher.start();
    }

    /** Since 26.4 the F3 entries are a client registry, open only during its RegisterEvent. */
    private static boolean debugEntryRegistry() {
        try {
            Class.forName("net.minecraft.client.core.registries.BuiltInClientRegistries", false,
                    GameTests.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException older) {
            return false;
        }
    }

    public GameTests(IEventBus modBus) {
        GameTestSync.register(modBus);
        endWithTheGame();
        if (System.getProperty("qol_unified.dev.scenario") != null) {
            DevelopmentAdditions.add("qol_unified:dev_features", new DevFixtures());
            DevelopmentAdditions.add("qol_unified:preview_features", new PreviewFeatures());
        }
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            if (System.getProperty("qol_unified.dev.scenario") != null) {
                new DevKeyMappings().onInitializeClient();
                if (!debugEntryRegistry()) {
                    DevFixtures.registerDebugEntry(); // a production client never asks DevFixtures for its features
                }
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
            if (event.getRegistryKey().toString().endsWith(":debug_screen_entry]")) {
                DevFixtures.registerDebugEntry();
            }
        });
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.install(modBus);
    }
}
