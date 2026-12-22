package unified.qol.feature.enhanceddebug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import unified.qol.core.SettingDescriptor.MapSetting;
import unified.qol.core.color.Rgb;
import unified.qol.core.debug.DebugMetrics;

class EnhancedDebugUnitTest {
    /** The vanilla text entries of 26.3 and 26.4 (renderer toggles excluded), from the decompiled registries. */
    private static final Set<String> VANILLA_TEXT_ENTRIES = Set.of("game_version", "fps", "tps", "memory",
            "detailed_memory", "system_specs", "looking_at_block_state", "looking_at_block_tags",
            "looking_at_fluid_state", "looking_at_fluid_tags", "looking_at_entity", "looking_at_entity_tags",
            "chunk_render_stats", "chunk_generation_stats", "entity_render_stats", "particle_render_stats",
            "chunk_source_stats", "chunk_section_status", "chunk_load_status", "player_position",
            "player_section_position", "player_speed", "light_levels", "lightmap_texture", "heightmap", "biome",
            "local_difficulty", "day_count", "entity_spawn_counts", "sound_mood", "sound_cache", "post_effects",
            "gpu_utilization", "simple_performance_impactors", "environment_attribute");

    @Test
    void paletteCoversOnlyKnownVanillaTextEntries() {
        for (String id : DebugPalette.DEFAULTS.keySet()) {
            assertTrue(id.startsWith("minecraft:"), id);
            assertTrue(VANILLA_TEXT_ENTRIES.contains(id.substring("minecraft:".length())), id);
            assertTrue(EnhancedDebugSettings.ENTRY_ID.matcher(id).matches(), id);
        }
    }

    @Test
    void paletteFollowsTheCategoriesAndLeavesGeneralAndUnknownEntriesVanilla() {
        assertEquals(DebugPalette.PERFORMANCE, DebugPalette.defaultOf("minecraft:fps"));
        assertEquals(DebugPalette.POSITION, DebugPalette.defaultOf("minecraft:player_position"));
        assertEquals(DebugPalette.RESOURCES, DebugPalette.defaultOf("minecraft:memory"));
        assertEquals(DebugPalette.WORLD, DebugPalette.defaultOf("minecraft:biome"));
        assertEquals(DebugPalette.TIME, DebugPalette.defaultOf("minecraft:day_count"));
        assertEquals(DebugPalette.ENTITIES, DebugPalette.defaultOf("minecraft:looking_at_entity"));
        for (String general : List.of("minecraft:game_version", "minecraft:sound_mood", "minecraft:post_effects",
                "qol_unified:food_hud", "othermod:anything")) {
            assertTrue(DebugPalette.of(general).isEmpty(), general);
            assertEquals(DebugPalette.VANILLA, DebugPalette.defaultOf(general), general);
        }
        // Seven category colors, few enough to read as groups rather than a rainbow.
        assertEquals(6, Set.copyOf(DebugPalette.DEFAULTS.values()).size());
        assertTrue(DebugPalette.DEFAULTS.values().stream().allMatch(Rgb::valid));
    }

    @Test
    void colorsMapAcceptsEntryIdsAndRejectsJunk() {
        MapSetting colors = (MapSetting) EnhancedDebugSettings.DESCRIPTOR.setting(EnhancedDebugSettings.COLORS)
                .orElseThrow();
        assertTrue(colors.accepts(Map.of("minecraft:fps", Map.of("rgb", 0x8CE68C),
                "qol_unified:food_hud", Map.of("rgb", 0), "some_mod:debug/line-1", Map.of("rgb", Rgb.MAX))));
        assertTrue(colors.accepts(Map.of()));
        assertFalse(colors.accepts(Map.of("fps", Map.of("rgb", 1))), "namespace required");
        assertFalse(colors.accepts(Map.of("minecraft:FPS", Map.of("rgb", 1))), "upper case");
        assertFalse(colors.accepts(Map.of("minecraft:fps", Map.of("rgb", Rgb.MAX + 1))), "out of range");
        assertFalse(colors.accepts(Map.of("minecraft:fps", Map.of("rgb", -1))));
        assertFalse(colors.accepts(Map.of("minecraft:fps", Map.of("color", 1))), "unknown field");
        var tooMany = new LinkedHashMap<String, Object>();
        for (int i = 0; i <= EnhancedDebugSettings.MAX_COLORS; i++) {
            tooMany.put("mod:e" + i, Map.of("rgb", 1));
        }
        assertFalse(colors.accepts(tooMany));
    }

