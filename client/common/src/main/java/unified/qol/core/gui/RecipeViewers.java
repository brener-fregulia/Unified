package unified.qol.core.gui;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import unified.client.LoaderHooks;

/**
 * The recipe viewers (JEI, REI or EMI) beside a container screen. Shared through the Core: Inventory Search asks who
 * answers Ctrl+F, Inventory Tabs asks whether the screen's sides may be used (SA3.4, Q-SA32-3; RV3) and Unified Search
 * reports whether a viewer's search uses it. No viewer type is named here: each viewer's own entry point class in the
 * adapter package attaches a {@link Viewer}, so without the viewer nothing of it is ever loaded.
 */
public final class RecipeViewers {
    public static final String JEI = "jei";
    public static final String REI = "roughlyenoughitems";
    public static final String EMI = "emi";
    /** Fabric mod ids of the recipe viewers (inventory-search specification, unchanged). */
    public static final List<String> IDS = List.of(JEI, REI, EMI);

    /** What one viewer's public API answers; client thread. */
    public interface Viewer {
        /** Whether the viewer currently shows its search beside a container screen. */
        boolean searchShown();

        /** Gives the keyboard to the viewer's search field; false when it cannot. */
        boolean focusSearch();

        /** Whether the viewer keeps its panels clear of {@link InventoryLayouts#sideAreas}. */
        boolean avoidsSideAreas();

        /** Whether Unified Search takes part in the viewer's search. */
        SearchUse searchUse();
    }

    public enum SearchUse {
        /** The viewer has not started (JEI starts in a world). */
        NOT_STARTED,
        USED,
        /** The player must first choose Unified in the viewer (REI's input method). */
        PLAYER_CHOICE,
        /** Off because of a known fault of this viewer version: choosing Unified in it would end the game. */
        VIEWER_FAULT,
        /** The viewer does not offer or did not use the public API Unified needs. */
        UNAVAILABLE
    }

    /** Who answers Ctrl+F on a container screen. */
    public enum SearchKey { INVENTORY_SEARCH, VIEWER, VIEWER_FOCUSED }

    private static @Nullable List<String> installed;
    private static final Map<String, Viewer> ATTACHED = new ConcurrentHashMap<>();

    private RecipeViewers() {
    }

    public static List<String> installed() {
        if (installed == null) {
            installed = IDS.stream().filter(LoaderHooks.get()::isLoaded).toList();
        }
        return installed;
    }

    public static boolean present() {
        return !installed().isEmpty();
    }

    /** From a viewer's own entry point; a viewer that starts again replaces its former self. */
    public static void attach(String id, Viewer viewer) {
        ATTACHED.put(id, new Guarded(viewer));
    }

    /** A viewer version whose API lost a method must not break a container screen: it then answers "no". */
    record Guarded(Viewer viewer) implements Viewer {
        private static <T> T or(Supplier<T> answer, T otherwise) {
            try {
                return answer.get();
            } catch (LinkageError e) {
                return otherwise;
            }
        }

        @Override
        public boolean searchShown() {
            return or(viewer::searchShown, false);
        }

        @Override
        public boolean focusSearch() {
            return or(viewer::focusSearch, false);
        }

        @Override
        public boolean avoidsSideAreas() {
            return or(viewer::avoidsSideAreas, false);
        }

        @Override
        public SearchUse searchUse() {
            return or(viewer::searchUse, SearchUse.UNAVAILABLE);
        }
    }

    public static @Nullable Viewer attached(String id) {
        return ATTACHED.get(id);
    }

    /** Whether tabs may stand beside the container: every installed viewer keeps clear of them. */
    public static boolean sidesFree() {
        return sidesFree(installed(), ATTACHED);
    }

    /** Ctrl+F was pressed on a container screen; focuses REI's search when it is REI's to answer. */
    public static SearchKey pressSearchKey() {
        return pressSearchKey(installed(), ATTACHED);
    }

    static boolean sidesFree(List<String> installed, Map<String, Viewer> attached) {
        for (String id : installed) {
            Viewer viewer = attached.get(id);
            if (viewer == null || !viewer.avoidsSideAreas()) {
                return false;
            }
        }
        return true;
    }

    /**
     * JEI and EMI bind Ctrl+F themselves, so the key is left to them. REI binds no key to its search by default
     * (BL-RV1), so Unified focuses REI's field for it. A viewer that shows no search leaves the key to Inventory Search.
     */
    static SearchKey pressSearchKey(List<String> installed, Map<String, Viewer> attached) {
        for (String id : installed) {
            Viewer viewer = attached.get(id);
            if (!id.equals(REI) && (viewer == null || viewer.searchShown())) {
                return SearchKey.VIEWER;
            }
        }
        Viewer rei = installed.contains(REI) ? attached.get(REI) : null;
        return rei != null && rei.searchShown() && rei.focusSearch() ? SearchKey.VIEWER_FOCUSED
                : SearchKey.INVENTORY_SEARCH;
    }
}
