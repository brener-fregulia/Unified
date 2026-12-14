package unified.qol.feature.inventorysort;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import unified.qol.feature.inventorysort.SortPlanner.Stack;

class SortPlannerTest {
    private static final Stack A = new Stack("a", 1, 0, 11, 16);
    private static final Stack B = new Stack("a", 1, 1, 3, 16);
    private static final Stack C = new Stack("c", 0, 2, 1, 1);

    @Test void fullInventoryAndLocks() {
        assertEquals(List.of(C, B, A), apply(List.of(A, B, C), new boolean[]{false,true,false}, true));
        assertEquals(List.of(A, B, C), apply(List.of(C, B, A), new boolean[3], false));
    }

    @Test void componentsAndLimits() {
        assertEquals(Arrays.asList(A.with(16), A.with(6), B, null),
                apply(Arrays.asList(null, A, A, B), new boolean[4], true));
        assertTrue(SortPlanner.plan(List.of(A,A), new boolean[2], false, true, (i,s)->true).isEmpty());
    }

    @Test void insufficientWorkspaceAndInvalidStates() {
        assertThrows(IllegalArgumentException.class, () -> A.with(17));
        assertThrows(IllegalArgumentException.class, () -> SortPlanner.plan(List.of(A,C),
                new boolean[2], true, true, (i,s)->i != 1 || s == C));
        assertThrows(IllegalArgumentException.class, () -> SortPlanner.plan(List.of(A,A),
                new boolean[2], true, true, (i,s)->s.count() < 16));
    }

    @Test void fullChestPermutationsKeepEveryIntermediateStateValid() {
        var random = new Random(13);
        for (int trial = 0; trial < 80; trial++) {
            var input = new ArrayList<Stack>();
            boolean[] locks = new boolean[54];
            for (int i = 0; i < locks.length; i++) {
                locks[i] = random.nextInt(5) == 0;
                input.add(switch (random.nextInt(3)) {
                    case 0 -> A.with(random.nextInt(16) + 1);
                    case 1 -> B.with(random.nextInt(16) + 1);
                    default -> C;
                });
            }
            var result = apply(input, locks, true);
            int last = -1;
            for (int i = 0; i < locks.length; i++) {
                if (locks[i]) {
                    assertEquals(input.get(i), result.get(i));
                    continue;
                }
                Stack stack = result.get(i);
                int rank = stack == null ? 3 : C.equals(stack) ? 0 : 1 + stack.identity();
                assertTrue(rank >= last);
                last = rank;
            }
        }
    }

    private List<Stack> apply(List<Stack> input, boolean[] locks, boolean category) {
        var slots = new ArrayList<>(input);
        var plan = SortPlanner.plan(input, locks, true, category, (i,s)->true);
        assertEquals(plan, SortPlanner.plan(input, locks, true, category, (i,s)->true));
        Stack cursor = null;
        for (var click : plan) {
            assertFalse(locks[click.slot()]);
            slots.set(click.slot(), click.after());
            cursor = click.cursor();
            for (int id = 0; id < 3; id++) {
                int key = id;
                assertEquals(total(input,key), total(slots,key)
                        + (cursor != null && cursor.identity() == key ? cursor.count() : 0));
            }
        }
        assertNull(cursor);
        return slots;
    }

    private int total(List<Stack> slots, int id) {
        return slots.stream().filter(s -> s != null && s.identity() == id).mapToInt(Stack::count).sum();
    }
}
