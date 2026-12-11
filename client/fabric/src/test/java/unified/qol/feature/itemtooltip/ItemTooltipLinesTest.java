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
    void enchantmentLevelText() {
        assertEquals("III/III", ItemTooltipLines.levelText(3, 3, true), "Unbreaking at maximum");
        assertEquals("IV/V", ItemTooltipLines.levelText(4, 5, true), "Efficiency below maximum");
        assertEquals("I/I", ItemTooltipLines.levelText(1, 1, true), "Mending, single level");
        assertEquals("3/3", ItemTooltipLines.levelText(3, 3, false));
        assertEquals("4/5", ItemTooltipLines.levelText(4, 5, false));
        assertEquals("1/1", ItemTooltipLines.levelText(1, 1, false));
        assertEquals("X/V", ItemTooltipLines.levelText(10, 5, true), "above the maximum: never clamped");
        assertEquals("CCLV/V", ItemTooltipLines.levelText(255, 5, true), "the highest component level");
        assertEquals("III/VII", ItemTooltipLines.levelText(3, 7, true), "a datapack maximum");
        assertEquals("5000/V", ItemTooltipLines.levelText(5000, 5, true), "beyond Roman numerals: Arabic, bounded");
    }

    @Test
    void numberFormatDependsOnMaximumLevels() {
        var d = EnhancedItemTooltipSettings.DESCRIPTOR;
        var s = unified.qol.core.SettingsSnapshot.defaults(d).with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS,
                false);
        assertTrue(d.settingApplies(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, s));
        var off = s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, false);
        assertFalse(d.settingApplies(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, off), "greyed out");
        assertTrue(d.settingApplies(EnhancedItemTooltipSettings.SHOW_DURABILITY, off), "durability independent");
        assertFalse(off.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, true)
                .getBoolean(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS), "preference kept");
    }

    @Test
    void descriptor() {
        var d = EnhancedItemTooltipSettings.DESCRIPTOR;
        assertEquals("enhanced_item_tooltip", d.id());
        assertEquals(FeatureCategory.INVENTORY, d.category());
        assertTrue(d.defaultEnabled());
        assertEquals(java.util.List.of("show_durability", "show_max_enchantment_levels", "use_roman_numerals",
                "show_enchantment_damage_bonus"),
                d.settings().stream().map(s -> s.key()).toList());
        assertTrue(d.settings().stream().allMatch(s -> s.defaultValue().equals(true)), "all ON");
        assertEquals(java.util.Map.of("use_roman_numerals", "show_max_enchantment_levels"), d.requires());
    }
}
