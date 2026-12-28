package unified.qol.feature.enhanceddebug;

import java.util.ArrayList;
import java.util.List;

/**
 * Which entry each line of the F3 overlay before 1.21.9 belongs to, by the ids Minecraft gave the same information
 * later. That overlay builds its text in code: these beginnings are English literals and numbers in every language, so
 * no translated text is read. A line nothing here knows, such as another mod's, has no entry and stays vanilla.
 */
final class DebugLines {
    /** The entries that can be told apart, in the order the overlay shows them. */
    static final List<String> ENTRIES = List.of("game_version", "fps", "tps", "chunk_render_stats",
            "entity_render_stats", "particle_render_stats", "chunk_source_stats", "player_position",
            "player_section_position", "light_levels", "heightmap", "biome", "local_difficulty",
            "chunk_generation_stats", "entity_spawn_counts", "post_effect", "sound_mood", "memory", "system_specs",
            "looking_at_block_state", "looking_at_block_tags", "looking_at_fluid_state", "looking_at_fluid_tags",
            "looking_at_entity");

    private DebugLines() {
    }

    /** The left column: for each line its entry's id, or null. */
    static List<String> game(List<String> lines) {
        var ids = new ArrayList<String>(lines.size());
        for (String line : lines) {
            ids.add(line == null ? null : gameLine(line));
        }
        return ids;
    }

    private static String gameLine(String line) {
        if (line.startsWith("Minecraft ")) return "game_version";
        if (line.matches("\\d+ fps T: .*")) return "fps";
        if (line.startsWith("Integrated server @ ") || line.startsWith("\"") && line.contains("\" server")) return "tps";
        if (line.startsWith("C: ")) return "chunk_render_stats";
        if (line.startsWith("E: ")) return "entity_render_stats";
        if (line.startsWith("P: ")) return "particle_render_stats";
        if (line.startsWith("Chunks[")) return "chunk_source_stats";
        if (line.startsWith("XYZ: ") || line.startsWith("Block: ") || line.startsWith("Chunk: ")
                || line.startsWith("Facing: ") || line.matches("[a-z0-9_.-]+:[a-z0-9_./-]+ FC: \\d+")) {
            return "player_position";
        }
        if (line.startsWith("Chunk-relative: ")) return "player_section_position";
        if (line.startsWith("Client Light: ") || line.startsWith("Server Light: ")) return "light_levels";
        if (line.startsWith("CH ") || line.startsWith("SH ")) return "heightmap";
        if (line.startsWith("Biome: ")) return "biome";
        if (line.startsWith("Local Difficulty: ")) return "local_difficulty";
        if (line.startsWith("NoiseRouter ") || line.startsWith("Biome builder ") || line.startsWith("Blending: ")) {
            return "chunk_generation_stats";
        }
        if (line.startsWith("SC: ")) return "entity_spawn_counts";
        if (line.startsWith("Post: ")) return "post_effect";
        if (line.matches("Sounds: .* \\(Mood -?\\d+%\\)")) return "sound_mood";
        return null;
    }

    /** The right column: for each line its entry's id, or null. Targets are sections that a blank line ends. */
    static List<String> system(List<String> lines) {
        var ids = new ArrayList<String>(lines.size());
        String section = null;
        int display = 0; // the two lines after "Display:" are the renderer and its version
        for (String line : lines) {
            if (line == null || line.isEmpty()) {
                section = null;
                display = 0;
                ids.add(null);
                continue;
            }
            String text = line.startsWith("\u00a7n") ? line.substring(2) : line; // vanilla underlines the titles
            if (text.startsWith("Targeted Block: ")) {
                section = "looking_at_block";
            } else if (text.startsWith("Targeted Fluid: ")) {
                section = "looking_at_fluid";
            } else if (text.equals("Targeted Entity")) {
                section = "looking_at_entity";
            }
            if (section != null) {
                boolean entity = section.equals("looking_at_entity");
                ids.add(entity ? section : section + (line.startsWith("#") ? "_tags" : "_state"));
            } else if (line.startsWith("Mem: ") || line.startsWith("Allocat")) {
                ids.add("memory");
            } else if (line.startsWith("Java: ") || line.startsWith("CPU: ") || line.startsWith("Display: ")) {
                display = line.startsWith("Display: ") ? 2 : 0;
                ids.add("system_specs");
            } else {
                ids.add(display-- > 0 ? "system_specs" : null);
            }
        }
        return ids;
    }
}
