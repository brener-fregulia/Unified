package unified.qol.core.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DebugTintTest {
    private static final int VANILLA = 0xFFE0E0E0;
    private static final int GREEN = 0xFF8CE68C;
    private static final int CYAN = 0xFF7FDBEA;

    @BeforeEach
    void frame() {
        DebugTint.beginFrame();
    }

    @Test
    void untaggedTextKeepsVanillaColor() {
        assertEquals(VANILLA, DebugTint.tint(new String("FPS"), VANILLA));
    }

    @Test
    void tagsByIdentityNotByEquality() {
        String fps = new String("60 fps");
        String sameText = new String("60 fps");
        DebugTint.tag(fps, GREEN);
        assertEquals(GREEN, DebugTint.tint(fps, VANILLA));
        assertEquals(VANILLA, DebugTint.tint(sameText, VANILLA), "another line with equal text is not tagged");
    }

    @Test
    void textFromTwoEntriesWithDifferentColorsStaysVanilla() {
        String shared = "shared";
        DebugTint.tag(shared, GREEN);
        DebugTint.tag(shared, CYAN);
        assertEquals(VANILLA, DebugTint.tint(shared, VANILLA));
        DebugTint.tag(shared, GREEN); // a third tag never revives a conflict into a color
        assertEquals(VANILLA, DebugTint.tint(shared, VANILLA));
    }

    @Test
    void sameColorTwiceIsNoConflict() {
        String line = new String("x");
        DebugTint.tag(line, GREEN);
        DebugTint.tag(line, GREEN);
        assertEquals(GREEN, DebugTint.tint(line, VANILLA));
    }

    @Test
    void emptyTextNullAndZeroColorAreIgnored() {
        DebugTint.tag("", GREEN);
        DebugTint.tag(null, GREEN);
        String line = new String("y");
        DebugTint.tag(line, 0);
        assertEquals(VANILLA, DebugTint.tint("", VANILLA));
        assertEquals(VANILLA, DebugTint.tint(line, VANILLA));
    }

    @Test
    void aNewFrameForgetsTags() {
        String line = new String("z");
        DebugTint.tag(line, GREEN);
        DebugTint.beginFrame();
        assertEquals(VANILLA, DebugTint.tint(line, VANILLA));
    }

    @Test
    void textAddedDuringAnEntryTakesItsColorOnlyThen() {
        String before = new String("before");
        String inside = new String("inside");
        String after = new String("after");
        DebugTint.tagCurrent(before);
        DebugTint.during(0xFF8CE68C, () -> {
            DebugTint.tagCurrent(inside);
            DebugTint.tagCurrentAll(java.util.List.of(new String("a"), new String("b")));
        });
        DebugTint.tagCurrent(after);
        assertEquals(VANILLA, DebugTint.tint(before, VANILLA));
        assertEquals(0xFF8CE68C, DebugTint.tint(inside, VANILLA));
        assertEquals(VANILLA, DebugTint.tint(after, VANILLA));
    }

    @Test
    void noColorAndFailuresLeaveNothingCurrent() {
        String plain = new String("plain");
        DebugTint.during(0, () -> DebugTint.tagCurrent(plain));
        assertEquals(VANILLA, DebugTint.tint(plain, VANILLA));
        try {
            DebugTint.during(0xFF7FDBEA, () -> {
                throw new IllegalStateException("entry failed");
            });
        } catch (IllegalStateException expected) {
            // the entry's own failure propagates, as without Enhanced Debug
        }
        String later = new String("later");
        DebugTint.tagCurrent(later);
        assertEquals(VANILLA, DebugTint.tint(later, VANILLA));
    }
}
