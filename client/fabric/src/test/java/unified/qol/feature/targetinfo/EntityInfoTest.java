package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static unified.qol.feature.targetinfo.TargetInfoTexts.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.core.era.EraRiding;

/** TP4 entity rows and lectern/jukebox rows (target-info-v1.md §24). */
class EntityInfoTest {
    private static JsonObject lang(String language) throws Exception {
        try (var stream = EntityInfoTest.class.getResourceAsStream("/assets/qol_unified/lang/" + language + ".json")) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    // ---- Formulas, checked against values every player knows from the same physics ----

    @Test
    void speedFormulaGivesThePlayersWalkingSpeed() {
        // A player walks with movement speed 0.1 through the same ground and input friction: 4.317 blocks/s.
        assertEquals(4.317, EntityInfo.horseSpeed(0.1, 1.0), 0.001);
        assertEquals(9.71, EntityInfo.horseSpeed(0.225, 1.0), 0.01); // the horse family's base speed
    }

    @Test
    void jumpFormulaGivesThePlayersJumpHeight() {
        // A player's jump (0.42, gravity 0.08) peaks at 1.2522 blocks.
        assertEquals(1.2522, EntityInfo.jumpHeight(0.42, 0.08, 1.0), 0.0001);
        assertEquals(5.92, EntityInfo.jumpHeight(1.0, 0.08, 1.0), 0.01); // the strongest possible horse
        assertEquals(0.0, EntityInfo.jumpHeight(0.0, 0.08, 1.0));
    }

    @Test
    void horseRowsAreRounded() {
        boolean slower = EraRiding.KEPT < 1.0; // until 1.21.4
        assertEquals(List.of(DetailLine.of(SPEED, slower ? "9.5" : "9.7"), DetailLine.of(JUMP, slower ? "2.9" : "3.1")),
                EntityInfo.horse(0.225, 0.7, 0.08)); // base speed and jump: 9.7 blocks/s, 3.1 blocks
    }

    // ---- Rows ----

    @Test
    void villagerWithAJobShowsItsLevel() {
        assertEquals(List.of(DetailLine.of(PROFESSION, "Farmer"), DetailLine.of(VILLAGER_LEVEL, "Apprentice", 2, 5)),
                EntityInfo.villager("Farmer", true, 2, "Apprentice"));
    }

    @Test
    void unemployedOrNitwitShowsNoLevel() {
        assertEquals(List.of(DetailLine.of(PROFESSION, "Nitwit")), EntityInfo.villager("Nitwit", false, 1, "Novice"));
        assertEquals(List.of(DetailLine.of(PROFESSION, "Farmer")), EntityInfo.villager("Farmer", true, 0, "?"));
    }

    @Test
    void llamaStrengthNeedsASyncedValue() {
        assertEquals(List.of(DetailLine.of(STRENGTH, 3, 5)), EntityInfo.llama(3));
        assertEquals(List.of(), EntityInfo.llama(0));
    }

    @Test
    void armorRowsOnlyAboveZero() {
        assertEquals(List.of(), EntityInfo.armor(0, "Armor", 0, "Armor Toughness"));
        assertEquals(List.of(DetailLine.of(ATTRIBUTE, "Armor", "2")), EntityInfo.armor(2, "Armor", 0, "T"));
        assertEquals(List.of(DetailLine.of(ATTRIBUTE, "Armor", "20"), DetailLine.of(ATTRIBUTE, "T", "12")),
                EntityInfo.armor(20, "Armor", 12, "T"));
    }

    @Test
    void babyAndConvertingOnlyWhenTrue() {
        assertEquals(List.of(DetailLine.of(BABY)), EntityInfo.baby(true));
        assertEquals(List.of(), EntityInfo.baby(false));
        assertEquals(List.of(DetailLine.of(CONVERTING)), EntityInfo.converting(true));
        assertEquals(List.of(), EntityInfo.converting(false));
    }

    @Test
    void lecternAndJukebox() {
        assertEquals(List.of(DetailLine.of(LECTERN_BOOK)), BlockDetails.lectern(true));
        assertEquals(List.of(DetailLine.of(LECTERN_EMPTY)), BlockDetails.lectern(false));
        assertEquals(List.of(DetailLine.of(JUKEBOX_RECORD)), BlockDetails.jukebox(true));
        assertEquals(List.of(DetailLine.of(JUKEBOX_EMPTY)), BlockDetails.jukebox(false));
    }

    @Test
    void everyKeyIsTranslated() throws Exception {
        for (String language : List.of("en_us", "pt_br")) {
            JsonObject json = lang(language);
            for (String key : List.of(PROFESSION, PROFESSION_NONE, VILLAGER_LEVEL, SPEED, JUMP, STRENGTH, ATTRIBUTE, BABY, CONVERTING,
                    LECTERN_BOOK, LECTERN_EMPTY, JUKEBOX_RECORD, JUKEBOX_EMPTY,
                    "qol_unified.feature.target_info.setting.show_entity_details")) {
                assertTrue(json.has(key), language + " lacks " + key);
            }
        }
    }

    /** Against what a ridden horse did in the game on 2026-12-29 (AT2-TARGET), on 1.21.3 and on later releases. */
    @Test
    void ridingAsMeasuredInTheGame() {
        assertEquals(10.7930, EntityInfo.horseSpeed(0.25, 1.0), 0.0001);
        assertEquals(10.5394, EntityInfo.horseSpeed(0.25, 0.98), 0.0001);
        assertEquals(3.9708, EntityInfo.jumpHeight(0.8, 0.08, 1.0), 0.0001);
        assertEquals(3.6339, EntityInfo.jumpHeight(0.8, 0.08, 0.98), 0.0001);
    }
}
