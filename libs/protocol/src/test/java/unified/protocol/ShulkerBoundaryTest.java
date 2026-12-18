package unified.protocol;

import static org.junit.jupiter.api.Assertions.*;
import static unified.protocol.ShulkerPlannerTest.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerPlanner;

/** SA3 counterexamples. Each cell holds one authoritative reference (the whole inner list for the box).
 * This isolates storage assumptions from Minecraft and does not qualify a runtime adapter. */
class ShulkerBoundaryTest {
    private final ShulkerPlanner<S> planner = new ShulkerPlanner<>(ITEMS);

    private record Move(List<List<S>> before, List<List<S>> after) {
        static List<S> contents(List<List<S>> state) {
            return state.stream().flatMap(List::stream).toList();
        }
    }

    private Move move(ShulkerOp op) {
        var box = boxWith(0, named(8));
        var cursor = switch (op) {
            case SWAP -> stone(4);
            case INSERT -> named(4);
            default -> S.EMPTY;
        };
        var plan = switch (op) {
            case QUICK_MOVE_IN -> planner.quickMoveIn(box, cursor, 1, named(4));
            case SWAP_PLAYER -> planner.swapPlayer(box, cursor, 0, new Dest(1, stone(4), 64));
            case QUICK_MOVE_OUT -> planner.quickMoveOut(box, cursor, 0,
                    List.of(new Dest(1, named(62), 64), new Dest(2, S.EMPTY, 64)));
            default -> planner.cursorOp(op, box, cursor, 0, ShulkerAmount.ALL);
        };
        assertTrue(plan.ok());
        if (op == ShulkerOp.QUICK_MOVE_OUT) assertEquals(2, plan.parent().size());
        List<List<S>> before = new ArrayList<>(), after = new ArrayList<>();
        before.add(box);
        after.add(plan.inner());
        for (var change : plan.parent()) {
            before.add(List.of(change.before()));
            after.add(List.of(change.after()));
        }
        before.add(List.of(cursor));
        after.add(List.of(plan.cursor()));
        assertTrue(planner.conserves(Move.contents(before), Move.contents(after)));
        return new Move(before, after);
    }

    private enum Failure { BEFORE, AFTER, PERMANENT, RESTORE, WRONG_VALUE }

    private static final class Storage {
        final List<List<S>> cells;
        final int target;
        final Failure failure;

        Storage(Move move, int target, Failure failure) {
            cells = new ArrayList<>(move.before());
            this.target = target;
            this.failure = failure;
        }

        void set(int index, List<S> value, boolean restoring) {
            if (index == target) {
                if (failure == Failure.PERMANENT || (restoring && failure == Failure.RESTORE)
                        || (!restoring && failure == Failure.BEFORE)) throw new IllegalStateException();
                if (!restoring && failure == Failure.WRONG_VALUE) value = List.of(sword());
            }
            cells.set(index, value);
            if (index == target && !restoring && failure == Failure.AFTER) throw new IllegalStateException();
        }
    }

    @Test
    void setterOnlyRecoveryCannotGuaranteeConservation() {
        for (var op : ShulkerOp.values()) {
            Move move = move(op);
            for (int i = 0; i < move.before().size(); i++) {
                for (Failure failure : Failure.values()) {
                    Storage storage = new Storage(move, i, failure);
                    try {
                        for (int j = 0; j < storage.cells.size(); j++) storage.set(j, move.after().get(j), false);
                        if (failure == Failure.RESTORE) throw new IllegalStateException("abort after final write");
                        assertNotEquals(move.after(), storage.cells);
                    } catch (IllegalStateException abort) {
                        assertNotEquals(Failure.WRONG_VALUE, failure);
                    }
                    for (int pass = 0; pass < 2; pass++) {
                        for (int j = 0; j < storage.cells.size(); j++) {
                            try {
                                storage.set(j, move.before().get(j), true);
                            } catch (IllegalStateException rejected) {
                                assertEquals(i, j);
                            }
                        }
                    }
                    boolean stranded = failure == Failure.RESTORE && !move.before().get(i).equals(move.after().get(i));
                    assertEquals(!stranded, planner.conserves(Move.contents(move.before()), Move.contents(storage.cells)),
                            op + " cell " + i + " " + failure);
                    if (!stranded) assertEquals(move.before(), storage.cells);
                }
            }
        }
    }

