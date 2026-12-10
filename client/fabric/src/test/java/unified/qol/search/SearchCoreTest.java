package unified.qol.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchCoreTest {
    @Test
    void foldsCaseAndAccents() {
        assertEquals("musica", SearchText.fold("Música"));
        assertEquals("acao", SearchText.fold("AÇÃO"));
        assertEquals("espada de diamante", SearchText.fold("Espada de Diamante"));
        assertEquals("naive cafe", SearchText.fold("Naïve CAFÉ"));
        assertEquals("", SearchText.fold(null));
        assertEquals("", SearchText.fold(""));
    }

    @Test
    void unicodeForms() {
        String composed = "Poção";
        String decomposed = Normalizer.normalize(composed, Normalizer.Form.NFD);
        assertEquals(SearchText.fold(composed), SearchText.fold(decomposed), "NFC and NFD are the same text");
        assertEquals("istanbul", SearchText.fold("İstanbul"), "dotted capital I loses its dot");
        assertEquals("²", SearchText.fold("²"), "compatibility forms are kept (no NFKD)");
        assertEquals("straße", SearchText.fold("Straße"), "no expansion of ß");
        assertEquals("🎵 note", SearchText.fold("🎵 Note"), "supplementary characters survive");
    }

    @Test
    void foldKeepsMeaningfulMarks() {
        // BL-US2 (US1): only combining diacritics are removed, so Japanese, Hindi and Thai names stay distinct.
        assertFalse(SearchQuery.of("タイヤ").matchesAll(SearchableText.of("ダイヤモンド")), "tyre is not diamond");
        assertTrue(SearchQuery.of("ダイヤ").matchesAll(SearchableText.of("ダイヤモンドの剣")));
        assertFalse(SearchQuery.of("काँच").matchesAll(SearchableText.of("कैंची")), "glass is not shears");
        assertTrue(SearchQuery.of("काँच").matchesAll(SearchableText.of("सफ़ेद रंगीन काँच")));
        assertFalse(SearchQuery.of("ไม้").matchesPhrase(SearchableText.of("ไม")), "Thai tone mark kept");
        assertTrue(SearchQuery.of("다이아모").matchesAll(SearchableText.of("다이아몬드 검")), "partial Korean syllable");
        assertTrue(SearchQuery.of("лед").matchesAll(SearchableText.of("Синий лёд")));
        assertTrue(SearchQuery.of("ελυτρα").matchesAll(SearchableText.of("Έλυτρα")));
        // Q-USR12 (US2): optional Arabic marks fold away again, as they did before US1.
        assertTrue(SearchQuery.of("اخضر").matchesAll(SearchableText.of("صوف أخضر")), "hamza optional");
        assertTrue(SearchQuery.of("مسمد").matchesAll(SearchableText.of("مسمِّد")), "harakat optional");
        assertFalse(SearchQuery.of("تفاحه").matchesAll(SearchableText.of("تفاحة")), "teh marbuta is a letter");
    }

    @Test
    void searchCoreHasNoUnifiedSearchSemantics() {
        // Q-USR7: Search Core consumers (Inventory Search included) gain no fuzzy matching, aliases or English names.
        SearchableText elytra = SearchableText.of("Élitros", "minecraft:elytra");
        assertFalse(SearchQuery.of("elyrta").matchesAll(elytra), "no typo tolerance");
        assertFalse(SearchQuery.of("isqueiro").matchesAll(SearchableText.of("Pederneira", "minecraft:flint_and_steel")));
        assertTrue(SearchQuery.of("elytra").matchesAll(elytra), "the id field matches as before");
    }

    @Test
    void normalizesWhitespace() {
        assertEquals("shift click", SearchText.fold("  Shift \t\n click  "));
        assertEquals("a b", SearchText.fold("a  b"), "no-break and em spaces");
        assertTrue(SearchQuery.of(" \t ").isEmpty());
        assertEquals(List.of("diamond", "sword"), SearchQuery.of("  Diamond   SWORD ").terms());
    }

    @Test
    void wordsMustAllMatch() {
        SearchableText item = SearchableText.of("Espada de Diamante", "minecraft:diamond_sword");
        assertTrue(SearchQuery.of("espada diamante").matchesAll(item));
        assertTrue(SearchQuery.of("diamante espada").matchesAll(item), "any order");
        assertTrue(SearchQuery.of("diamond sword").matchesAll(item), "words found in the id field");
        assertTrue(SearchQuery.of("espada sword").matchesAll(item), "words may come from different fields");
        assertFalse(SearchQuery.of("espada ferro").matchesAll(item));
        assertTrue(SearchQuery.of("shift click").matchesAll(SearchableText.of("Click while holding Shift")));
    }

    @Test
    void termsNeverSpanFields() {
        SearchableText text = SearchableText.of("Shift", "Click");
        assertFalse(SearchQuery.of("shift click").matchesPhrase(text));
        assertTrue(SearchQuery.of("shift click").matchesAll(text));
        assertFalse(SearchQuery.of("tcl").matchesAll(text), "no match across the field boundary");
    }

    @Test
    void phraseMatchesWithinOneField() {
        SearchableText text = SearchableText.of("Walk Forwards", "Movement");
        assertTrue(SearchQuery.of("walk  forw").matchesPhrase(text));
        assertFalse(SearchQuery.of("forwards walk").matchesPhrase(text));
    }

    @Test
    void emptyQueryMatchesEverything() {
        assertSame(SearchQuery.EMPTY, SearchQuery.of(""));
        assertSame(SearchQuery.EMPTY, SearchQuery.of(null));
        assertTrue(SearchQuery.EMPTY.matchesAll(SearchableText.EMPTY));
        assertTrue(SearchQuery.EMPTY.matchesPhrase(SearchableText.of("anything")));
    }

    @Test
    void fieldsKeepTheirPositions() {
        SearchableText text = SearchableText.of("Jump", null, "Space");
        assertEquals(3, text.size());
        assertEquals("", text.field(1));
        assertEquals("space", text.field(2));
        assertEquals(SearchableText.of("JUMP", "", "space"), text, "value equality");
    }

    @Test
    void prefixes() {
        SearchQuery q = SearchQuery.of("KEY:  Q ");
        assertEquals("q", q.afterPrefix("key:").text());
        assertTrue(SearchQuery.of("key:").afterPrefix("key:").isEmpty());
        assertNull(SearchQuery.of("keyboard").afterPrefix("key:"));
        assertNull(q.afterPrefix(""));
    }

    @Test
    void localizedLabelsAreSearchedAsGiven() {
        // The consumer supplies text in the active language; no translation happens in the core.
        SearchableText ptBr = SearchableText.of("Picareta de Netherita", "minecraft:netherite_pickaxe");
        assertTrue(SearchQuery.of("picareta").matchesAll(ptBr));
        assertTrue(SearchQuery.of("netherite pickaxe").matchesAll(ptBr), "the id still matches");
        assertFalse(SearchQuery.of("pickaxe netherita").matchesPhrase(ptBr));
    }

    @Test
    void resultsAreDeterministic() {
        List<SearchableText> entries = List.of(SearchableText.of("Música"), SearchableText.of("Musical Box"),
                SearchableText.of("Sound"), SearchableText.of("MÚSICA ambiente"));
        SearchQuery q = SearchQuery.of("musica");
        List<Integer> first = matching(entries, q);
        assertEquals(List.of(0, 1, 3), first, "input order is kept");
        assertEquals(first, matching(entries, SearchQuery.of(" MÚSICA ")), "same query, same result");
    }

    private static List<Integer> matching(List<SearchableText> entries, SearchQuery q) {
        var out = new ArrayList<Integer>();
        for (int i = 0; i < entries.size(); i++) {
            if (q.matchesAll(entries.get(i))) {
                out.add(i);
            }
        }
        return out;
    }
}
