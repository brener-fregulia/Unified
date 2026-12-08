package unified.uspike.client;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.uspike.client.mixinplugin.ClientMixinPlugin;
import unified.uspike.shared.MixinCheck;
import unified.uspike.shared.SharedCopy;
import unified.uspike.shared.SpikeReport;

/**
 * Shared client code of the universal spike. A loader adapter calls {@link #init} once from its own entry point and
 * only forwards lifecycle callbacks; everything else is here. With -Dunified_uspike.autoExit=true the client stops
 * itself once no new screen has initialized for 60 ticks (the title screen); it never opens a world.
 */
public final class UniversalClient {
    public static final String MOD_ID = "unified_uspike";
    static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    private static final String SHARED_MIXINS = "unified_uspike.mixins.json";
    private static final int EXIT_AFTER_TICKS = 60;
    private static final boolean AUTO_EXIT = Boolean.getBoolean("unified_uspike.autoExit");

    private static volatile ClientPlatform platform;
    private static SpikeReport report;
    private static int ticks;
    private static int lastScreenTick = -1;
    private static int titleTick = -1;
    private static int screenInits;
    private static final Set<String> SCREENS = new LinkedHashSet<>();
    private static final Set<String> PLATFORM_MIXIN_CALLS = new LinkedHashSet<>();

    private UniversalClient() {
    }

    public static synchronized void init(ClientPlatform loader, Class<?> adapter) {
        if (platform != null) {
            throw new IllegalStateException("universal client initialized twice (" + adapter.getName() + ")");
        }
        long start = System.nanoTime();
        platform = loader;
        report = new SpikeReport(loader.gameDir().resolve(MOD_ID + "-report.txt"));
        report.event("client-init");
        report.put("loader", loader.loaderName());
        report.put("adapter", adapter.getName());
        report.put("java.version", Runtime.version().toString());
        report.put("kotlin.present", String.valueOf(classPresent("kotlin.Unit")));
        report.put("loaded.fabric-api", String.valueOf(loader.isModLoaded("fabric-api")));
        report.put("loaded.neoforge", String.valueOf(loader.isModLoaded("neoforge")));
        report.put("loaded.unified_userver", String.valueOf(loader.isModLoaded("unified_userver")));
        report.describe("common", UniversalClient.class);
        report.describe("shared", SharedCopy.class);
        report.describe("adapter", adapter);
        report.put("config.label", readLabel(loader.configDir()));
        report.put("shared.identity", SharedCopy.identity());
        report.put("shared.users_at_client_init", SharedCopy.register("client", loader.loaderName()));
        loader.onClientTick(UniversalClient::tick);
        loader.onClientStopping(UniversalClient::stopping);
        report.put("client.init_micros", String.valueOf((System.nanoTime() - start) / 1000));
        LOG.info("[{}] universal client initialized on {} by {}", MOD_ID, loader.loaderName(), adapter.getName());
    }

    /** Called by the shared Mixin after TitleScreen#init. */
    public static void onTitleScreen() {
        if (titleTick >= 0 || report == null) {
            return;
        }
        titleTick = ticks;
        report.event("title-screen");
        report.put("timing.jvm_start_to_title_ms", String.valueOf(SpikeReport.millisSinceJvmStart()));
        // Which adapter classes did this JVM initialize? Each adapter's static initializer sets a property.
        report.put("adapters.initialized", String.join(",", System.getProperties().stringPropertyNames().stream()
                .filter(k -> k.startsWith("unified_uspike.adapter.")).sorted()
                .map(k -> k.substring("unified_uspike.adapter.".length())).toList()));
        long verifyStart = System.nanoTime();
        Map<String, String> result = MixinCheck.verify(ClientMixinPlugin.STATE_KEY, UniversalClient.class.getClassLoader(),
                Set.of(SHARED_MIXINS, platform.platformMixinConfig()),
                Set.of(ClientMixinPlugin.FABRIC_PACKAGE, ClientMixinPlugin.NEOFORGE_PACKAGE).stream()
                        .filter(p -> !p.endsWith("." + platform.loaderName() + ".mixin")).collect(java.util.stream.Collectors.toSet()));
        result.forEach((k, v) -> report.put("mixin.verify." + k, v));
        report.put("mixin.verify.micros", String.valueOf((System.nanoTime() - verifyStart) / 1000));
        report.put("mixin.platform_calls", String.join(",", PLATFORM_MIXIN_CALLS));
        // Checks other spike mods registered in the shared library (the universal server's Mixin check).
        SharedCopy.runLateChecks();
        report.put("shared.users_at_title", SharedCopy.users());
        LOG.info("[{}] title screen on {}: Mixin verification {}", MOD_ID, platform.loaderName(), result.get("verdict"));
    }

    /** Called by the shared Mixin on every Screen#init(int, int). */
    public static void onScreen(Screen screen) {
        lastScreenTick = ticks;
        screenInits++;
        if (report != null && SCREENS.add(screen.getClass().getSimpleName())) {
            report.put("client.screens", String.join(",", SCREENS));
        }
    }

    /** Called by the one loader-specific Mixin each loader declares (Fabric's or NeoForge's, never both). */
    public static void onPlatformMixin(String which) {
        PLATFORM_MIXIN_CALLS.add(which);
    }

    private static void tick() {
        ticks++;
        if (AUTO_EXIT && lastScreenTick >= 0 && ticks - lastScreenTick == EXIT_AFTER_TICKS) {
            report.put("client.screen_inits", String.valueOf(screenInits));
            report.put("client.world_loaded", String.valueOf(Minecraft.getInstance().level != null));
            Minecraft.getInstance().stop();
        }
    }

    private static void stopping() {
        report.event("client-stopping");
        report.put("client.ticks", String.valueOf(ticks));
        report.put("shutdown", "clean");
        LOG.info("[{}] client stopping after {} ticks", MOD_ID, ticks);
    }

    private static String readLabel(Path configDir) {
        Path file = configDir.resolve(MOD_ID + ".properties");
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(configDir);
                Files.writeString(file, "label=default\n");
                report.put("config.created", "true");
            }
            return Files.readAllLines(file).stream().filter(l -> l.startsWith("label=")).findFirst()
                    .map(l -> l.substring(6)).orElse("<missing>");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, UniversalClient.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
