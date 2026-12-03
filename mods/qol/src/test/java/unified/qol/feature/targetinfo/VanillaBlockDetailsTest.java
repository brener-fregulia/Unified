package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static unified.qol.feature.targetinfo.TargetInfoTexts.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** TP3 vanilla block details (target-info-v1.md §21). */
class VanillaBlockDetailsTest {
    private static JsonObject lang(String language) throws Exception {
        try (var stream = VanillaBlockDetailsTest.class.getResourceAsStream(
                "/assets/qol_unified/lang/" + language + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static DetailLine nested(String key, Object... args) {
        return DetailLine.of(key, args);
    }

    // ---- Mob spawner ----

    @Test
    void spawnerShowsAKnownMob() {
        assertEquals(List.of(DetailLine.of(MOB, "Skeleton")), BlockDetails.spawner("Skeleton"));
    }

    @Test
    void spawnerWithoutUsableDataSaysUnknownInsteadOfGuessing() {
        assertEquals(List.of(DetailLine.of(MOB, nested(UNKNOWN))), BlockDetails.spawner(null));
    }

    @Test
    void spawnerNeverShowsADelay() {
        for (DetailLine line : BlockDetails.spawner("Zombie")) {
            assertTrue(line.args().stream().noneMatch(a -> a instanceof Number), "no countdown: " + line);
        }
    }

    // ---- Note block ----

    @Test
    void noteNamesCoverTheWholeRange() {
        assertEquals(NOTE_F_SHARP, BlockDetails.noteName(0), "minimum");
        assertEquals(NOTE_C, BlockDetails.noteName(6));
        assertEquals(NOTE_F, BlockDetails.noteName(11));
        assertEquals(NOTE_F_SHARP, BlockDetails.noteName(12), "one octave up");
        assertEquals(NOTE_F_SHARP, BlockDetails.noteName(24), "maximum");
        assertNull(BlockDetails.noteName(-1));
        assertNull(BlockDetails.noteName(25));
    }

    @Test
    void tunableInstrumentShowsNoteWithNumberThenInstrument() {
        assertEquals(List.of(DetailLine.of(NOTE, nested(NOTE_F_SHARP), 12),
                DetailLine.of(INSTRUMENT, nested(INSTRUMENT_PREFIX + "harp"))),
                BlockDetails.note(12, "harp", true));
        assertEquals(DetailLine.of(NOTE, nested(NOTE_A_SHARP), 4), BlockDetails.note(4, "bell", true).get(0));
    }

    @Test
    void headInstrumentsUseMinecraftsNamesAndHideTheIrrelevantNote() {
        assertEquals(List.of(DetailLine.of(INSTRUMENT, nested("block.minecraft.zombie_head"))),
                BlockDetails.note(7, "zombie", false));
        assertEquals("block.minecraft.player_head", BlockDetails.instrumentKey("custom_head"));
    }

    @Test
    void unknownInstrumentOrNoteAddsNoBrokenRow() {
        assertEquals(List.of(DetailLine.of(NOTE, nested(NOTE_G), 1)), BlockDetails.note(1, "theremin", true));
        assertEquals(List.of(), BlockDetails.note(99, "theremin", true));
        assertEquals(List.of(), BlockDetails.note(3, null, false));
    }

    @Test
    void everyInstrumentAndNoteIsTranslatedInBothLanguages() throws Exception {
        List<String> keys = new ArrayList<>();
        BlockDetails.INSTRUMENTS.forEach(i -> keys.add(INSTRUMENT_PREFIX + i));
        for (int note = 0; note < 12; note++) {
            keys.add(BlockDetails.noteName(note));
        }
        assertEquals(12, new HashSet<>(keys.subList(keys.size() - 12, keys.size())).size(), "12 distinct names");
        for (String language : List.of("en_us", "pt_br")) {
            JsonObject json = lang(language);
            for (String key : keys) {
                assertTrue(json.has(key), language + " lacks " + key);
            }
        }
        assertEquals("F♯", lang("en_us").get(NOTE_F_SHARP).getAsString());
        assertEquals("Fá♯", lang("pt_br").get(NOTE_F_SHARP).getAsString());
    }

    // ---- Composter, hopper, cauldrons, TNT ----

    @Test
    void composterShowsLevelThenReady() {
        assertEquals(List.of(DetailLine.of(COMPOST, 0, 7)), BlockDetails.composter(0), "empty");
        assertEquals(List.of(DetailLine.of(COMPOST, 4, 7)), BlockDetails.composter(4));
        assertEquals(List.of(DetailLine.of(COMPOST, 7, 7)), BlockDetails.composter(7), "full, not yet ready");
        assertEquals(List.of(DetailLine.of(COMPOST_READY)), BlockDetails.composter(8), "ready");
    }

    @Test
    void hopperStatesAreNotCalledLocked() {
        assertEquals(List.of(DetailLine.of(HOPPER_ENABLED)), BlockDetails.hopper(true));
        assertEquals(List.of(DetailLine.of(HOPPER_DISABLED)), BlockDetails.hopper(false));
        assertFalse(BlockDetails.hopper(false).toString().contains(LOCKED), "never the repeater's Locked");
    }

    @Test
    void cauldronsShowEmptyLevelsAndFull() {
        assertEquals(List.of(DetailLine.of(EMPTY)), BlockDetails.cauldronEmpty());
        assertEquals(List.of(DetailLine.of(LEVEL, 1, 3)), BlockDetails.cauldronLevel(1, 3), "partial");
        assertEquals(List.of(DetailLine.of(LEVEL, 3, 3)), BlockDetails.cauldronLevel(3, 3), "full water or snow");
        assertEquals(List.of(DetailLine.of(FULL)), BlockDetails.cauldronFull(), "lava");
    }

    @Test
    void tntShowsOnlyTheUnstableFlagAndNoFuse() {
        assertEquals(List.of(), BlockDetails.tnt(false), "stable: no row");
        assertEquals(List.of(DetailLine.of(TNT_UNSTABLE)), BlockDetails.tnt(true));
        assertTrue(BlockDetails.tnt(true).get(0).args().isEmpty(), "no number");
    }

    @Test
    void englishWordingIsPreciseAndNoTextHasABrokenPlaceholder() throws Exception {
        JsonObject en = lang("en_us");
        assertEquals("Disabled by redstone", en.get(HOPPER_DISABLED).getAsString());
        assertEquals("Unstable: ignites when broken", en.get(TNT_UNSTABLE).getAsString());
        assertEquals("Note: %s (%s)", en.get(NOTE).getAsString());
        assertEquals("Desativado por redstone", lang("pt_br").get(HOPPER_DISABLED).getAsString());
    }
}
