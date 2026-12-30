package unified.qol.feature.unifiedsearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import unified.qol.core.gui.RecipeViewers.SearchUse;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchGeneration;
import unified.qol.search.match.SearchSnapshot;

/** §17: what Unified adds to one term of a recipe viewer's search, and what the settings say about it. */
class TermNamesTest {
    private static SearchEntry<String> entry(String id, String local, String english, String... aliases) {
        return SearchEntry.of(TermNames.key(local), "minecraft:" + id, List.of(local), english, List.of(aliases));
    }

    private final TermNames names = new TermNames(SearchSnapshot.of(List.of(
            entry("elytra", "Élitros", "Elytra"),
            entry("flint_and_steel", "Pederneira", "Flint and Steel", "Isqueiro"),
            entry("diamond_pickaxe", "Picareta de Diamante", "Diamond Pickaxe")), new SearchGeneration(1, 1)));

    @Test
    void englishAliasesAndFolding() {
        assertEquals(Set.of("élitros"), names.find("elytra", false));
        assertEquals(Set.of("élitros"), names.find("elitro", true));
        assertEquals(Set.of("pederneira"), names.find("isqueiro", false));
        assertEquals(Set.of("picareta de diamante"), names.find("diamond", true));
        assertEquals(Set.of(), names.find("xyzzy", false));
    }

    @Test
    void aTypoIsForgivenOnlyWhenTheViewerFoundNothing() {
        assertEquals(Set.of("élitros"), names.find("elyrta", false));
        assertEquals(Set.of(), names.find("elyrta", true));
    }

    @Test
    void theViewersOwnSyntaxIsLeftAlone() {
        for (String term : List.of("", " ", "#logs", "minecraft:elytra", "flint and", "diamond pickaxe")) {
            assertEquals(Set.of(), names.find(term, false), term);
        }
    }

    @Test
    void namesCompareWhateverLocaleLoweredThem() {
        assertEquals(TermNames.key("İKSİR IŞIK"), TermNames.key("iksir ışık"));
    }

    @Test
    void settingsText() {
        assertEquals(ViewerNotices.USED, ViewerNotices.key(SearchUse.USED, true));
        assertEquals(ViewerNotices.CHOOSE, ViewerNotices.key(SearchUse.PLAYER_CHOICE, false));
        assertEquals(ViewerNotices.UNAVAILABLE, ViewerNotices.key(SearchUse.UNAVAILABLE, true));
        assertEquals(ViewerNotices.FAULT, ViewerNotices.key(SearchUse.VIEWER_FAULT, false));
        assertNull(ViewerNotices.key(SearchUse.NOT_STARTED, false));
        assertNull(ViewerNotices.key(null, false), "JEI's adapter exists only once JEI started");
        assertEquals(ViewerNotices.UNAVAILABLE, ViewerNotices.key(null, true), "EMI, or a viewer without the API");
    }
}
