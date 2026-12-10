package unified.qol.feature.itemtooltip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import unified.qol.core.FeatureCategory;

/** enhanced-item-tooltip-v1.md §3: one durability line, only for damageable stacks, never twice with F3+H. */
class ItemTooltipLinesTest {
    @Test
    void durabilityLineRules() {
        assertTrue(ItemTooltipLines.showDurability(true, true, true, false, false), "undamaged, normal tooltip");
        assertTrue(ItemTooltipLines.showDurability(true, true, true, false, true), "damaged, normal tooltip");
        assertTrue(ItemTooltipLines.showDurability(true, true, true, true, false), "F3+H, undamaged: vanilla has none");
        assertFalse(ItemTooltipLines.showDurability(true, true, true, true, true), "F3+H, damaged: vanilla's line");
        assertFalse(ItemTooltipLines.showDurability(true, false, true, false, false), "not damageable");
        assertFalse(ItemTooltipLines.showDurability(true, true, false, false, true), "damage hidden by the item");
        assertFalse(ItemTooltipLines.showDurability(false, true, true, false, true), "setting or feature off");
    }

    @Test
    void descriptor() {
        var d = EnhancedItemTooltipSettings.DESCRIPTOR;
        assertEquals("enhanced_item_tooltip", d.id());
        assertEquals(FeatureCategory.INVENTORY, d.category());
        assertTrue(d.defaultEnabled());
        assertTrue(d.settings().stream().anyMatch(s -> s.key().equals("show_durability")
                && s.defaultValue().equals(true)));
    }
}