    @Test
    void metricsMapStoresModeAndColor() {
        MapSetting metrics = (MapSetting) EnhancedDebugSettings.DESCRIPTOR.setting(EnhancedDebugSettings.METRICS)
                .orElseThrow();
        assertTrue(metrics.accepts(Map.of("entity_count", Map.of("mode", "always", "rgb", 0xC9A0FF))));
        assertTrue(metrics.accepts(Map.of("entity_count", Map.of("mode", "overlay", "rgb", 0))));
        assertFalse(metrics.accepts(Map.of("entity_count", Map.of("mode", "sometimes", "rgb", 0))));
        assertFalse(metrics.accepts(Map.of("entity_count", Map.of("mode", "off"))), "both fields required");
        assertFalse(metrics.accepts(Map.of("Entity Count", Map.of("mode", "off", "rgb", 0))));
    }

    @Test
    void descriptorIsOwnedSharedAndOnByDefault() {
        assertEquals(DebugMetrics.OWNER, EnhancedDebugSettings.ID);
        assertTrue(EnhancedDebugSettings.DESCRIPTOR.defaultEnabled());
        assertEquals(Map.of(), EnhancedDebugSettings.DESCRIPTOR.setting(EnhancedDebugSettings.COLORS).orElseThrow()
                .defaultValue());
    }

    @Test
    void entityCountMetricIsOverlayByDefaultInTheEntityColor() {
        assertEquals("entity_count", EntityCountMetric.INSTANCE.id());
        assertEquals(DebugPalette.ENTITIES, EntityCountMetric.INSTANCE.defaultRgb());
        // ED2.1 [Approved 2026-12-22]: Overlay, formerly Off.
        assertEquals(unified.qol.core.debug.MetricMode.OVERLAY, EntityCountMetric.INSTANCE.defaultMode());
        assertEquals(EnhancedDebugSettings.ID, EntityCountMetric.INSTANCE.featureId());
        assertFalse(EntityCountMetric.INSTANCE.allowedWithReducedDebugInfo());
    }

    @Test
    void groupsAreOrderedByCountThenNameThenKey() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("minecraft:zombified_piglin", 4);
        counts.put("minecraft:piglin", 20);
        counts.put("minecraft:pig", 4);
        var groups = MobCounts.order(counts, k -> switch (k) {
            case "minecraft:piglin" -> "Piglin";
            case "minecraft:pig" -> "Pig";
            default -> "Zombified Piglin";
        }, k -> k);
        assertEquals(List.of("minecraft:piglin", "minecraft:pig", "minecraft:zombified_piglin"),
                groups.stream().map(MobCounts.Group::key).toList());
        assertEquals(28, MobCounts.total(groups));
        assertEquals(20, MobCounts.countOf(groups, "minecraft:piglin"));
        assertEquals(0, MobCounts.countOf(groups, "minecraft:cow"));
    }

    @Test
    void equalNamesFallBackToTheKeySoOrderIsDeterministic() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("b:mob", 2);
        counts.put("a:mob", 2);
        var groups = MobCounts.order(counts, k -> "Mob", k -> k);
        assertEquals(List.of("a:mob", "b:mob"), groups.stream().map(MobCounts.Group::key).toList());
    }

    @Test
    void largeCountsAreNotCapped() {
        var groups = MobCounts.order(Map.of("minecraft:piglin", 37), k -> "Piglin", k -> k);
        assertEquals(37, MobCounts.total(groups)); // no entity-cramming limit is assumed
    }
}
