package unified.viewers;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import unified.qol.core.gui.GuiRect;

/** What the test needs from a recipe viewer, answered through the viewer's public API only. */
interface Viewer {
    /** The installed viewers' probes. */
    List<Viewer> ALL = new ArrayList<>();

    String name();

    String modId();

    boolean ready();

    void search(String text);

    String searchText();

    /** Whether a search still runs, so that {@link #results} are those of the text before; false when it cannot tell. */
    default boolean stillSearching() {
        return false;
    }

    /** The items the viewer lists for the current search, in its order. */
    List<ItemStack> results();

    boolean searchFocused();

    /** The rectangle of the item panel, or null when it is not shown. */
    GuiRect panel();

    /** Whether the viewer's item panel lies under this rectangle. */
    default boolean covers(GuiRect area) {
        GuiRect panel = panel();
        return panel != null && panel.intersects(area);
    }

    /** Everything else the viewer keeps beside the container that its public API tells: search field, bookmarks. */
    List<GuiRect> otherAreas();

    /** Queries of the test corpus the viewer answers by itself with its default settings. */
    boolean findsAlone(String query);

    void showRecipes(ItemStack item);

    void showUses(ItemStack item);

    boolean recipesOpen();

    /** How often the viewer (re)started its plugins: a live switch must not change it. */
    int starts();
}
