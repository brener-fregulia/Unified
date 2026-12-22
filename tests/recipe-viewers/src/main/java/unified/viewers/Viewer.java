package unified.viewers;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import unified.qol.core.gui.GuiRect;

/** What the prototype and its test need from a recipe viewer, answered through the viewer's public API only. */
interface Viewer {
    String name();

    /** The items the viewer indexes, or an empty list while it is not ready. */
    List<ItemStack> items();

    /** Runs the current search again (after the Unified switch, the language or the tags changed). */
    void searchAgain();

    void search(String text);

    /** The items the viewer lists for the current search. */
    List<ItemStack> results();

    boolean searchFocused();

    /** The rectangle of the item panel, or null when it is not shown. */
    GuiRect panel();

    /** The viewer's search field, or null when its public API does not tell. */
    GuiRect searchField();

    /** Queries of the test corpus the viewer answers by itself with its default settings. */
    boolean findsAlone(String query);

    void showRecipes(ItemStack item);

    void showUses(ItemStack item);

    boolean recipesOpen();

    /** How often the viewer asked for exclusion areas. */
    int exclusionQueries();

    /** How often the viewer (re)started its plugins: a live switch must not change it. */
    int starts();
}
