package unified.qol.feature.inventorysearch;

import java.util.List;
import org.jspecify.annotations.Nullable;
import unified.qol.core.gui.GuiAlign;
import unified.qol.core.gui.GuiAllocation;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.GuiSlotState;

/**
 * Where the search control goes on a container screen (modular-inventory-gui-v1.md §17–§18, MG2–MG3;
 * inventory-search-v1.md §16). The row directly above the container is Search's allocation in the screen's shared
 * layout snapshot ({@code InventoryLayouts}, the same one Inventory Tabs reads); this class only declares the
 * contribution and adds Search's own fallbacks when the coordinator collapses the row. Pure geometry in GUI pixels,
 * unit-tested. Minecraft 26.3 facts (verified in the bytecode): titles are drawn at (titleLabelX, 6) with a 9 px font;
 * the first slot row's border starts at y 17; slots span x 7–169 of a 176 px container;
 * {@code topPos = (height − imageHeight) / 2}.
 */
public final class SearchFieldLayout {
    public static final String ID = "qol.inventory_search";
    public static final int HEIGHT = 12;
    /**
     * The row's preferred width (US2.1): the slot columns of a vanilla 176 px container (176 − 2 × {@link #MARGIN}),
     * so the coordinator gives the field all the free width of its row (fewer pixels where obstacles shorten it).
     * About 25 characters of the default font, enough for {@code minecraft:diamond_pickaxe} next to a match count.
     * Until US2.1 it was a fixed 88 px (about 13 characters).
     */
    public static final int MAX_WIDTH = 176 - 2 * 7;
    /** The field opened on request in the title row is never narrower than before US2.1. */
    public static final int EXPANDED_MIN_WIDTH = 88;
    public static final int MIN_WIDTH = 50;
    public static final int ICON_SIZE = 12;
    /** The title row's top; a box there ends at y 16, above the slot borders at y 17. */
    public static final int ROW_Y = 4;
    public static final int GAP = 4;
    /** The inner margin of a 176 px container (slots span x 7–169). */
    public static final int MARGIN = 7;

    /**
     * Search's row: nearest the container (order 200, below Inventory Tabs' 100) and the first to give up space
     * (priority 10, Q-GUI2 recommended); within the slot columns ({@link #MARGIN} in from each side), right-aligned.
     */
    public static final GuiContribution CONTRIBUTION = contribution(true);

    private SearchFieldLayout() {
    }

    /** The contribution; not {@code visible} (feature off) reserves no space. */
    public static GuiContribution contribution(boolean visible) {
        return new GuiContribution(ID, 200, 10, HEIGHT, HEIGHT, MAX_WIDTH, MIN_WIDTH, GuiAlign.END, visible, MARGIN);
    }

    /** Which screens get Search (support only; placement no longer depends on it). */
    public enum Kind { CONTAINER, INVENTORY }

    public enum Placement {
        /** The coordinator's row above the container. */
        ROW,
        /** Collapsed, with room for the search icon at the right end of the title row (nothing detected there). */
        ICON,
        /** Collapsed, no safe place: no widget; Ctrl+F may still open the field ({@link #expanded}) on request. */
        NONE,
    }

    /** A rectangle in screen GUI coordinates; {@code state} is the coordinator's decision for the row. */
    public record Box(int x, int y, int width, int height, Placement placement, GuiSlotState state) {
    }

    /**
     * @param allocation Search's allocation in the shared snapshot (not HIDDEN: the feature is on)
     * @param obstacles visible widgets of other mods and vanilla (the snapshot's), in screen coordinates
     * @param titleX the title's x inside the container ({@code titleLabelX}); {@code titleWidth} 0 when there is none
     */
    public static Box plan(GuiAllocation allocation, int left, int top, int imageWidth, List<GuiRect> obstacles,
            int titleX, int titleWidth) {
        GuiRect r = allocation.rect();
        if (r != null) {
            return new Box(r.x(), r.y(), r.width(), r.height(), Placement.ROW, allocation.state());
        }
        GuiRect icon = new GuiRect(left + imageWidth - MARGIN - ICON_SIZE, top + ROW_Y, ICON_SIZE, ICON_SIZE);
        boolean clearOfTitle = left + titleX + titleWidth + GAP <= icon.x();
        if (clearOfTitle && noneIntersect(obstacles, icon)) {
            return new Box(icon.x(), icon.y(), ICON_SIZE, ICON_SIZE, Placement.ICON, allocation.state());
        }
        return new Box(icon.x(), icon.y(), 0, 0, Placement.NONE, allocation.state());
    }

    /**
     * The field opened on request (Ctrl+F or the icon) when the row has no room: the title row's right part, above the
     * slots. Since US2.1 it takes all the width right of the container title ({@code titleX}, {@code titleWidth}) up to
     * the slot columns; with no title (0: the player inventory, whose armour slots start at the left) it keeps the
     * former width; but never less than {@link #EXPANDED_MIN_WIDTH} (the former fixed width, which may
     * cover the end of a long title as before). Null when a detected widget is there, so it is never drawn over another
     * control. Text longer than the field scrolls horizontally (the edit box's own behaviour).
     */
    public static @Nullable GuiRect expanded(int left, int top, int imageWidth, List<GuiRect> obstacles, int titleX,
            int titleWidth) {
        int right = left + imageWidth - MARGIN;
        int columns = imageWidth - 2 * MARGIN;
        // Without a title in that row (the player inventory: armour slots on the left) the former width is kept.
        int besideTitle = titleWidth == 0 ? 0 : right - (left + titleX + titleWidth + GAP);
        int width = Math.min(columns, Math.max(EXPANDED_MIN_WIDTH, besideTitle));
        GuiRect box = new GuiRect(right - width, top + ROW_Y, width, HEIGHT);
        return noneIntersect(obstacles, box) ? box : null;
    }

    private static boolean noneIntersect(List<GuiRect> obstacles, GuiRect box) {
        for (GuiRect o : obstacles) {
            if (o.intersects(box)) {
                return false;
            }
        }
        return true;
    }
}
