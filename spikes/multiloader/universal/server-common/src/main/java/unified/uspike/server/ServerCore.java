package unified.uspike.server;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.uspike.shared.MixinCheck;
import unified.uspike.shared.SharedCopy;
import unified.uspike.shared.SpikeReport;

/**
 * Platform-neutral core of the universal server spike. Uses no Minecraft, Fabric, NeoForge or Paper class, so every
 * adapter (including Paper's) calls the same implementation. Read-only: it never loads chunks or touches world or
 * player data; it only describes what the adapter passes in.
 */
public final class ServerCore {
    public static final String MOD_ID = "unified_userver";
    public static final String MIXIN_CONFIG = "unified_userver.mixins.json";
    public static final String MIXIN_STATE_KEY = "unified_userver.mixinState";
    private static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    private static volatile String platform;
    private static SpikeReport report;
    private static int stopServerCalls;

    private ServerCore() {
    }

    /**
     * Called once by the one adapter the running platform selected.
     *
     * @param environment "client" (Fabric/NeoForge client process: integrated server only), "server" (dedicated)
     */
    public static synchronized void start(String platformName, Class<?> adapter, Path dataDir, String minecraftVersion,
            String environment) {
        if (platform != null) {
            throw new IllegalStateException("universal server core started twice (" + adapter.getName() + ")");
        }
        long start = System.nanoTime();
        platform = platformName;
        report = new SpikeReport(dataDir.resolve(MOD_ID + "-report.txt"));
        report.event("core-start");
        report.put("platform", platformName);
        report.put("adapter", adapter.getName());
        report.put("environment", environment);
        report.put("minecraft.version", minecraftVersion);
        report.put("java.version", Runtime.version().toString());
        report.describe("core", ServerCore.class);
        report.describe("shared", SharedCopy.class);
        report.describe("adapter", adapter);
        report.put("shared.identity", SharedCopy.identity());
        report.put("shared.users_at_server_init", SharedCopy.register("server", platformName));
        report.put("describe.startup", describe(platformName, minecraftVersion, -1, -1));
        report.put("core.start_micros", String.valueOf((System.nanoTime() - start) / 1000));
        if (!"paper".equals(platformName)) {
            // Mixins exist only on Fabric and NeoForge. In a client process the universal client runs this check on
            // its title screen (through the shared library); a dedicated server runs it when the server has started.
            SharedCopy.addLateCheck(ServerCore::verifyMixins);
        }
        LOG.info("[{}] universal server core started on {} ({}) by {}", MOD_ID, platformName, environment,
                adapter.getName());
    }

    /** The shared read-only operation every adapter calls: a one-line description of what it was given. */
    public static String describe(String platformName, String minecraftVersion, int levels, int maxPlayers) {
        return "platform=" + platformName + ";minecraft=" + minecraftVersion + ";levels=" + levels
                + ";maxPlayers=" + maxPlayers + ";core=" + ServerCore.class.getName();
    }

    /** Called by the adapter once its server has started (dedicated or integrated). */
    public static void serverStarted(String minecraftVersion, int levels, int maxPlayers) {
        report.event("server-started");
        report.put("describe.server", describe(platform, minecraftVersion, levels, maxPlayers));
        if (!"paper".equals(platform)) {
            verifyMixins();
        } else {
            reportAdapters();
        }
    }

    /** R4-S0: a free-form observation from an adapter (Paper's isolation probes). */
    public static void observe(String key, String value) {
        report.put(key, value);
    }

    public static void serverStopping() {
        report.event("server-stopping");
    }

    /** Called by the shared server Mixin (MinecraftServer#stopServer). */
    public static void onStopServer() {
        stopServerCalls++;
        if (report != null) {
            report.put("mixin.behavior.stop_server_calls", String.valueOf(stopServerCalls));
        }
    }

    public static void shutdown() {
        report.event("core-shutdown");
        report.put("shutdown", "clean");
        LOG.info("[{}] universal server core stopped on {}", MOD_ID, platform);
    }

    private static void verifyMixins() {
        reportAdapters();
        Map<String, String> result = MixinCheck.verify(MIXIN_STATE_KEY, ServerCore.class.getClassLoader(),
                Set.of(MIXIN_CONFIG), Set.of());
        result.forEach((k, v) -> report.put("mixin.verify." + k, v));
    }

    private static void reportAdapters() {
        // Which server adapter classes did this JVM initialize (only the running platform's may be)?
        report.put("adapters.initialized", String.join(",", System.getProperties().stringPropertyNames().stream()
                .filter(k -> k.startsWith("unified_userver.adapter.")).sorted()
                .map(k -> k.substring("unified_userver.adapter.".length())).toList()));
    }
}
