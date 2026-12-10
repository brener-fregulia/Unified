package unified.qol.search.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** §4, §4.4: Unified adds only to ordinary text; the host's operators stay the host's (C13, C14). */
class ItemQuerySyntaxTest {
    @Test
    void ordinaryTextIsUnified() {
        assertTrue(ItemQuerySyntax.isPlainText("elytra"));
        assertTrue(ItemQuerySyntax.isPlainText("picareta diamond"));
        assertTrue(ItemQuerySyntax.isPlainText("  balde   de agua "));
        assertTrue(ItemQuerySyntax.isPlainText("élitros"));
        assertTrue(ItemQuerySyntax.isPlainText("a#b"), "# inside the text is not the tag operator");
    }

    @Test
    void hostSyntaxIsLeftToTheHost() {
        assertFalse(ItemQuerySyntax.isPlainText(""), "empty");
        assertFalse(ItemQuerySyntax.isPlainText("   "), "blank");
        assertFalse(ItemQuerySyntax.isPlainText("#minecraft:logs"), "tag (C14)");
        assertFalse(ItemQuerySyntax.isPlainText("#logs"), "tag without namespace");
        assertFalse(ItemQuerySyntax.isPlainText(" #logs"), "tag after a space");
        assertFalse(ItemQuerySyntax.isPlainText("minecraft:elytra"), "identifier (C13)");
        assertFalse(ItemQuerySyntax.isPlainText(":elytra"), "identifier, empty namespace");
        assertFalse(ItemQuerySyntax.isPlainText("minecraft:"), "identifier, empty path");
        assertFalse(ItemQuerySyntax.isPlainText("elytra minecraft:elytra"), "any colon");
    }

    @Test
    void tagAndIdentifierParts() {
        var tag = ItemQuerySyntax.of("  #Minecraft:Logs ");
        assertEquals(ItemQuerySyntax.Kind.TAG, tag.kind());
        assertEquals("minecraft", tag.namespace());
        assertEquals("logs", tag.path());
        assertTrue(tag.matchesId("minecraft", "logs"));
        assertTrue(tag.matchesId("minecraft", "logs_that_burn"), "contains, as vanilla's tag search");
        assertFalse(tag.matchesId("minecraft", "planks"));
        assertFalse(tag.matchesId("c", "logs"), "another namespace");

        var unqualified = ItemQuerySyntax.of("#logs");
        assertEquals(ItemQuerySyntax.Kind.TAG, unqualified.kind());
        assertNull(unqualified.namespace(), "any namespace");
        assertTrue(unqualified.matchesId("c", "logs"));
        assertTrue(unqualified.matchesId("minecraft", "oak_logs"));

        var id = ItemQuerySyntax.of("minecraft:logs");
        assertEquals(ItemQuerySyntax.Kind.IDENTIFIER, id.kind(), "an identifier query, never a tag query");
        assertFalse(id.matchesId("minecraft", "oak_log"), "no item id contains logs");
        var oak = ItemQuerySyntax.of("minecraft:oak_log");
        assertTrue(oak.matchesId("minecraft", "oak_log"));
        assertTrue(oak.matchesId("minecraft", "stripped_oak_log"), "contains, as vanilla's identifier search");
        assertFalse(oak.matchesId("minecraft", "oak_planks"));
        assertTrue(ItemQuerySyntax.of(":oak_log").matchesId("anymod", "oak_log"), "empty namespace: any");
        assertEquals(ItemQuerySyntax.Kind.EMPTY, ItemQuerySyntax.of("  ").kind());
        assertEquals(ItemQuerySyntax.Kind.PLAIN, ItemQuerySyntax.of("isqueiro").kind());
    }
}
