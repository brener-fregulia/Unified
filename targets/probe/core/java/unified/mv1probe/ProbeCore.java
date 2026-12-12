package unified.mv1probe;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.FeatureRegistry;
import unified.qol.core.config.ConfigurationService;
import unified.qol.core.config.FeatureChoice;
import unified.qol.core.config.LoadStatus;
import unified.qol.core.config.SaveResult;
import unified.qol.feature.soundcontrol.SoundControlSettings;
import unified.qol.feature.soundcontrol.SoundRule;
import unified.qol.feature.soundcontrol.SoundRules;

/**
 * The plain part of the MV1 anchor probe: the production configuration service and Sound Control rules from
 * libs/core, run unchanged on every Minecraft target and loader, and the report the driver checks
 * (targets/probe/run.py). No Minecraft class.
 */
public final class ProbeCore {
    /** The rule the driver seeds; the Minecraft-facing check expects this factor on the UI click. */
    public static final String CLICK = "minecraft:ui.button.click";
    /** The rule the probe adds and saves, which the driver finds in the file afterwards. */
    public static final String ADDED = "minecraft:ui.toast.in";

    private static volatile Map<String, Float> table = Map.of();
    private static ProbePlatform platform;
    private static final Map<String, String> REPORT = new LinkedHashMap<>();

    private ProbeCore() {
    }

    /** Called by the loader entry point. */
    public static void bootstrap(ProbePlatform current, String entryPoint) {
        platform = current;
        put("entry", entryPoint);
        put("loader", current.loader() + " " + current.loaderVersion());
        put("minecraft", current.minecraft());
        put("java", Runtime.version().toString());
    }

    public static ProbePlatform platform() {
        return platform;
    }

    public static void put(String key, Object value) {
        synchronized (REPORT) {
            REPORT.put(key, String.valueOf(value));
        }
    }

    /** The Sound Control factor the volume Mixin applies, by sound event id (1 when no rule). */
    public static float factor(String soundId) {
        return SoundRules.factor(table, soundId);
    }

    /** Clears the factor table (the vanilla baseline measurement). */
    public static void clearRules() {
        table = Map.of();
    }

    /**
     * Loads {@code config/qol_unified/config.json} through the production service, publishes the Sound Control rules
     * it holds to the volume Mixin, then saves one added rule. Returns true when load and save behaved as the
     * contract requires.
     */
    public static boolean configurationRoundTrip() {
        Path file = platform.configDir().resolve("qol_unified").resolve("config.json");
        FeatureRegistry registry = FeatureRegistry.builder().register(feature(SoundControlSettings.DESCRIPTOR)).build();
        ConfigurationService service = new ConfigurationService(file, registry);
        LoadStatus status = service.load();
        put("config.load", status);
        FeatureChoice choice = service.choices().get(SoundControlSettings.ID);
        Map<String, SoundRule> rules = SoundRules.read(choice.settings().get(SoundControlSettings.RULES));
        put("config.rules", rules.size());
        table = SoundRules.table(rules, Function.identity());
        Map<String, SoundRule> changed = new TreeMap<>(rules);
        changed.put(ADDED, new SoundRule(70, false));
        SaveResult saved = service.save(Map.of(SoundControlSettings.ID, choice.withSettings(
                choice.settings().with(SoundControlSettings.RULES, SoundRules.write(changed)))));
        put("config.save", saved);
        return status == LoadStatus.LOADED && rules.containsKey(CLICK) && saved == SaveResult.SAVED;
    }

    /** Writes {@code unified_mv1probe-report.txt} in the game directory, one {@code key=value} per line. */
    public static void writeReport(boolean pass) throws IOException {
        put("result", pass ? "PASS" : "FAIL");
        StringBuilder text = new StringBuilder();
        synchronized (REPORT) {
            REPORT.forEach((key, value) -> text.append(key).append('=').append(value).append('\n'));
        }
        Path target = platform.gameDir().resolve("unified_mv1probe-report.txt");
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(temporary, text, StandardCharsets.UTF_8);
        Files.move(temporary, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    private static Feature feature(FeatureDescriptor descriptor) {
        return new Feature() {
            @Override
            public FeatureDescriptor descriptor() {
                return descriptor;
            }

            @Override
            public void enable(FeatureContext context) {
            }

            @Override
            public void disable() {
            }
        };
    }

    static List<String> reportKeys() {
        synchronized (REPORT) {
            return List.copyOf(REPORT.keySet());
        }
    }
}
