package unified.qol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import unified.qol.core.gui.GuiAlign;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiLayoutInput;
import unified.qol.core.gui.InventoryLayoutCoordinator;
import unified.qol.feature.enhancedstats.ItemColumn;
import unified.qol.feature.enhancedstats.ItemStat;
import unified.qol.feature.enhancedstats.SortKey;
import unified.qol.feature.enhancedstats.StatTotal;
import unified.qol.feature.enhancedstats.StatsPrefs;
import unified.qol.feature.enhancedstats.StatsTab;
import unified.qol.feature.enhancedstats.TabView;
import unified.qol.feature.enhancedstats.UnitGroup;
import unified.qol.search.SearchQuery;
import unified.qol.search.SearchableText;

/**
 * R2.2 (QoL Kotlin → Java): the Kotlin semantics the Java types must keep and that the feature tests do not pin down
 * on their own: constructor defaults, exception messages, persisted map order, lenient reading, equality.
 */
class JavaMigrationTest {
    @Test
    void contributionConstructorsKeepTheKotlinDefaults() {
        var full = new GuiContribution("a.row", 1, 2, 10, 8, 50, 40, GuiAlign.START, true, 0);
        assertEquals(full, new GuiContribution("a.row", 1, 2, 10, 8, 50, 40), "start-aligned, visible, inset 0");
        assertEquals(full, new GuiContribution("a.row", 1, 2, 10, 8, 50, 40, GuiAlign.START));
        assertEquals(full, new GuiContribution("a.row", 1, 2, 10, 8, 50, 40, GuiAlign.START, true));
        assertEquals(GuiAlign.END, new GuiContribution("a.row", 1, 2, 10, 8, 50, 40, GuiAlign.END).align());
    }

    @Test
    void contributionAndLayoutMessagesAreUnchanged() {
        assertEquals("contribution id must be a stable lowercase id: Bad Id", assertThrows(
                IllegalArgumentException.class, () -> new GuiContribution("Bad Id", 1, 1, 10, 10, 10, 10)).getMessage());
        assertEquals("x: 0 < compactHeight <= preferredHeight", assertThrows(IllegalArgumentException.class,
                () -> new GuiContribution("x", 1, 1, 10, 0, 10, 10)).getMessage());
        assertEquals("x: 0 < minWidth <= preferredWidth", assertThrows(IllegalArgumentException.class,
                () -> new GuiContribution("x", 1, 1, 10, 10, 10, 11)).getMessage());
        assertEquals("x: inset >= 0", assertThrows(IllegalArgumentException.class,
                () -> new GuiContribution("x", 1, 1, 10, 10, 10, 10, GuiAlign.START, true, -1)).getMessage());
        var c = new GuiContribution("a.row", 1, 1, 10, 10, 10, 10);
        var input = new GuiLayoutInput(400, 300, 100, 100, 176, List.of());
        assertEquals("duplicate contribution id in [a.row, a.row]", assertThrows(IllegalArgumentException.class,
                () -> InventoryLayoutCoordinator.layout(input, List.of(c, c))).getMessage());
        assertNull(InventoryLayoutCoordinator.layout(input, List.of(c)).of("missing.row"));
    }

    @Test
    void viewSettingKeepsTabAndFieldOrder() {
        var view = StatsPrefs.DEFAULTS.withView(StatsTab.MOBS, new TabView(SortKey.KILLED, true, UnitGroup.ALL))
                .viewSetting();
        assertEquals(List.of("general", "items", "mobs"), new ArrayList<>(view.keySet()), "tabs in StatsTab order");
        for (Map<String, Object> entry : view.values()) {
            assertEquals(List.of("sort", "descending", "group"), new ArrayList<>(entry.keySet()));
        }
        assertEquals(Map.of("sort", "killed", "descending", true, "group", "all"), view.get("mobs"));
        assertTrue(view instanceof LinkedHashMap<?, ?>, "a mutable ordered map, as Kotlin's associate gave");
    }

    @Test
    void readingIgnoresValuesOfTheWrongType() {
        Map<String, Map<String, Object>> odd = Map.of("general", Map.of("sort", 5, "descending", "true", "group", 1));
        assertEquals(StatsPrefs.DEFAULT_VIEW, StatsPrefs.read("general", false, odd).view(StatsTab.GENERAL));
    }

    @Test
    void prefsEqualityDoesNotDependOnHowDefaultsWereGiven() {
        var explicit = new StatsPrefs(StatsTab.GENERAL, false, Map.of(StatsTab.ITEMS, StatsPrefs.DEFAULT_VIEW));
        assertEquals(StatsPrefs.DEFAULTS, explicit);
        assertEquals(StatsPrefs.DEFAULTS.hashCode(), explicit.hashCode());
        assertNotEquals(StatsPrefs.DEFAULTS, StatsPrefs.DEFAULTS.withHideZeros(true));
        assertEquals(new TabView(SortKey.VALUE, true, UnitGroup.TIME),
                StatsPrefs.DEFAULT_VIEW.withSort(SortKey.VALUE, true).withGroup(UnitGroup.TIME), "record equality");
    }

    @Test
    void itemRowsNeedOneValuePerColumnAndCopyThem() {
        int columns = ItemColumn.ENTRIES.size();
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < columns; i++) {
            texts.add("-");
        }
        assertThrows(IllegalArgumentException.class,
                () -> new ItemStat("a", "A", new int[columns - 1], texts, false, null));
        int[] values = new int[columns];
        var row = new ItemStat("a", "A", values, texts, false, null);
        values[0] = 7;
        assertEquals(0, row.value(ItemColumn.MINED), "the array is copied");
    }

    @Test
    void totalsSkipNotApplicableAndReportSaturation() {
        assertEquals(new StatTotal((long) Integer.MAX_VALUE + 1, true, 2),
                StatTotal.of(List.of(-1, Integer.MAX_VALUE, 1)));
    }

    @Test
    void searchValuesCompareByContent() {
        assertEquals(SearchQuery.of("  Stone "), SearchQuery.of("stone"));
        assertEquals(SearchQuery.of("  Stone ").hashCode(), SearchQuery.of("stone").hashCode());
        assertEquals(SearchableText.of("Stone", "minecraft:stone"), SearchableText.of("STONE", "minecraft:stone"));
        assertNotEquals(SearchableText.of("Stone"), SearchableText.of("Stone", "minecraft:stone"));
    }
}
