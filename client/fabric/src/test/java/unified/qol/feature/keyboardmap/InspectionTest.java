package unified.qol.feature.keyboardmap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.qol.feature.keyboardmap.Binding.Context;
import unified.qol.feature.keyboardmap.BindingFilter.Visibility;
import unified.qol.feature.keyboardmap.Inspection.Modifier;

class InspectionTest {
    private static final BindingOwner MOD = new BindingOwner("external", "Example");
    private static final InputId G = InputId.key(10);
    private static final InputId MOUSE = InputId.mouse(4);

    private static Binding action(BindingOwner owner, InputId input, Context context) {
        return new Binding("key.minecraft." + owner.id(), "Ação", "Tools", "G", input, null, owner, context);
    }

    @Test
    void ownershipNeedsUniqueEvidenceAndComposesWithCategoryAndSearch() {
        assertEquals(MOD, BindingOwner.unique(List.of(MOD)));
        assertEquals(BindingOwner.UNKNOWN, BindingOwner.unique(List.of()));
        assertEquals(BindingOwner.UNKNOWN, BindingOwner.unique(List.of(MOD, BindingOwner.UNIFIED)));
        var external = action(MOD, G, Context.UNKNOWN);
        var vanilla = action(BindingOwner.MINECRAFT, G, Context.GAME);
        var unified = action(BindingOwner.UNIFIED, null, Context.UNKNOWN);
        var unknown = action(BindingOwner.UNKNOWN, MOUSE, Context.UNKNOWN);
        var catalog = new BindingCatalog(List.of(external, vanilla, unified, unknown));
        var filter = new BindingFilter("acao", "Tools", Visibility.OVERLAPS, MOD);
        assertTrue(filter.matches(external, catalog));
        assertFalse(filter.matches(vanilla, catalog));
        assertFalse(new BindingFilter("missing", "Tools", Visibility.ALL, MOD).matches(external, catalog));
        assertFalse(new BindingFilter("acao", "Other", Visibility.ALL, MOD).matches(external, catalog));
        assertTrue(new BindingFilter("", null, Visibility.UNBOUND, BindingOwner.UNIFIED).matches(unified, catalog));
        assertTrue(new BindingFilter("", null, Visibility.ASSIGNED, BindingOwner.UNKNOWN).matches(unknown, catalog));
        assertTrue(catalog.potentialConflict(G));
        assertTrue(BindingFilter.all().matches(unified, catalog));
    }

    @Test
    void freeUsesGlobalOccupancyAfterRemap() {
        var free = new BindingFilter("key:g", "Tools", Visibility.FREE, BindingOwner.UNIFIED);
        var old = new BindingCatalog(List.of(action(MOD, G, Context.GAME)));
        assertFalse(free.matchesFree(G, "G", old));
        var moved = new BindingCatalog(List.of(action(MOD, MOUSE, Context.GAME)));
        assertTrue(free.matchesFree(G, "G", moved));
        assertFalse(free.matchesFree(MOUSE, "G", moved));
        assertFalse(free.matchesFree(InputId.key(7), "D", moved));
        assertFalse(free.matches(moved.bindings().getFirst(), moved));
    }

    @Test
    void disjointContextsAreStillAnOverlap() {
        var catalog = new BindingCatalog(List.of(action(MOD, G, Context.SCREEN),
                action(BindingOwner.MINECRAFT, G, Context.GAME)));
        assertEquals(InputState.OVERLAP, catalog.state(G));
        assertFalse(catalog.potentialConflict(G));
    }

    @Test
    void inspectionDoesNotConsumeOrRewriteBaseActions() {
        var view = new Inspection();
        var action = action(MOD, G, Context.UNKNOWN);
        var catalog = new BindingCatalog(List.of(action));
        var assigned = new BindingFilter("", null, Visibility.ASSIGNED);
        for (Modifier modifier : Modifier.values()) {
            view.toggle(modifier);
            assertTrue(view.selected(modifier));
            assertTrue(assigned.matches(action, catalog));
            assertEquals(List.of(action), catalog.on(G));
            view.toggle(modifier);
            assertFalse(view.active());
        }
        view.toggle(Modifier.CTRL);
        view.toggle(Modifier.SHIFT);
        assertEquals("quick_move", view.mouseGesture(InputId.mouse(1)));
        view.toggle(Modifier.ALT);
        assertEquals("quick_insert", view.mouseGesture(InputId.mouse(1)));
        view.toggle(Modifier.ALT);
        view.toggle(Modifier.SHIFT);
        view.toggle(Modifier.ALT);
        assertEquals("quick_transfer", view.mouseGesture(InputId.mouse(3)));
        var f = InputId.key(9);
        assertTrue(view.focusSearch(f, 9, false));
        assertFalse(view.focusSearch(f, 9, true));
        assertFalse(view.focusSearch(InputId.mouse(9), 9, false));
        view.toggle(Modifier.SUPER);
        assertTrue(view.focusSearch(f, 9, true));
        view.clear();
        assertFalse(view.active());
        assertFalse(view.focusSearch(f, 9, false));
    }
}
