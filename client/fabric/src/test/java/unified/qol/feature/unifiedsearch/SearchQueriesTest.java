package unified.qol.feature.unifiedsearch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** §4, §4.4: Unified adds only to ordinary text; the host's operators stay the host's (C13, C14). */
class SearchQueriesTest {
    @Test
    void ordinaryTextIsUnified() {
        assertTrue(SearchQueries.isPlainText("elytra"));
        assertTrue(SearchQueries.isPlainText("picareta diamond"));
        assertTrue(SearchQueries.isPlainText("  balde   de agua "));
        assertTrue(SearchQueries.isPlainText("élitros"));
        assertTrue(SearchQueries.isPlainText("a#b"), "# inside the text is not the tag operator");
    }

    @Test
    void hostSyntaxIsLeftToTheHost() {
        assertFalse(SearchQueries.isPlainText(""), "empty");
        assertFalse(SearchQueries.isPlainText("   "), "blank");
        assertFalse(SearchQueries.isPlainText("#minecraft:logs"), "tag (C14)");
        assertFalse(SearchQueries.isPlainText("#logs"), "tag without namespace");
        assertFalse(SearchQueries.isPlainText(" #logs"), "tag after a space");
        assertFalse(SearchQueries.isPlainText("minecraft:elytra"), "identifier (C13)");
        assertFalse(SearchQueries.isPlainText(":elytra"), "identifier, empty namespace");
        assertFalse(SearchQueries.isPlainText("minecraft:"), "identifier, empty path");
        assertFalse(SearchQueries.isPlainText("elytra minecraft:elytra"), "any colon");
    }
}
