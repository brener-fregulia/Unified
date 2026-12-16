package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** BUG-TI-02: which custom names count as meaningful. */
class EntityNameTest {
    @Test
    void blankNamesAreNotMeaningful() {
        assertFalse(EntityDetails.hasVisibleText(null));
        assertFalse(EntityDetails.hasVisibleText(""));
        assertFalse(EntityDetails.hasVisibleText("   \t"));
    }

    @Test
    void visibleNamesAre() {
        assertTrue(EntityDetails.hasVisibleText("Grumm"));
        assertTrue(EntityDetails.hasVisibleText(" a "));
    }
}
