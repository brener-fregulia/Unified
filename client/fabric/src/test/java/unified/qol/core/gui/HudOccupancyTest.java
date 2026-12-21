package unified.qol.core.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class HudOccupancyTest {
    @AfterEach
    void clear() {
        HudOccupancy.clearForTests();
    }

    @Test
    void aBoxClearOfEveryAreaStays() {
        GuiRect box = new GuiRect(10, 60, 40, 11);
        assertEquals(box, HudOccupancy.below(box, List.of(new GuiRect(0, 0, 100, 40)), 2));
        assertEquals(box, HudOccupancy.below(box, List.of(), 2));
    }

    @Test
    void anOverlappingBoxMovesBelowTheArea() {
        GuiRect panel = new GuiRect(177, 4, 73, 37);
        GuiRect moved = HudOccupancy.below(new GuiRect(192, 33, 45, 11), List.of(panel), 2);
        assertEquals(new GuiRect(192, 43, 45, 11), moved);
        assertEquals(false, moved.intersects(panel));
    }

    @Test
    void stackedAreasAreClearedInOrder() {
        var areas = List.of(new GuiRect(0, 30, 100, 10), new GuiRect(0, 0, 100, 25));
        assertEquals(42, HudOccupancy.below(new GuiRect(10, 5, 20, 5), areas, 2).y());
    }

    @Test
    void ownAreaReleasedAndStaleAreasAreIgnored() {
        HudOccupancy.occupy("a", new GuiRect(0, 0, 10, 10));
        HudOccupancy.occupy("b", new GuiRect(5, 5, 10, 10));
        assertEquals(List.of(new GuiRect(5, 5, 10, 10)), HudOccupancy.others("a"));
        HudOccupancy.release("b");
        assertEquals(List.of(), HudOccupancy.others("a"));
        assertEquals(List.of(), HudOccupancy.others("x", System.nanoTime() + HudOccupancy.STALE_NANOS + 1));
    }
}
