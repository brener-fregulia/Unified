package unified.client.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.text.Normalizer;
import org.junit.jupiter.api.Test;

/**
 * The shared fold (unified-search-v1.md §6.1, BL-US2). Item names are the Minecraft 26.3 names verified in US0
 * (docs/discovery/unified-search-item-discovery.md §9).
 */
class SearchFoldTest {
    private static String nfd(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD);
    }

    @Test
    void latinGreekCyrillicAndTurkishLoseDiacritics() {
        assertEquals("elitros", SearchFold.fold("Élitros"));
        assertEquals("balde de agua", SearchFold.fold("Balde de Água"));
        assertEquals("maca", SearchFold.fold("Maçã"));
        assertEquals("ελυτρα", SearchFold.fold("Έλυτρα"));
        assertEquals("лед", SearchFold.fold("Лёд"));
        assertEquals("iksir", SearchFold.fold("İksir"), "dotted capital I: the dot is U+0307");
        assertEquals("cam", SearchFold.fold("Cam"));
        assertEquals("tieng viet", SearchFold.fold("Tiếng Việt"), "stacked Vietnamese marks");
    }

    @Test
    void japaneseVoicingMarksAreKept() {
        String diamond = SearchFold.fold("ダイヤモンド");
        assertEquals("ダイヤモンド", diamond, "recomposed, not タイヤモント");
        assertFalse(diamond.contains(SearchFold.fold("タイヤ")), "tyre no longer finds diamond (E1: 16 false hits)");
        assertTrue(diamond.contains(SearchFold.fold("ダイヤ")));
        assertFalse(SearchFold.fold("ダ").equals(SearchFold.fold("タ")));
        assertEquals("パン", SearchFold.fold(nfd("パン")), "handakuten recomposed from NFD input");
    }

    @Test
    void indicAndThaiSignsAreKept() {
        // E1: production folding made 8 Hindi item names collide, e.g. glass and shears.
        assertNotEquals(SearchFold.fold("काँच"), SearchFold.fold("कैंची"));
        assertEquals("हीरा", SearchFold.fold("हीरा"), "not हर");
        assertEquals("เพชร", SearchFold.fold("เพชร"));
        assertEquals("ไม้", SearchFold.fold("ไม้"), "Thai tone mark kept");
        assertNotEquals(SearchFold.fold("ไม้"), SearchFold.fold("ไม"));
        assertEquals(SearchFold.fold("क़"), SearchFold.fold(nfd("क़")), "nukta: canonical forms equal");
    }

    @Test
    void canonicallyEquivalentTextFoldsTheSame() {
        for (String text : new String[] {"Poção", "Élitros", "ダイヤモンド", "काँच", "Лёд", "İksir", "다이아몬드"}) {
            assertEquals(SearchFold.fold(text), SearchFold.fold(nfd(text)), text);
            assertEquals(SearchFold.fold(text), SearchFold.fold(Normalizer.normalize(text, Normalizer.Form.NFC)), text);
        }
    }

    @Test
    void koreanKeepsItsPreviousMatching() {
        // Every search decomposed Hangul before US1; the fold still does, after NFC, so these behave as before.
        String diamond = SearchFold.fold("다이아몬드");
        assertTrue(diamond.contains(SearchFold.fold("다이아")), "complete syllables");
        assertTrue(diamond.contains(SearchFold.fold("아몬드")), "a sequence of complete syllables");
        assertTrue(diamond.contains(SearchFold.fold("다이아모")), "a syllable still being composed (모 → 몬)");
        assertTrue(diamond.contains(SearchFold.fold(nfd("다이아몬"))), "conjoining jamo typed directly");
        assertEquals(diamond, SearchFold.fold(nfd("다이아몬드")));
        assertTrue(SearchFold.fold("겉날개").contains(SearchFold.fold("겉나")), "elytra, partial last syllable");
        // Unchanged limits: a final consonant that will move to the next syllable, and compatibility jamo.
        assertFalse(SearchFold.fold("나무").contains(SearchFold.fold("남")));
        assertFalse(diamond.contains(SearchFold.fold("다이아ㅁ")));
    }

    @Test
    void whitespaceAndIdentifiers() {
        assertEquals("shift click", SearchFold.fold("  Shift \t\n click  "));
        assertEquals("a b", SearchFold.fold("a  b"), "no-break and em spaces");
        assertEquals("a  b", SearchFold.foldKeepingSpaces("A  B"), "Settings keeps spacing as typed");
        assertEquals("minecraft:elytra", SearchFold.fold("minecraft:elytra"));
        assertEquals("#minecraft:logs", SearchFold.fold("#minecraft:LOGS"));
        assertEquals("unified_test:test_gem/x-1.2", SearchFold.fold("unified_test:test_gem/x-1.2"));
        assertEquals("", SearchFold.fold(null));
        assertEquals("", SearchFold.fold("   "));
    }

    @Test
    void documentedLimitations() {
        assertEquals("straße", SearchFold.fold("Straße"), "no ß expansion");
        assertEquals("łodz", SearchFold.fold("Łódź"), "ł is a letter, not l + mark");
        assertEquals("ı", SearchFold.fold("ı"), "dotless i stays");
        assertEquals("οδος", SearchFold.fold("ΟΔΟΣ"), "final sigma from Java's lower-case rule");
        assertNotEquals(SearchFold.fold("οδοσ"), SearchFold.fold("οδος"), "σ and ς stay distinct");
        assertEquals("²", SearchFold.fold("²"), "no NFKC");
        assertEquals("🎵 note", SearchFold.fold("🎵 Note"), "supplementary characters survive");
        assertEquals(SearchFold.fold("Maça"), SearchFold.fold("Maçã"), "accent folding collision: mace = apple");
        assertEquals(SearchFold.fold("پر"), SearchFold.fold("پُر"), "Persian: feather = full (a tooltip, not a name)");
    }

    /** Q-USR12 (US2): optional Arabic marks fold away; letters, other-language signs and canonical forms do not. */
    @Test
    void arabicOptionalMarks() {
        // Hamza above or below and maddah, written precomposed (NFD splits them off the letter).
        assertEquals(SearchFold.fold("اخضر"), SearchFold.fold("أخضر"), "green: alef with hamza above");
        assertEquals(SearchFold.fold("اليترا"), SearchFold.fold("إليترا"), "elytra: alef with hamza below");
        assertEquals(SearchFold.fold("ابريق"), SearchFold.fold("آبريق"), "alef with madda");
        assertEquals("مرجاني مضيء", SearchFold.fold("مرجاني مضيء"), "standalone hamza U+0621 is a letter: kept");
        assertEquals(SearchFold.fold("رووس"), SearchFold.fold("رؤوس"), "waw with hamza above");
        assertEquals(SearchFold.fold("شاطي"), SearchFold.fold("شاطئ"), "yeh with hamza above");
        // Harakat, shadda, sukun, tanwin and superscript alef.
        assertEquals("مسمد", SearchFold.fold("مسمِّد"), "composter: kasra and shadda");
        assertEquals("حجر اسود مذهب", SearchFold.fold("حجر أسود مُذَهَّب"), "gilded blackstone");
        assertEquals(SearchFold.fold("يسارا"), SearchFold.fold("يساراً"), "tanwin fath");
        assertEquals(SearchFold.fold("هذا"), SearchFold.fold("هٰذا"), "superscript alef");
        assertEquals(SearchFold.fold("سكون"), SearchFold.fold("سْكُون"), "sukun and damma");
        // The same text typed decomposed or precomposed is the same.
        assertEquals(SearchFold.fold("أخضر"), SearchFold.fold("\u0627\u0654\u062E\u0636\u0631"));
        // Distinct letters stay distinct: teh marbuta, alef maksura, alef wasla, tatweel, Persian letters.
        assertNotEquals(SearchFold.fold("تفاحة"), SearchFold.fold("تفاحه"), "teh marbuta is not heh");
        assertNotEquals(SearchFold.fold("على"), SearchFold.fold("علي"), "alef maksura is not yeh");
        assertNotEquals(SearchFold.fold("ٱ"), SearchFold.fold("ا"), "alef wasla is its own letter");
        assertNotEquals(SearchFold.fold("كـتاب"), SearchFold.fold("كتاب"), "tatweel is kept");
        assertNotEquals(SearchFold.fold("پ"), SearchFold.fold("ب"), "peh is not beh");
        // Other-language signs of the Arabic combining range are kept.
        assertNotEquals(SearchFold.fold("ب\u0656"), SearchFold.fold("ب"), "subscript alef");
        assertNotEquals(SearchFold.fold("ب\u065F"), SearchFold.fold("ب"), "wavy hamza below");
        // The unfolded form keeps the marks, so a query typed with them ranks first.
        assertEquals("أخضر", SearchFold.lowerCase("أخضر"));
        assertNotEquals(SearchFold.lowerCase("اخضر"), SearchFold.lowerCase("أخضر"));
    }

    @Test
    void lowerCaseKeepsDiacritics() {
        assertEquals("maçã dourada", SearchFold.lowerCase("  Maçã   Dourada"));
        assertEquals(SearchFold.lowerCase("Maçã"), SearchFold.lowerCase(nfd("Maçã")));
        assertNotEquals(SearchFold.lowerCase("Maçã"), SearchFold.lowerCase("Maça"));
    }

    @Test
    void onlyTheFiveBlocksAndArabicMarksAreRemoved() {
        assertTrue(SearchFold.isRemovedDiacritic(0x0301));
        assertTrue(SearchFold.isRemovedDiacritic(0x1AB0));
        assertTrue(SearchFold.isRemovedDiacritic(0x1DFF));
        assertTrue(SearchFold.isRemovedDiacritic(0x20D7));
        assertTrue(SearchFold.isRemovedDiacritic(0xFE2F));
        assertFalse(SearchFold.isRemovedDiacritic(0x3099), "kana voicing");
        assertFalse(SearchFold.isRemovedDiacritic(0x093F), "Devanagari vowel sign");
        assertFalse(SearchFold.isRemovedDiacritic(0x0E34), "Thai vowel");
        assertTrue(SearchFold.isRemovedDiacritic(0x064B), "Arabic fathatan");
        assertTrue(SearchFold.isRemovedDiacritic(0x0651), "Arabic shadda");
        assertTrue(SearchFold.isRemovedDiacritic(0x0654), "Arabic hamza above");
        assertTrue(SearchFold.isRemovedDiacritic(0x0655), "Arabic hamza below");
        assertTrue(SearchFold.isRemovedDiacritic(0x0670), "Arabic superscript alef");
        assertFalse(SearchFold.isRemovedDiacritic(0x064A), "Arabic yeh");
        assertFalse(SearchFold.isRemovedDiacritic(0x0656), "Arabic subscript alef");
        assertFalse(SearchFold.isRemovedDiacritic(0x065F), "Arabic wavy hamza below");
        assertFalse(SearchFold.isRemovedDiacritic(0x0621), "Arabic letter hamza");
        assertFalse(SearchFold.isRemovedDiacritic(0x0640), "Arabic tatweel");
        assertFalse(SearchFold.isRemovedDiacritic(0x066F));
        assertFalse(SearchFold.isRemovedDiacritic(0x0370));
    }
}
