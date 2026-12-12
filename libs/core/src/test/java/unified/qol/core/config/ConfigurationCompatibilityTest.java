package unified.qol.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.qol.core.ApplyMode;
import unified.qol.core.Feature;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.FeatureRegistry;
import unified.qol.core.SettingDescriptor;
import unified.qol.feature.soundcontrol.SoundControlSettings;
import unified.qol.feature.soundcontrol.SoundRule;
import unified.qol.feature.soundcontrol.SoundRules;

/**
 * MV1 configuration compatibility contract (docs/architecture/unified-config-portability.md §3): one file, written
 * and read by builds for different Minecraft targets, loaders and profiles, each registering only the features it
 * has. Every build runs this same shared service, so these cases stand for each pairing of builds.
 */
class ConfigurationCompatibilityTest {
    @TempDir
    Path dir;

    /** A feature present only in some builds (a 26.x-only feature, or a Development-profile feature). */
    private static final FeatureDescriptor ONLY_SOME = new FeatureDescriptor("modern_only", FeatureCategory.HUD_INFORMATION,
            false, ApplyMode.LIVE, List.of(new SettingDescriptor.IntegerSetting("size", 3, 1, 9, ApplyMode.LIVE)),
            List.of());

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

    private static FeatureRegistry registry(FeatureDescriptor... descriptors) {
        FeatureRegistry.Builder builder = FeatureRegistry.builder();
        for (FeatureDescriptor d : descriptors) {
            builder.register(feature(d));
        }
        return builder.build();
    }

    /** The full build (e.g. 26.4 Fabric, Development profile). */
    private ConfigurationService full(Path file) {
        ConfigurationService service = new ConfigurationService(file, registry(SoundControlSettings.DESCRIPTOR, ONLY_SOME));
        service.load();
        return service;
    }

    /** A narrower build (e.g. the 1.21.11 Legacy reference, or the Production profile) without ONLY_SOME. */
    private ConfigurationService narrow(Path file) {
        ConfigurationService service = new ConfigurationService(file, registry(SoundControlSettings.DESCRIPTOR));
        service.load();
        return service;
    }

    private Path file() {
        return dir.resolve("qol_unified").resolve("config.json");
    }

    private JsonObject json() throws IOException {
        return JsonParser.parseString(Files.readString(file())).getAsJsonObject();
    }

    private static Map<String, FeatureChoice> withRules(ConfigurationService service, Map<String, SoundRule> rules) {
        FeatureChoice choice = service.choices().get(SoundControlSettings.ID);
        return Map.of(SoundControlSettings.ID, choice.withSettings(
                choice.settings().with(SoundControlSettings.RULES, SoundRules.write(rules))));
    }

    @Test
    void aNarrowerBuildKeepsSettingsOfFeaturesItDoesNotHave() throws IOException {
        ConfigurationService full = full(file());
        FeatureChoice modern = full.choices().get("modern_only");
        assertEquals(SaveResult.SAVED, full.save(Map.of("modern_only",
                modern.withEnabled(true).withSettings(modern.settings().with("size", 7)))));

        ConfigurationService narrow = narrow(file());
        assertEquals(LoadStatus.LOADED, narrow.status());
        assertEquals(SaveResult.SAVED, narrow.save(withRules(narrow, Map.of("minecraft:entity.cow.ambient",
                new SoundRule(40, false)))));

        FeatureChoice back = full(file()).choices().get("modern_only");
        assertTrue(back.enabled() && back.explicitEnabled());
        assertEquals(7, back.settings().get("size"));
        assertEquals(40, SoundRules.read(full(file()).choices().get(SoundControlSettings.ID).settings()
                .get(SoundControlSettings.RULES)).get("minecraft:entity.cow.ambient").volume());
    }

    @Test
    void unknownFieldsAndRegistryIdsAbsentFromAReleaseSurvive() throws IOException {
        Files.createDirectories(file().getParent());
        // A rule for a sound event another Minecraft release may not have, an unknown setting, an unknown field of a
        // rule entry and an unknown top-level field from a future build.
        Files.writeString(file(), """
                {"schemaVersion": 1, "futureTopLevel": {"a": 1},
                 "features": {"sound_control": {"settings": {"futureSetting": "x", "event_rules": {
                   "minecraft:block.future_block.hit": {"volume": 10, "muted": false, "futureField": true}}}},
                  "removed_feature": {"enabled": true, "settings": {"k": [1, 2]}}}}
                """);
        ConfigurationService narrow = narrow(file());
        assertEquals(LoadStatus.LOADED, narrow.status());
        Map<String, SoundRule> rules = SoundRules.read(narrow.choices().get(SoundControlSettings.ID).settings()
                .get(SoundControlSettings.RULES));
        Map<String, SoundRule> changed = new java.util.TreeMap<>(rules);
        changed.put("minecraft:entity.cow.ambient", new SoundRule(55, true));
        assertEquals(SaveResult.SAVED, narrow.save(withRules(narrow, changed)));

        JsonObject saved = json();
        assertEquals(1, saved.getAsJsonObject("futureTopLevel").get("a").getAsInt());
        JsonObject sound = saved.getAsJsonObject("features").getAsJsonObject("sound_control").getAsJsonObject("settings");
        assertEquals("x", sound.get("futureSetting").getAsString());
        JsonObject kept = sound.getAsJsonObject("event_rules").getAsJsonObject("minecraft:block.future_block.hit");
        assertTrue(kept.get("futureField").getAsBoolean(), "unknown field of an untouched entry");
        assertEquals(2, saved.getAsJsonObject("features").getAsJsonObject("removed_feature").getAsJsonObject("settings")
                .getAsJsonArray("k").size());
    }

    @Test
    void anOlderBuildNeverWritesANewerSchema() throws IOException {
        Files.createDirectories(file().getParent());
        String newer = "{\"schemaVersion\": 99, \"features\": {\"sound_control\": {\"enabled\": false}}}\n";
        Files.writeString(file(), newer);
        ConfigurationService old = narrow(file());
        assertEquals(LoadStatus.NEWER_VERSION, old.status());
        assertTrue(old.readOnly());
        assertTrue(!old.choices().get(SoundControlSettings.ID).enabled(), "the newer file's choices still apply");
        assertEquals(SaveResult.READ_ONLY, old.save(withRules(old, Map.of())));
        assertEquals(newer, Files.readString(file()));
        try (var files = Files.list(file().getParent())) {
            assertEquals(List.of("config.json"), files.map(p -> p.getFileName().toString()).toList(),
                    "no temporary file, backup or set-aside copy");
        }
    }

    @Test
    void savingWithoutAChangeNeverRewritesTheFile() throws IOException {
        Files.createDirectories(file().getParent());
        String original = "{\"schemaVersion\":1,\"features\":{\"modern_only\":{\"enabled\":true}}}";
        Files.writeString(file(), original);
        ConfigurationService narrow = narrow(file());
        assertEquals(SaveResult.NO_CHANGE, narrow.save(Map.of(SoundControlSettings.ID,
                narrow.choices().get(SoundControlSettings.ID))));
        assertEquals(original, Files.readString(file()), "byte for byte, formatting included");
    }
}
