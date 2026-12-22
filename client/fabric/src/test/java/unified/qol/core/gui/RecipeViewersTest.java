package unified.qol.core.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import unified.qol.core.gui.RecipeViewers.SearchKey;
import unified.qol.core.gui.RecipeViewers.SearchUse;
import unified.qol.core.gui.RecipeViewers.Viewer;

/** RV3: who answers Ctrl+F (BL-RV1) and whether tabs may stand beside the container. */
class RecipeViewersTest {
    private record Fake(boolean searchShown, boolean avoidsSideAreas) implements Viewer {
        @Override
        public boolean focusSearch() {
            return true;
        }

        @Override
        public SearchUse searchUse() {
            return SearchUse.USED;
        }
    }

    private static final Viewer SHOWN = new Fake(true, true);
    private static final Viewer HIDDEN = new Fake(false, true);
    private static final String JEI = RecipeViewers.JEI;
    private static final String REI = RecipeViewers.REI;

    @Test
    void searchKey() {
        assertEquals(SearchKey.INVENTORY_SEARCH, RecipeViewers.pressSearchKey(List.of(), Map.of()));
        assertEquals(SearchKey.VIEWER, RecipeViewers.pressSearchKey(List.of(JEI), Map.of(JEI, SHOWN)));
        assertEquals(SearchKey.INVENTORY_SEARCH, RecipeViewers.pressSearchKey(List.of(JEI), Map.of(JEI, HIDDEN)));
        assertEquals(SearchKey.VIEWER, RecipeViewers.pressSearchKey(List.of("emi"), Map.of()), "EMI has no adapter");
        assertEquals(SearchKey.VIEWER_FOCUSED, RecipeViewers.pressSearchKey(List.of(REI), Map.of(REI, SHOWN)));
        assertEquals(SearchKey.INVENTORY_SEARCH, RecipeViewers.pressSearchKey(List.of(REI), Map.of(REI, HIDDEN)));
        assertEquals(SearchKey.INVENTORY_SEARCH, RecipeViewers.pressSearchKey(List.of(REI), Map.of()),
                "without its adapter REI focuses nothing");
        assertEquals(SearchKey.VIEWER, RecipeViewers.pressSearchKey(List.of(JEI, REI), Map.of(JEI, SHOWN, REI, SHOWN)));
        assertEquals(SearchKey.VIEWER_FOCUSED,
                RecipeViewers.pressSearchKey(List.of(JEI, REI), Map.of(JEI, HIDDEN, REI, SHOWN)));
    }

    @Test
    void sides() {
        assertTrue(RecipeViewers.sidesFree(List.of(), Map.of()));
        assertTrue(RecipeViewers.sidesFree(List.of(JEI, REI), Map.of(JEI, SHOWN, REI, SHOWN)));
        assertFalse(RecipeViewers.sidesFree(List.of(JEI, REI), Map.of(JEI, SHOWN)), "REI has not registered areas");
        assertFalse(RecipeViewers.sidesFree(List.of(JEI), Map.of(JEI, new Fake(true, false))));
    }

    @Test
    void aViewerWithAnotherApiAnswersNo() {
        Viewer broken = new RecipeViewers.Guarded(new Viewer() {
            @Override
            public boolean searchShown() {
                throw new NoSuchMethodError();
            }

            @Override
            public boolean focusSearch() {
                throw new NoSuchMethodError();
            }

            @Override
            public boolean avoidsSideAreas() {
                throw new NoClassDefFoundError();
            }

            @Override
            public SearchUse searchUse() {
                throw new NoSuchMethodError();
            }
        });
        assertEquals(SearchKey.INVENTORY_SEARCH, RecipeViewers.pressSearchKey(List.of(REI), Map.of(REI, broken)));
        assertFalse(RecipeViewers.sidesFree(List.of(REI), Map.of(REI, broken)));
        assertEquals(SearchUse.UNAVAILABLE, broken.searchUse());
    }
}