    @Test
    void compensatingAfterAReentrantNotificationCanDuplicateItems() {
        var move = move(ShulkerOp.EXTRACT);
        Storage storage = new Storage(move, -1, Failure.BEFORE);
        for (int j = 0; j < storage.cells.size(); j++) storage.set(j, move.after().get(j), false);
        List<S> transferred = new ArrayList<>();
        Runnable listener = () -> {
            assertEquals(move.after(), storage.cells);
            transferred.addAll(storage.cells.getLast());
            storage.cells.set(storage.cells.size() - 1, List.of(S.EMPTY));
            throw new IllegalStateException("notification failed after moving the cursor elsewhere");
        };
        assertThrows(IllegalStateException.class, listener::run);
        List<S> actual = new ArrayList<>(Move.contents(storage.cells));
        actual.addAll(transferred);
        assertTrue(planner.conserves(Move.contents(move.before()), actual));
        for (int j = 0; j < storage.cells.size(); j++) storage.set(j, move.before().get(j), true);
        actual = new ArrayList<>(Move.contents(storage.cells));
        actual.addAll(transferred);
        assertFalse(planner.conserves(Move.contents(move.before()), actual));
    }

    @Test
    void aliasCanPassLogicalAccountingButLosePhysicalItems() {
        var move = move(ShulkerOp.QUICK_MOVE_OUT);
        // Two logical destinations both point at the same stack with room for two.
        var plan = planner.quickMoveOut(move.before().getFirst(), S.EMPTY, 0,
                List.of(new Dest(1, named(62), 64), new Dest(2, named(62), 64)));
        assertEquals(2, plan.parent().size());
        assertTrue(planner.conserves(List.of(named(8), named(62), named(62)),
                List.of(plan.inner().getFirst(), plan.parent().getFirst().after(), plan.parent().getLast().after())));
        assertFalse(planner.conserves(List.of(named(8), named(62)),
                List.of(plan.inner().getFirst(), plan.parent().getLast().after())));
    }

    /**
     * SA3.5 drop qualification (Q-SA34-2), the blocker deferred to SA5. A drop has two effects that no single store
     * can publish together: the cell's removal (an array store, reversible until a callback runs) and an item entity
     * in the world. Vanilla's {@code LivingEntity.drop} (26.3, 26.4) calls {@code Level.addFreshEntity} and ignores its
     * boolean, and entity-load listeners run inside that call, where they may discard, move or copy the entity. So:
     * removal first loses the items when the spawn is refused or the entity is discarded, unless the removal is undone
     * after listeners observed the world (compensation, not approved); spawn first duplicates them when the removal
     * then fails, unless the entity is discarded after listeners observed it (compensation again). Every outcome below
     * either conserves only through compensation after observation, or does not conserve.
     */
    @Test
    void dropHasNoTransactionBoundaryWithoutCompensation() {
        enum Spawn { ADDED, REFUSED_SILENTLY, DISCARDED_BY_LISTENER, COPIED_BY_LISTENER }
        for (boolean removeFirst : new boolean[] {true, false}) {
            boolean broken = false;
            for (Spawn spawn : Spawn.values()) {
                for (boolean removalFails : new boolean[] {false, true}) {
                    int inBox = 8;
                    int inWorld = 0;
                    boolean listenersRan = false;
                    for (int step = 0; step < 2; step++) {
                        if ((step == 0) == removeFirst) {
                            if (!removalFails) inBox = 0; // a failed removal leaves the cell as it was
                        } else {
                            listenersRan = true; // inside addFreshEntity, before the server sees any result
                            inWorld = switch (spawn) {
                                case ADDED -> 8;
                                case REFUSED_SILENTLY, DISCARDED_BY_LISTENER -> 0;
                                case COPIED_BY_LISTENER -> 16;
                            };
                        }
                    }
                    if (inBox + inWorld != 8) {
                        broken = true;
                        // The only repair (undo the removal, or discard the entity) would come after the listeners
                        // observed the world: compensation, which SA3.5 may not use.
                        assertTrue(listenersRan, removeFirst + " " + spawn + " " + removalFails);
                    }
                }
            }
            assertTrue(broken, "each order has a single failure that breaks conservation");
        }
        // The server cannot tell ADDED from the other outcomes before listeners ran: drop stays refused (SA5).
    }
}
