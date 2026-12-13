package unified.qol.feature.targetinfo;

import static unified.qol.feature.targetinfo.TargetInfoTexts.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lines for client-known block-state values (target-info-v1.md §6). Pure: the Minecraft side reads the synced
 * block-state properties and passes plain values. "Power" is only the block's own state, never a received signal.
 */
public final class BlockDetails {
    private BlockDetails() {
    }

    /** Beehive or bee nest honey level; the bee count is not synced to clients and is never shown. */
    public static List<DetailLine> honey(int level, int max) {
        return List.of(DetailLine.of(HONEY, level, max));
    }

    /** Redstone dust: the wire's own power level, 0–15. */
    public static List<DetailLine> wire(int power) {
        return List.of(DetailLine.of(POWER, power));
    }

    public static List<DetailLine> lever(boolean powered) {
        return List.of(DetailLine.of(LEVER, DetailLine.of(powered ? ON : OFF)));
    }

    public static List<DetailLine> button(boolean powered) {
        return List.of(DetailLine.of(BUTTON, DetailLine.of(powered ? PRESSED : RELEASED)));
    }

    public static List<DetailLine> lamp(boolean lit) {
        return List.of(DetailLine.of(LAMP, DetailLine.of(lit ? ON : OFF)));
    }

    public static List<DetailLine> repeater(int delay, boolean powered, boolean locked) {
        DetailLine state = DetailLine.of(powered ? POWERED : UNPOWERED);
        return locked
                ? List.of(DetailLine.of(DELAY, delay), state, DetailLine.of(LOCKED))
                : List.of(DetailLine.of(DELAY, delay), state);
    }

    /** Comparator mode and powered flag; the output strength is server-side and not shown. */
    public static List<DetailLine> comparator(boolean subtract, boolean powered) {
        return List.of(DetailLine.of(MODE, DetailLine.of(subtract ? MODE_SUBTRACT : MODE_COMPARE)),
                DetailLine.of(powered ? POWERED : UNPOWERED));
    }

    /** Crop growth: a whole percentage while growing, "Mature" at the last age. */
    public static List<DetailLine> growth(int age, int maxAge) {
        if (maxAge <= 0) {
            return List.of();
        }
        if (age >= maxAge) {
            return List.of(DetailLine.of(MATURE));
        }
        return List.of(DetailLine.of(GROWTH, Math.max(0, age) * 100 / maxAge));
    }

    // ---- TP3 (§21) ----

    /** The 25 note-block notes: 0 is F♯, each step a semitone, so the names repeat every 12 notes. */
    public static final int MAX_NOTE = 24;
    private static final String[] NOTE_NAMES = {NOTE_F_SHARP, NOTE_G, NOTE_G_SHARP, NOTE_A, NOTE_A_SHARP, NOTE_B,
        NOTE_C, NOTE_C_SHARP, NOTE_D, NOTE_D_SHARP, NOTE_E, NOTE_F};
    /** Tunable and drum instruments of Minecraft 26.3, translated by Unified (vanilla has no keys for them). */
    static final Set<String> INSTRUMENTS = Set.of("harp", "basedrum", "snare", "hat", "bass", "flute", "bell",
            "guitar", "chime", "xylophone", "iron_xylophone", "cow_bell", "didgeridoo", "bit", "banjo", "pling",
            "trumpet", "trumpet_exposed", "trumpet_oxidized", "trumpet_weathered");
    /** Head instruments use Minecraft's own head names. A future instrument has no key and shows no row. */
    static final Map<String, String> HEAD_INSTRUMENTS = Map.of(
            "zombie", "block.minecraft.zombie_head",
            "skeleton", "block.minecraft.skeleton_skull",
            "creeper", "block.minecraft.creeper_head",
            "dragon", "block.minecraft.dragon_head",
            "wither_skeleton", "block.minecraft.wither_skeleton_skull",
            "piglin", "block.minecraft.piglin_head",
            "custom_head", "block.minecraft.player_head");

    /** The translation key of an instrument, or null for one this version does not know. */
    static String instrumentKey(String instrument) {
        if (INSTRUMENTS.contains(instrument)) {
            return INSTRUMENT_PREFIX + instrument;
        }
        return HEAD_INSTRUMENTS.get(instrument);
    }
    /** Composter levels 0–7 fill it; 8 means compost is ready to collect (ComposterBlock.READY). */
    public static final int COMPOSTER_READY = 8;

    /** The translation key of a note name, or null outside 0–24. */
    static String noteName(int note) {
        return note < 0 || note > MAX_NOTE ? null : NOTE_NAMES[note % 12];
    }

    /**
     * Note block: "Note: F♯ (12)" for tunable instruments (the number tells octaves apart), then the instrument. Mob
     * heads and custom heads play one fixed sound, so their note is not shown.
     */
    public static List<DetailLine> note(int note, String instrument, boolean tunable) {
        String name = noteName(note);
        DetailLine noteLine = tunable && name != null ? DetailLine.of(NOTE, DetailLine.of(name), note) : null;
        String key = instrument == null ? null : instrumentKey(instrument);
        DetailLine instrumentLine = key != null ? DetailLine.of(INSTRUMENT, DetailLine.of(key)) : null;
        if (noteLine != null && instrumentLine != null) {
            return List.of(noteLine, instrumentLine);
        }
        return noteLine != null ? List.of(noteLine) : instrumentLine != null ? List.of(instrumentLine) : List.of();
    }

    /** Composter fill level; never a time. */
    public static List<DetailLine> composter(int level) {
        if (level >= COMPOSTER_READY) {
            return List.of(DetailLine.of(COMPOST_READY));
        }
        return List.of(DetailLine.of(COMPOST, Math.max(0, level), COMPOSTER_READY - 1));
    }

    /** Hopper: whether it moves items. A redstone signal disables it; that is not a container lock. */
    public static List<DetailLine> hopper(boolean enabled) {
        return List.of(DetailLine.of(enabled ? HOPPER_ENABLED : HOPPER_DISABLED));
    }

    /** Water or powder snow cauldron; the block name already says which. */
    public static List<DetailLine> cauldronLevel(int level, int max) {
        return List.of(DetailLine.of(LEVEL, level, max));
    }

    /** Lava cauldron: it only exists full. */
    public static List<DetailLine> cauldronFull() {
        return List.of(DetailLine.of(FULL));
    }

    public static List<DetailLine> cauldronEmpty() {
        return List.of(DetailLine.of(EMPTY));
    }

    /** TNT block: only the unstable flag (it ignites when a player breaks it outside Creative); never a fuse. */
    /** Lectern: whether it holds a book; the page and the text are server-only and never shown. */
    public static List<DetailLine> lectern(boolean hasBook) {
        return List.of(DetailLine.of(hasBook ? LECTERN_BOOK : LECTERN_EMPTY));
    }

    /** Jukebox: whether it holds a disc; which disc is server-only and never shown. */
    public static List<DetailLine> jukebox(boolean hasRecord) {
        return List.of(DetailLine.of(hasRecord ? JUKEBOX_RECORD : JUKEBOX_EMPTY));
    }

    public static List<DetailLine> tnt(boolean unstable) {
        return unstable ? List.of(DetailLine.of(TNT_UNSTABLE)) : List.of();
    }

    /** Regular mob spawner: the synced mob's name, or "unknown" when its block entity holds no usable id. */
    public static List<DetailLine> spawner(Object mob) {
        return List.of(DetailLine.of(MOB, mob != null ? mob : DetailLine.of(UNKNOWN)));
    }
}
