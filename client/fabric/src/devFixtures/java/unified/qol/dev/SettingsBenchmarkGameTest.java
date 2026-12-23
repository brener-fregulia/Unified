package unified.qol.dev;

import unified.client.era.ClientEra;
import unified.test.era.TestEra;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.settings.config.WorkspacePreferences;
import unified.settings.ui.FeatureSwitch;
import unified.settings.ui.UnifiedSettingsScreen;

/**
 * Focused Settings timings (R2.3, BL-B5 Settings part), scenario {@code settingsbench} in the disposable
 * {@code build/run-gametest-settingsbench} directory. Every operation is the real code path, timed on the client thread
 * after a warm-up; medians of repeated runs are logged for {@code benchmarks/bench.py features}. Only API names that
 * are the same in the Kotlin (before R2.3) and Java implementations are used, so one probe measures both. Absolute
 * values are development-environment latencies (Loom run, 30 FPS cap), not comparable with a production install.
 */
final class SettingsBenchmarkGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final int WARMUP = 10;
    private static final String OPTIMIZATIONS = "unified_optimizations";
    private static final String QOL = "qol_unified";

    private final ClientGameTestContext ctx;

    SettingsBenchmarkGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        // A fresh preferences file, so the workspace opens on Home with the defaults in every run.
        Path settingsDir = FabricLoader.getInstance().getConfigDir().resolve("unified_settings");
        try {
            Files.deleteIfExists(settingsDir.resolve("config.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        WorkspacePreferences.reload();

        double load = median(200, i -> loadPreferences());
        double write = median(50, this::writePreferences);
        double open = ctx.computeOnClient(mc -> median(30, i -> openAndClose(mc)));
        double navigate = ctx.computeOnClient(mc -> withWorkspace(mc, screen -> median(50, i -> {
            long t = System.nanoTime();
            screen.select(QOL, i % 2 == 0 ? "food_hud" : "sound_control");
            return System.nanoTime() - t;
        })));
        String[] queries = {"saturation", "mining", "content icon", "zoom", ""};
        double search = ctx.computeOnClient(mc -> withWorkspace(mc, screen -> median(50, i -> {
            EditBox box = searchBox(screen);
            long t = System.nanoTime();
            box.setValue(queries[i % queries.length]); // the screen's responder filters and rebuilds
            return System.nanoTime() - t;
        })));
        // A feature switch press: Settings reports the change and Optimizations validates, saves and applies it.
        // Pressed twice per iteration, so the stored choice ends where it started.
        double apply = ctx.computeOnClient(mc -> withWorkspace(mc, screen -> {
            screen.select(OPTIMIZATIONS, "fast_ip_ping");
            KeyEvent enter = TestEra.key(InputConstants.KEY_RETURN, 0, 0);
            return median(20, i -> {
                long t = System.nanoTime();
                featureSwitch(mc).onPress(enter);
                featureSwitch(mc).onPress(enter);
                return (System.nanoTime() - t) / 2;
            });
        }));
        LOGGER.info("[settings] performance: preferences load median {} µs; preferences write median {} µs; "
                + "workspace open median {} µs; navigation median {} µs; search median {} µs; apply median {} µs",
                round(load), round(write), round(open), round(navigate), round(search), round(apply));
        ctx.setScreen(TitleScreen::new);
    }

    /** Reads a representative file: non-default choices, a remembered feature and an unknown key. */
    private long loadPreferences() {
        Path file = probeFile();
        long t = System.nanoTime();
        WorkspacePreferences prefs = new WorkspacePreferences(file);
        long elapsed = System.nanoTime() - t;
        if (prefs.openingSelection() == null) {
            throw new AssertionError("probe file not read");
        }
        return elapsed;
    }

    /** Remembers a different feature each time: one atomic write that keeps the unknown key. */
    private long writePreferences(int i) {
        WorkspacePreferences prefs = new WorkspacePreferences(probeFile());
        long t = System.nanoTime();
        try {
            prefs.rememberFeature(QOL, i % 2 == 0 ? "food_hud" : "sound_control");
        } catch (Exception e) { // IOException; the Kotlin implementation (before R2.3) did not declare it
            throw new IllegalStateException(e);
        }
        return System.nanoTime() - t;
    }

    private static Path probeFile() {
        Path file = FabricLoader.getInstance().getGameDir().resolve("settingsbench").resolve("config.json");
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, """
                        {"schemaVersion":1,"opening_behavior":"last_feature","last_module":"qol_unified",
                         "last_feature":"sound_control","experimental_features_enabled":false,
                         "future_key":{"nested":[1,{"keep":true}]}}
                        """);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return file;
    }

    /** Opening: the screen object, the modules' workspaces and features, the navigation and the first layout. */
    private static long openAndClose(Minecraft mc) {
        Screen parent = ClientEra.screen(mc);
        long t = System.nanoTime();
        ClientEra.open(mc, new UnifiedSettingsScreen(parent));
        long elapsed = System.nanoTime() - t;
        ClientEra.screen(mc).onClose();
        return elapsed;
    }

    private static double withWorkspace(Minecraft mc, java.util.function.ToDoubleFunction<UnifiedSettingsScreen> body) {
        Screen parent = ClientEra.screen(mc);
        UnifiedSettingsScreen screen = new UnifiedSettingsScreen(parent);
        ClientEra.open(mc, screen);
        try {
            return body.applyAsDouble(screen);
        } finally {
            screen.onClose();
        }
    }

    private static EditBox searchBox(Screen screen) {
        return (EditBox) screen.children().stream().filter(EditBox.class::isInstance).findFirst().orElseThrow();
    }

    private static FeatureSwitch featureSwitch(Minecraft mc) {
        return (FeatureSwitch) ClientEra.screen(mc).children().stream().filter(FeatureSwitch.class::isInstance)
                .findFirst().orElseThrow();
    }

    /** Median in µs of {@code runs} timed calls, after {@link #WARMUP} untimed ones. */
    private static double median(int runs, java.util.function.IntToLongFunction timed) {
        for (int i = 0; i < WARMUP; i++) {
            timed.applyAsLong(i);
        }
        long[] samples = new long[runs];
        for (int i = 0; i < runs; i++) {
            samples[i] = timed.applyAsLong(i);
        }
        Arrays.sort(samples);
        long middle = runs % 2 == 1 ? samples[runs / 2] : (samples[runs / 2 - 1] + samples[runs / 2]) / 2;
        return middle / 1000.0;
    }

    private static String round(double micros) {
        return String.format(java.util.Locale.ROOT, "%.1f", micros);
    }
}
