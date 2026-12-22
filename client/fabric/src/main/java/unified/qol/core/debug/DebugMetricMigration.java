package unified.qol.core.debug;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.core.config.Migration;
import unified.qol.core.config.Migrations;

/**
 * Configuration schema 1 → 2 (enhanced-debug-v1.md §6.6, ED2.1): the Food HUD's F3 line moves from a vanilla debug
 * entry to the Unified debug metric {@code food_hud}, configured with the other metrics.
 *
 * <p>Schema 1 kept the line's visibility in two places: the Food HUD's {@code debug_info} boolean and the status of
 * the vanilla entry {@code qol_unified:food_hud} in Minecraft's debug-profile.json; its color, if the player picked
 * one in F3 + F6, was an Enhanced Debug color override. The step maps them to the metric's mode and color:
 * <ul>
 *   <li>{@code debug_info} false: Off (the line never showed, whatever the profile said);</li>
 *   <li>otherwise the profile's saved status: {@code alwaysOn} Always, {@code inOverlay} Overlay, {@code never} Off;</li>
 *   <li>no saved status (a preset profile, or a custom one that never named the entry): the new default, Overlay;</li>
 *   <li>a color override of {@code qol_unified:food_hud} becomes the metric's color and leaves the overrides.</li>
 * </ul>
 * The entry is stored only when it differs from the default, like every metric. {@code debug_info} is removed.
 * debug-profile.json is only read, never written: its stale status for the unregistered entry is harmless, vanilla
 * keeps and ignores it.
 *
 * <p>The entity-count metric needs no step: schema 1 stored its default (then Off) as no entry, which now reads as
 * the new default, Overlay; an explicit non-default choice is an entry and keeps its mode. Off with the default color
 * was indistinguishable from never touched, so it becomes Overlay (a documented limitation).
 *
 * <p>The identifiers are spelled out here on purpose: a migration describes the schema it upgrades, not the current
 * descriptors.
 */
public final class DebugMetricMigration implements Migration {
    /** Unified Client's configuration schema since ED2.1. */
    public static final int CURRENT_VERSION = 2;
    static final String LEGACY_ENTRY = "qol_unified:food_hud";
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    private static final String FEATURES = "features";
    private static final String SETTINGS = "settings";
    private static final String FOOD_HUD = "food_hud";
    private static final String DEBUG_INFO = "debug_info";
    private static final String ENHANCED_DEBUG = "enhanced_debug";

    private final Optional<String> legacyStatus;

    /** @param legacyStatus the saved debug-profile status of {@code qol_unified:food_hud}, if any */
    public DebugMetricMigration(Optional<String> legacyStatus) {
        this.legacyStatus = legacyStatus;
    }

    /** The production migrations, reading the vanilla debug profile of {@code gameDir} once, only if needed. */
    public static Migrations production(Path gameDir) {
        return new Migrations(CURRENT_VERSION, List.of(new Lazy(gameDir.resolve("debug-profile.json"))));
    }

    @Override
    public int fromVersion() {
        return 1;
    }

    @Override
    public JsonObject migrate(JsonObject root) {
        JsonObject features = object(root, FEATURES);
        if (features == null) {
            return root;
        }
        JsonObject foodSettings = object(object(features, FOOD_HUD), SETTINGS);
        boolean lineOff = false;
        if (foodSettings != null && foodSettings.has(DEBUG_INFO)) {
            JsonElement value = foodSettings.remove(DEBUG_INFO);
            lineOff = value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && !value.getAsBoolean();
        }
        MetricMode mode = lineOff ? MetricMode.OFF : legacyStatus.map(DebugMetricMigration::mode)
                .orElse(MetricMode.OVERLAY);

        JsonObject debug = object(features, ENHANCED_DEBUG);
        JsonObject debugSettings = object(debug, SETTINGS);
        int rgb = DebugMetrics.VANILLA_RGB;
        JsonObject colors = object(debugSettings, DebugMetrics.COLORS);
        if (colors != null && colors.has(LEGACY_ENTRY)) {
            JsonObject color = object(colors, LEGACY_ENTRY);
            colors.remove(LEGACY_ENTRY);
            JsonElement value = color == null ? null : color.get(DebugMetrics.RGB);
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                int chosen = value.getAsInt();
                if (chosen >= 0 && chosen <= 0xFFFFFF) {
                    rgb = chosen;
                }
            }
        }
        if (mode == MetricMode.OVERLAY && rgb == DebugMetrics.VANILLA_RGB) {
            return root;
        }
        if (debug == null) {
            if (features.has(ENHANCED_DEBUG)) {
                return root; // not an object: leave it to the loader's own recovery
            }
            debug = new JsonObject();
            features.add(ENHANCED_DEBUG, debug);
        }
        if (debugSettings == null) {
            if (debug.has(SETTINGS)) {
                return root; // not an object: leave it to the loader's own recovery
            }
            debugSettings = new JsonObject();
            debug.add(SETTINGS, debugSettings);
        }
        JsonObject metrics = object(debugSettings, DebugMetrics.METRICS);
        if (metrics == null) {
            if (debugSettings.has(DebugMetrics.METRICS)) {
                return root;
            }
            metrics = new JsonObject();
            debugSettings.add(DebugMetrics.METRICS, metrics);
        }
        if (!metrics.has(FOOD_HUD)) {
            JsonObject entry = new JsonObject();
            entry.addProperty(DebugMetrics.MODE, mode.id());
            entry.addProperty(DebugMetrics.RGB, rgb);
            metrics.add(FOOD_HUD, entry);
        }
        return root;
    }

    /** Vanilla's serialized status names (DebugScreenEntryStatus). Unknown names keep the default. */
    static MetricMode mode(String status) {
        return switch (status) {
            case "alwaysOn" -> MetricMode.ALWAYS;
            case "never" -> MetricMode.OFF;
            default -> MetricMode.OVERLAY;
        };
    }

    /** The saved status of {@value #LEGACY_ENTRY} in a debug-profile.json document; empty when it names none. */
    static Optional<String> legacyStatus(String debugProfileJson) {
        JsonElement parsed = JsonParser.parseString(debugProfileJson);
        if (!parsed.isJsonObject()) {
            return Optional.empty();
        }
        JsonObject custom = object(parsed.getAsJsonObject(), "custom");
        JsonElement status = custom == null ? null : custom.get(LEGACY_ENTRY);
        return status != null && status.isJsonPrimitive() && status.getAsJsonPrimitive().isString()
                ? Optional.of(status.getAsString()) : Optional.empty();
    }

    private static JsonObject object(JsonObject parent, String key) {
        if (parent == null) {
            return null;
        }
        JsonElement child = parent.get(key);
        return child != null && child.isJsonObject() ? child.getAsJsonObject() : null;
    }

    /** Reads debug-profile.json only when a schema-1 configuration is migrated; any failure means no saved status. */
    private record Lazy(Path debugProfile) implements Migration {
        @Override
        public int fromVersion() {
            return 1;
        }

        @Override
        public JsonObject migrate(JsonObject root) {
            Optional<String> status = Optional.empty();
            try {
                if (Files.isRegularFile(debugProfile)) {
                    status = legacyStatus(Files.readString(debugProfile, StandardCharsets.UTF_8));
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Feature food_hud: could not read the debug profile; the F3 line migrates to its default",
                        e);
            }
            return new DebugMetricMigration(status).migrate(root);
        }
    }
}
