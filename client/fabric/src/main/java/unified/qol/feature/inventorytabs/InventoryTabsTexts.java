package unified.qol.feature.inventorytabs;

/** Inventory Tabs translation keys (inventory-tabs-v1.md §8). */
public final class InventoryTabsTexts {
    static final String PREFIX = "qol_unified.inventory_tabs.";
    public static final String NARRATION = PREFIX + "narration";
    public static final String SELECTED = PREFIX + "selected";
    public static final String NOT_SELECTED = PREFIX + "not_selected";
    public static final String DISTANCE = PREFIX + "distance";
    public static final String OPEN_NOW = PREFIX + "open_now";
    public static final String PREVIOUS_PAGE = PREFIX + "previous_page";
    public static final String NEXT_PAGE = PREFIX + "next_page";
    public static final String PAGE = PREFIX + "page";

    private InventoryTabsTexts() {
    }

    public static String refusal(Refusal refusal) {
        return PREFIX + "refused." + refusal.getKey();
    }
}
