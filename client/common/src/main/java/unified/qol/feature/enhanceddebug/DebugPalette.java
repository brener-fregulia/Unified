package unified.qol.feature.enhanceddebug;

import java.util.Map;
import java.util.OptionalInt;

/**
 * Enhanced Debug's default palette (enhanced-debug-v1.md §5.4): soft, light tints by information category, for the
 * vanilla text entries of Minecraft 26.3 and 26.4 only. Entries not listed (general information, renderer toggles,
 * other mods' entries) keep vanilla's neutral color until the player picks one.
 */
public final class DebugPalette {
    /** The color vanilla draws debug text with, 0xE0E0E0 (ARGB -2039584). */
    public static final int VANILLA = 0xE0E0E0;
    public static final int PERFORMANCE = 0x8CE68C;
    public static final int POSITION = 0x7FDBEA;
    public static final int RESOURCES = 0xF2C25B;
    public static final int WORLD = 0xB8DC72;
    public static final int TIME = 0xFFAA55;
    public static final int ENTITIES = 0xC9A0FF;

    static final Map<String, Integer> DEFAULTS = Map.ofEntries(
            Map.entry("minecraft:fps", PERFORMANCE),
            Map.entry("minecraft:tps", PERFORMANCE),
            Map.entry("minecraft:gpu_utilization", PERFORMANCE),
            Map.entry("minecraft:simple_performance_impactors", PERFORMANCE),
            Map.entry("minecraft:chunk_render_stats", PERFORMANCE),
            Map.entry("minecraft:entity_render_stats", PERFORMANCE),
            Map.entry("minecraft:particle_render_stats", PERFORMANCE),
            Map.entry("minecraft:player_position", POSITION),
            Map.entry("minecraft:player_section_position", POSITION),
            Map.entry("minecraft:player_speed", POSITION),
            Map.entry("minecraft:memory", RESOURCES),
            Map.entry("minecraft:detailed_memory", RESOURCES),
            Map.entry("minecraft:system_specs", RESOURCES),
            Map.entry("minecraft:chunk_source_stats", RESOURCES),
            Map.entry("minecraft:chunk_section_status", RESOURCES),
            Map.entry("minecraft:chunk_load_status", RESOURCES),
            Map.entry("minecraft:sound_cache", RESOURCES),
            Map.entry("minecraft:biome", WORLD),
            Map.entry("minecraft:light_levels", WORLD),
            Map.entry("minecraft:heightmap", WORLD),
            Map.entry("minecraft:local_difficulty", WORLD),
            Map.entry("minecraft:chunk_generation_stats", WORLD),
            Map.entry("minecraft:environment_attribute", WORLD),
            Map.entry("minecraft:looking_at_block_state", WORLD),
            Map.entry("minecraft:looking_at_block_tags", WORLD),
            Map.entry("minecraft:looking_at_fluid_state", WORLD),
            Map.entry("minecraft:looking_at_fluid_tags", WORLD),
            Map.entry("minecraft:day_count", TIME),
            Map.entry("minecraft:looking_at_entity", ENTITIES),
            Map.entry("minecraft:looking_at_entity_tags", ENTITIES),
            Map.entry("minecraft:entity_spawn_counts", ENTITIES));

    private DebugPalette() {
    }

    /** The palette color of an entry ({@code namespace:path}), if it has one. */
    public static OptionalInt of(String entryId) {
        Integer rgb = DEFAULTS.get(entryId);
        return rgb == null ? OptionalInt.empty() : OptionalInt.of(rgb);
    }

    /** The color an entry has without a custom one: its palette color or vanilla's. */
    public static int defaultOf(String entryId) {
        return DEFAULTS.getOrDefault(entryId, VANILLA);
    }
}
