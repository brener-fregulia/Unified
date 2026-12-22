package unified.qol.core.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Schema 1 → 2 (enhanced-debug-v1.md §6.6): the Food HUD's F3 line becomes the {@code food_hud} metric. */
class DebugMetricMigrationTest {
    private static JsonObject migrate(String json, String legacyStatus) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        return new DebugMetricMigration(Optional.ofNullable(legacyStatus)).migrate(root);
    }

    private static JsonObject foodEntry(JsonObject root) {
        JsonObject debug = root.getAsJsonObject("features").getAsJsonObject("enhanced_debug");
        if (debug == null || !debug.has("settings")) {
            return null;
        }
        JsonObject metrics = debug.getAsJsonObject("settings").getAsJsonObject("metrics");
        return metrics == null ? null : metrics.getAsJsonObject("food_hud");
    }

    @Test
    void untouchedLineGetsTheNewDefaultAndStoresNothing() {
        JsonObject root = migrate("{\"schemaVersion\":1,\"features\":{\"food_hud\":{\"enabled\":true,"
                + "\"settings\":{\"tooltip\":\"shift\"}}}}", null);
        assertNull(foodEntry(root));
        assertFalse(root.getAsJsonObject("features").has("enhanced_debug"), "nothing created for the default");
        assertEquals("shift", root.getAsJsonObject("features").getAsJsonObject("food_hud")
                .getAsJsonObject("settings").get("tooltip").getAsString(), "other settings kept");
    }

    @Test
    void savedVanillaStatusesBecomeModes() {
        String json = "{\"schemaVersion\":1,\"features\":{}}";
        JsonObject always = foodEntry(migrate(json, "alwaysOn"));
        assertEquals("always", always.get("mode").getAsString());
        assertEquals(DebugMetrics.VANILLA_RGB, always.get("rgb").getAsInt());
        assertEquals("off", foodEntry(migrate(json, "never")).get("mode").getAsString());
        assertNull(foodEntry(migrate(json, "inOverlay")), "Overlay is the default: no entry");
        assertNull(foodEntry(migrate(json, "somethingNew")), "unknown status keeps the default");
    }

    @Test
    void debugInfoOffWinsAndIsRemoved() {
        JsonObject root = migrate("{\"schemaVersion\":1,\"features\":{\"food_hud\":{\"settings\":"
                + "{\"debug_info\":false,\"tooltip\":\"off\"}}}}", "alwaysOn");
        assertEquals("off", foodEntry(root).get("mode").getAsString());
        JsonObject food = root.getAsJsonObject("features").getAsJsonObject("food_hud").getAsJsonObject("settings");
        assertFalse(food.has("debug_info"));
        assertTrue(food.has("tooltip"));
        JsonObject on = migrate("{\"schemaVersion\":1,\"features\":{\"food_hud\":{\"settings\":"
                + "{\"debug_info\":true}}}}", "alwaysOn");
        assertEquals("always", foodEntry(on).get("mode").getAsString(), "true defers to the profile");
        assertFalse(on.getAsJsonObject("features").getAsJsonObject("food_hud").getAsJsonObject("settings")
                .has("debug_info"));
    }

    @Test
    void colorOverrideMovesToTheMetricAndOtherDataStays() {
        JsonObject root = migrate("{\"schemaVersion\":1,\"features\":{\"enhanced_debug\":{\"enabled\":true,"
                + "\"settings\":{\"colors\":{\"qol_unified:food_hud\":{\"rgb\":16711680},"
                + "\"minecraft:fps\":{\"rgb\":255}},\"metrics\":{\"entity_count\":{\"mode\":\"always\","
                + "\"rgb\":65280}}}}}}", "inOverlay");
        JsonObject entry = foodEntry(root);
        assertEquals("overlay", entry.get("mode").getAsString());
        assertEquals(0xFF0000, entry.get("rgb").getAsInt());
        JsonObject settings = root.getAsJsonObject("features").getAsJsonObject("enhanced_debug")
                .getAsJsonObject("settings");
        assertFalse(settings.getAsJsonObject("colors").has("qol_unified:food_hud"));
        assertEquals(255, settings.getAsJsonObject("colors").getAsJsonObject("minecraft:fps").get("rgb").getAsInt());
        assertEquals("always", settings.getAsJsonObject("metrics").getAsJsonObject("entity_count").get("mode")
                .getAsString(), "entity count kept");
        assertTrue(root.getAsJsonObject("features").getAsJsonObject("enhanced_debug").get("enabled").getAsBoolean());
    }

    @Test
    void invalidShapesAreLeftToTheLoader() {
        JsonObject root = migrate("{\"schemaVersion\":1,\"features\":{\"enhanced_debug\":[1]}}", "alwaysOn");
        assertTrue(root.getAsJsonObject("features").get("enhanced_debug").isJsonArray());
        JsonObject noFeatures = migrate("{\"schemaVersion\":1}", "alwaysOn");
        assertFalse(noFeatures.has("features"));
    }

    @Test
    void readsOnlyTheCustomStatusOfTheLegacyEntry() {
        assertEquals(Optional.of("alwaysOn"), DebugMetricMigration.legacyStatus(
                "{\"custom\":{\"minecraft:fps\":\"alwaysOn\",\"qol_unified:food_hud\":\"alwaysOn\"},"
                        + "\"DataVersion\":4649}"));
        assertEquals(Optional.of("never"), DebugMetricMigration.legacyStatus(
                "{\"custom\":{\"qol_unified:food_hud\":\"never\"}}"));
        assertEquals(Optional.empty(), DebugMetricMigration.legacyStatus("{\"profile\":\"default\"}"));
        assertEquals(Optional.empty(), DebugMetricMigration.legacyStatus("{\"custom\":{\"minecraft:fps\":\"never\"}}"));
        assertEquals(Optional.empty(), DebugMetricMigration.legacyStatus("[]"));
    }

    @Test
    void productionMigrationsReachSchemaTwo() {
        assertEquals(2, DebugMetricMigration.production(java.nio.file.Path.of("/nonexistent")).currentVersion());
    }
}
