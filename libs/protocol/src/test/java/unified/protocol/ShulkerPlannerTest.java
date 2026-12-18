package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerDetail;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerPlanner;
import unified.protocol.shulker.ShulkerPlanner.Plan;

/** SA2 platform-neutral planner (shulker-access-v1.md §6): every operation, limits, nesting, no-ops, conservation. */
class ShulkerPlannerTest {
    /** A fake stack: item, components (one string stands for the full component map), count. */
    record S(String item, String components, int count, int max) {
        static final S EMPTY = new S("air", "", 0, 64);
    }

    static final ShulkerPlanner.Items<S> ITEMS = new ShulkerPlanner.Items<>() {
        public S empty() {
            return S.EMPTY;
        }

        public boolean isEmpty(S s) {
            return s.count() <= 0 || s.item().equals("air");
        }

        public int count(S s) {
            return s.count();
        }

        public int maxStackSize(S s) {
            return s.max();
        }

        public boolean same(S a, S b) {
            return a.item().equals(b.item()) && a.components().equals(b.components());
        }

        public S withCount(S s, int n) {
            return n <= 0 ? S.EMPTY : new S(s.item(), s.components(), n, s.max());
        }

        public boolean mayEnterBox(S s) {
            return !s.item().endsWith("shulker_box");
        }
    };

    final ShulkerPlanner<S> planner = new ShulkerPlanner<>(ITEMS);

    static S stone(int n) {
        return new S("stone", "", n, 64);
    }

    static S named(int n) {
        return new S("stone", "{custom_name:'A'}", n, 64);
    }

    static S sword() {
        return new S("diamond_sword", "{damage:5,enchantments:{sharpness:5}}", 1, 1);
    }

    static S box() {
        return new S("red_shulker_box", "{container:[...]}", 1, 1);
    }

    static List<S> boxWith(Object... slotAndStack) {
        List<S> b = new ArrayList<>(Collections.nCopies(27, S.EMPTY));
        for (int i = 0; i < slotAndStack.length; i += 2) {
            b.set((Integer) slotAndStack[i], (S) slotAndStack[i + 1]);
        }
        return b;
    }

    private void conserved(List<S> box, S cursor, Plan<S> plan, List<S> parentBefore, List<S> parentAfter) {
        List<S> before = new ArrayList<>(box);
        before.add(cursor);
        before.addAll(parentBefore);
        List<S> after = new ArrayList<>(plan.inner());
        after.add(plan.cursor());
        after.addAll(parentAfter);
        assertTrue(planner.conserves(before, after), "conservation");
        assertTrue(planner.withinLimits(plan), "limits");
    }

    @Test
    void extractAllAndHalf() {
        List<S> b = boxWith(4, stone(33));
        Plan<S> all = planner.cursorOp(ShulkerOp.EXTRACT, b, S.EMPTY, 4, ShulkerAmount.ALL);
        assertTrue(all.ok());
        assertEquals(stone(33), all.cursor());
        assertEquals(S.EMPTY, all.inner().get(4));
        conserved(b, S.EMPTY, all, List.of(), List.of());
        Plan<S> half = planner.cursorOp(ShulkerOp.EXTRACT, b, S.EMPTY, 4, ShulkerAmount.HALF);
        assertEquals(stone(17), half.cursor());
        assertEquals(stone(16), half.inner().get(4));
        conserved(b, S.EMPTY, half, List.of(), List.of());
    }

    @Test
    void extractMergesIntoAnEqualCursorUpToItsLimit() {
        List<S> b = boxWith(0, stone(40));
        Plan<S> p = planner.cursorOp(ShulkerOp.EXTRACT, b, stone(30), 0, ShulkerAmount.ALL);
        assertEquals(stone(64), p.cursor());
        assertEquals(stone(6), p.inner().get(0));
        conserved(b, stone(30), p, List.of(), List.of());
        assertEquals(ShulkerDetail.FULL,
                planner.cursorOp(ShulkerOp.EXTRACT, b, stone(64), 0, ShulkerAmount.ALL).detail());
        // Same item, different components: never merged.
        assertEquals(ShulkerDetail.OP,
                planner.cursorOp(ShulkerOp.EXTRACT, b, named(1), 0, ShulkerAmount.ALL).detail());
    }

    @Test
    void extractKeepsFullComponents() {
        List<S> b = boxWith(26, sword());
        Plan<S> p = planner.cursorOp(ShulkerOp.EXTRACT, b, S.EMPTY, 26, ShulkerAmount.ALL);
        assertEquals(sword(), p.cursor());
    }

    @Test
    void insertIntoSlotAndAuto() {
        List<S> b = boxWith(0, stone(60), 2, named(5));
        Plan<S> one = planner.cursorOp(ShulkerOp.INSERT, b, stone(10), 1, ShulkerAmount.ONE);
        assertEquals(stone(1), one.inner().get(1));
        assertEquals(stone(9), one.cursor());
        conserved(b, stone(10), one, List.of(), List.of());
        Plan<S> auto = planner.cursorOp(ShulkerOp.INSERT, b, stone(10), ShulkerAccessLimits.AUTO_SLOT,
                ShulkerAmount.ALL);
        assertEquals(stone(64), auto.inner().get(0)); // merged first
        assertEquals(stone(6), auto.inner().get(1)); // then the first empty slot
        assertEquals(named(5), auto.inner().get(2)); // different components untouched
        assertEquals(S.EMPTY, auto.cursor());
        conserved(b, stone(10), auto, List.of(), List.of());
        assertEquals(ShulkerDetail.OP, planner.cursorOp(ShulkerOp.INSERT, b, stone(1), 2, ShulkerAmount.ALL).detail());
    }

    @Test
    void neverNestsABox() {
        List<S> b = boxWith();
        for (ShulkerOp op : List.of(ShulkerOp.INSERT, ShulkerOp.SWAP)) {
            List<S> withItem = boxWith(3, stone(1));
            assertEquals(ShulkerDetail.NOT_ALLOWED,
                    planner.cursorOp(op, op == ShulkerOp.SWAP ? withItem : b, box(), 3, ShulkerAmount.ALL).detail());
        }
        assertEquals(ShulkerDetail.NOT_ALLOWED, planner.quickMoveIn(b, S.EMPTY, 5, box()).detail());
    }

    @Test
    void swapExchangesDifferentStacks() {
        List<S> b = boxWith(7, sword());
        Plan<S> p = planner.cursorOp(ShulkerOp.SWAP, b, stone(20), 7, ShulkerAmount.ALL);
        assertEquals(stone(20), p.inner().get(7));
        assertEquals(sword(), p.cursor());
        conserved(b, stone(20), p, List.of(), List.of());
        assertEquals(ShulkerDetail.OP, planner.cursorOp(ShulkerOp.SWAP, boxWith(7, stone(2)), stone(3), 7,
                ShulkerAmount.ALL).detail());
        assertEquals(ShulkerDetail.NOTHING, planner.cursorOp(ShulkerOp.SWAP, boxWith(), stone(3), 7,
                ShulkerAmount.ALL).detail());
    }

    @Test
    void noOperationIsANoOp() {
        assertEquals(ShulkerDetail.NOTHING,
                planner.cursorOp(ShulkerOp.EXTRACT, boxWith(), S.EMPTY, 0, ShulkerAmount.ALL).detail());
        assertEquals(ShulkerDetail.NOTHING,
                planner.cursorOp(ShulkerOp.INSERT, boxWith(), S.EMPTY, 0, ShulkerAmount.ALL).detail());
        List<S> full = new ArrayList<>(Collections.nCopies(27, stone(64)));
        assertEquals(ShulkerDetail.FULL, planner.cursorOp(ShulkerOp.INSERT, full, stone(1),
                ShulkerAccessLimits.AUTO_SLOT, ShulkerAmount.ALL).detail());
        assertEquals(ShulkerDetail.FULL, planner.quickMoveIn(full, S.EMPTY, 3, stone(5)).detail());
    }

    record Dest(int index, S stack, int max) implements ShulkerPlanner.Destination<S> {
        public int limit(S s) {
            return max;
        }

        public boolean accepts(S s) {
            return true;
        }
    }

    @Test
    void quickMoveOutMergesThenFillsAndAllowsPartial() {
        List<S> b = boxWith(1, stone(100 > 64 ? 64 : 0));
        List<Dest> dest = List.of(new Dest(30, S.EMPTY, 99), new Dest(31, stone(60), 99), new Dest(32, S.EMPTY, 99));
        Plan<S> p = planner.quickMoveOut(b, S.EMPTY, 1, dest);
        assertTrue(p.ok());
        assertEquals(31, p.parent().get(0).index());
        assertEquals(stone(64), p.parent().get(0).after());
        assertEquals(30, p.parent().get(1).index());
        assertEquals(stone(60), p.parent().get(1).after());
        assertEquals(S.EMPTY, p.inner().get(1));
        conserved(b, S.EMPTY, p, List.of(S.EMPTY, stone(60)), p.parent().stream().map(c -> c.after()).toList());
        Plan<S> partial = planner.quickMoveOut(b, S.EMPTY, 1, List.of(new Dest(31, stone(60), 99)));
        assertEquals(stone(60), partial.inner().get(1));
        assertEquals(ShulkerDetail.FULL,
                planner.quickMoveOut(b, S.EMPTY, 1, List.of(new Dest(31, stone(64), 99))).detail());
    }

    @Test
    void quickMoveInMovesTheParentStack() {
        List<S> b = boxWith(0, stone(63));
        Plan<S> p = planner.quickMoveIn(b, S.EMPTY, 40, stone(10));
        assertEquals(stone(64), p.inner().get(0));
        assertEquals(stone(9), p.inner().get(1));
        assertEquals(S.EMPTY, p.parent().get(0).after());
        conserved(b, S.EMPTY, p, List.of(stone(10)), List.of(S.EMPTY));
    }

    @Test
    void conservationNoticesDuplicationLossAndComponentChanges() {
        assertFalse(planner.conserves(List.of(stone(5)), List.of(stone(6))));
        assertFalse(planner.conserves(List.of(stone(5)), List.of(stone(4))));
        assertFalse(planner.conserves(List.of(stone(5)), List.of(named(5))));
        assertTrue(planner.conserves(List.of(stone(5), named(1)), List.of(named(1), stone(2), stone(3))));
    }

    @Test
    void limitsRefuseOversizedStacks() {
        Plan<S> bad = new Plan<>(0, boxWith(0, new S("stone", "", 100, 99)), S.EMPTY, List.of());
        assertFalse(planner.withinLimits(bad));
        assertFalse(planner.withinLimits(new Plan<>(0, boxWith(0, box()), S.EMPTY, List.of())));
    }

    /**
     * SA-AC-14: seeded random sequences of every operation over random boxes, cursors and parent slots. Every accepted
     * plan conserves the item multiset and stays within limits, every refusal changes nothing, and a box never enters
     * a box.
     */
    @Test
    void randomSequencesConserveAndRespectLimits() {
        Random random = new Random(0x5A2L);
        S[] kinds = {stone(1), named(1), sword(), box(), new S("stick", "", 1, 99), new S("ender_pearl", "", 1, 16)};
        int accepted = 0;
        for (int run = 0; run < 400; run++) {
            List<S> box = new ArrayList<>(Collections.nCopies(27, S.EMPTY));
            for (int i = 0; i < 27; i++) {
                if (random.nextInt(3) == 0) {
                    S k = kinds[random.nextInt(kinds.length)];
                    if (ITEMS.mayEnterBox(k)) {
                        box.set(i, ITEMS.withCount(k, 1 + random.nextInt(Math.min(k.max(), 99))));
                    }
                }
            }
            List<S> parent = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                S k = kinds[random.nextInt(kinds.length)];
                parent.add(random.nextBoolean() ? S.EMPTY : ITEMS.withCount(k, 1 + random.nextInt(k.max())));
            }
            S cursor = S.EMPTY;
            for (int step = 0; step < 20; step++) {
                ShulkerOp op = ShulkerOp.values()[random.nextInt(ShulkerOp.values().length)];
                int inner = random.nextInt(27);
                Plan<S> plan;
                List<S> parentBefore;
                List<Integer> touched = new ArrayList<>();
                switch (op) {
                    case QUICK_MOVE_OUT -> {
                        List<Dest> dest = new ArrayList<>();
                        for (int i = parent.size() - 1; i >= 0; i--) {
                            dest.add(new Dest(i, parent.get(i), 99));
                        }
                        plan = planner.quickMoveOut(box, cursor, inner, dest);
                        parentBefore = new ArrayList<>(parent);
                        for (int i = 0; i < parent.size(); i++) {
                            touched.add(i);
                        }
                    }
                    case QUICK_MOVE_IN -> {
                        int from = random.nextInt(parent.size());
                        plan = planner.quickMoveIn(box, cursor, from, parent.get(from));
                        parentBefore = new ArrayList<>(List.of(parent.get(from)));
                        touched.add(from);
                    }
                    default -> {
                        ShulkerAmount amount = op == ShulkerOp.EXTRACT
                                ? (random.nextBoolean() ? ShulkerAmount.ALL : ShulkerAmount.HALF)
                                : op == ShulkerOp.INSERT
                                        ? (random.nextBoolean() ? ShulkerAmount.ALL : ShulkerAmount.ONE)
                                        : ShulkerAmount.ALL;
                        int slot = op == ShulkerOp.INSERT && random.nextInt(4) == 0 ? ShulkerAccessLimits.AUTO_SLOT
                                : inner;
                        plan = planner.cursorOp(op, box, cursor, slot, amount);
                        parentBefore = List.of();
                    }
                }
                if (!plan.ok()) {
                    continue;
                }
                accepted++;
                List<S> parentAfter = new ArrayList<>(parentBefore);
                for (ShulkerPlanner.ParentChange<S> c : plan.parent()) {
                    int at = touched.indexOf(c.index());
                    assertTrue(at >= 0, "a plan touched an unoffered parent slot");
                    assertEquals(parentBefore.get(at), c.before(), "parent before-state");
                    parentAfter.set(at, c.after());
                }
                conserved(box, cursor, plan, parentBefore, parentAfter);
                assertTrue(plan.inner().stream().allMatch(ITEMS::mayEnterBox), "a box entered a box");
                box = new ArrayList<>(plan.inner());
                cursor = plan.cursor();
                for (int i = 0; i < touched.size(); i++) {
                    parent.set(touched.get(i), parentAfter.get(i));
                }
            }
        }
        assertTrue(accepted > 1000, "too few accepted plans to mean anything: " + accepted);
    }

    // ---- SA3.4 single-item transfers (Q-SA33-1) ----

    /** A player slot that refuses everything (an armor-like restriction). */
    record Refusing(int index, S stack) implements ShulkerPlanner.Destination<S> {
        public int limit(S s) {
            return 64;
        }

        public boolean accepts(S s) {
            return false;
        }
    }

    @Test
    void transferOneOutMovesExactlyOneAndKeepsComponents() {
        List<S> b = boxWith(4, named(5));
        Plan<S> p = planner.transferOne(b, S.EMPTY, 4, true, new Dest(40, S.EMPTY, 64));
        assertTrue(p.ok());
        assertEquals(named(4), p.inner().get(4));
        assertEquals(named(1), p.parent().getFirst().after());
        assertEquals(S.EMPTY, p.cursor());
        p = planner.transferOne(b, S.EMPTY, 4, true, new Dest(40, named(63), 64));
        assertEquals(named(64), p.parent().getFirst().after(), "merges into an equal stack with room");
        List<S> before = new ArrayList<>(b);
        before.add(named(63));
        List<S> after = new ArrayList<>(p.inner());
        after.add(p.parent().getFirst().after());
        assertTrue(planner.conserves(before, after));
        p = planner.transferOne(boxWith(4, sword()), S.EMPTY, 4, true, new Dest(40, S.EMPTY, 64));
        assertTrue(p.ok() && p.inner().get(4).equals(S.EMPTY) && p.parent().getFirst().after().equals(sword()),
                "a non-stackable item moves whole, components kept");
    }

    @Test
    void transferOneOutRefusesFullDifferentRefusingAndEmpty() {
        List<S> b = boxWith(4, stone(5));
        assertEquals(ShulkerDetail.FULL, planner.transferOne(b, S.EMPTY, 4, true, new Dest(40, stone(64), 64)).detail());
        assertEquals(ShulkerDetail.FULL, planner.transferOne(b, S.EMPTY, 4, true, new Dest(40, stone(16), 16)).detail(),
                "the slot's own limit");
        assertEquals(ShulkerDetail.SLOT, planner.transferOne(b, S.EMPTY, 4, true, new Dest(40, named(1), 64)).detail(),
                "different components are a different item");
        assertEquals(ShulkerDetail.SLOT, planner.transferOne(b, S.EMPTY, 4, true, new Refusing(40, S.EMPTY)).detail());
        assertEquals(ShulkerDetail.NOTHING, planner.transferOne(b, S.EMPTY, 5, true, new Dest(40, S.EMPTY, 64)).detail());
        assertEquals(ShulkerDetail.SLOT, planner.transferOne(b, S.EMPTY, ShulkerAccessLimits.AUTO_SLOT, true,
                new Dest(40, S.EMPTY, 64)).detail(), "out names its source cell");
        assertEquals(ShulkerDetail.SLOT, planner.transferOne(b, S.EMPTY, 4, true, null).detail());
    }

    @Test
    void transferOneInFillsTheNamedOrFirstFittingCell() {
        List<S> b = boxWith(2, stone(10), 7, named(1));
        Plan<S> p = planner.transferOne(b, S.EMPTY, 9, false, new Dest(40, stone(3), 64));
        assertTrue(p.ok());
        assertEquals(stone(1), p.inner().get(9));
        assertEquals(stone(2), p.parent().getFirst().after());
        p = planner.transferOne(b, S.EMPTY, ShulkerAccessLimits.AUTO_SLOT, false, new Dest(40, stone(3), 64));
        assertEquals(stone(11), p.inner().get(2), "auto: the equal stack first");
        p = planner.transferOne(boxWith(), S.EMPTY, ShulkerAccessLimits.AUTO_SLOT, false, new Dest(40, stone(1), 64));
        assertEquals(stone(1), p.inner().getFirst());
        assertEquals(S.EMPTY, p.parent().getFirst().after(), "the last item leaves the player slot empty");
        assertEquals(ShulkerDetail.SLOT, planner.transferOne(b, S.EMPTY, 7, false, new Dest(40, stone(3), 64)).detail());
        assertEquals(ShulkerDetail.FULL, planner.transferOne(boxWith(0, stone(64)), S.EMPTY, 0, false,
                new Dest(40, stone(3), 64)).detail());
        assertEquals(ShulkerDetail.NOT_ALLOWED, planner.transferOne(b, S.EMPTY, 9, false,
                new Dest(40, box(), 64)).detail());
        assertEquals(ShulkerDetail.NOTHING, planner.transferOne(b, S.EMPTY, 9, false, new Dest(40, S.EMPTY, 64)).detail());
        List<S> full = new ArrayList<>(Collections.nCopies(27, stone(64)));
        assertEquals(ShulkerDetail.FULL, planner.transferOne(full, S.EMPTY, ShulkerAccessLimits.AUTO_SLOT, false,
                new Dest(40, stone(3), 64)).detail());
    }

    @Test
    void transferOneConservesUnderRandomStates() {
        Random random = new Random(34);
        S[] kinds = {stone(1), named(1), new S("dirt", "", 1, 64), new S("pearl", "", 1, 16), sword()};
        int accepted = 0;
        for (int round = 0; round < 5000; round++) {
            List<S> b = new ArrayList<>(Collections.nCopies(27, S.EMPTY));
            for (int i = 0; i < 27; i++) {
                if (random.nextInt(3) == 0) {
                    S k = kinds[random.nextInt(kinds.length)];
                    b.set(i, ITEMS.withCount(k, 1 + random.nextInt(k.max())));
                }
            }
            S k = kinds[random.nextInt(kinds.length)];
            S player = random.nextInt(4) == 0 ? S.EMPTY : ITEMS.withCount(k, 1 + random.nextInt(k.max()));
            boolean out = random.nextBoolean();
            int inner = random.nextInt(5) == 0 ? ShulkerAccessLimits.AUTO_SLOT : random.nextInt(27);
            Plan<S> p = planner.transferOne(b, S.EMPTY, inner, out, new Dest(40, player, 64));
            if (!p.ok()) {
                continue;
            }
            accepted++;
            List<S> before = new ArrayList<>(b);
            before.add(player);
            List<S> after = new ArrayList<>(p.inner());
            after.add(p.parent().getFirst().after());
            assertTrue(planner.conserves(before, after));
            assertTrue(planner.withinLimits(p));
            int moved = 0;
            for (int i = 0; i < 27; i++) {
                moved += Math.abs(ITEMS.count(p.inner().get(i)) - ITEMS.count(b.get(i)));
            }
            assertEquals(1, moved, "exactly one item crosses");
        }
        assertTrue(accepted > 500, "too few accepted plans: " + accepted);
    }

    // ---- SA3.5: hotbar and offhand swaps, atomic even split (Q-SA34-2) ----

    /** A player slot that refuses some items (an offhand never does; a real slot's mayPlace may). */
    record Picky(int index, S stack, int max, String refuses) implements ShulkerPlanner.Destination<S> {
        public int limit(S s) {
            return max;
        }

        public boolean accepts(S s) {
            return !s.item().equals(refuses);
        }
    }

    @Test
    void swapPlayerExchangesWholeStacksWithComponents() {
        List<S> b = boxWith(3, named(10));
        Plan<S> p = planner.swapPlayer(b, S.EMPTY, 3, new Dest(36, sword(), 64));
        assertTrue(p.ok());
        assertEquals(sword(), p.inner().get(3));
        assertEquals(named(10), p.parent().getFirst().after());
        assertEquals(sword(), p.parent().getFirst().before());
        assertEquals(S.EMPTY, p.cursor());
        conserved(b, S.EMPTY, p, List.of(sword()), List.of(named(10)));
        // Empty on either side moves one stack; the cursor is never touched.
        Plan<S> out = planner.swapPlayer(b, stone(2), 3, new Dest(36, S.EMPTY, 64));
        assertTrue(out.ok());
        assertEquals(S.EMPTY, out.inner().get(3));
        assertEquals(stone(2), out.cursor());
        Plan<S> in = planner.swapPlayer(boxWith(), S.EMPTY, 0, new Dest(36, stone(7), 64));
        assertTrue(in.ok());
        assertEquals(stone(7), in.inner().get(0));
        assertEquals(S.EMPTY, in.parent().getFirst().after());
    }

    @Test
    void swapPlayerRefusesInsteadOfSplittingOrDropping() {
        assertEquals(ShulkerDetail.NOTHING, planner.swapPlayer(boxWith(), S.EMPTY, 0, new Dest(36, S.EMPTY, 64)).detail());
        assertEquals(ShulkerDetail.NOTHING,
                planner.swapPlayer(boxWith(0, stone(5)), S.EMPTY, 0, new Dest(36, stone(5), 64)).detail());
        assertEquals(ShulkerDetail.NOT_ALLOWED,
                planner.swapPlayer(boxWith(0, stone(5)), S.EMPTY, 0, new Dest(36, box(), 64)).detail());
        // A box stack over the player slot's limit: vanilla would leave the rest behind; refused.
        assertEquals(ShulkerDetail.FULL,
                planner.swapPlayer(boxWith(0, stone(64)), S.EMPTY, 0, new Dest(36, S.EMPTY, 16)).detail());
        // A player stack over the inner limit (an oversized stack): never split into the box.
        assertEquals(ShulkerDetail.FULL, planner.swapPlayer(boxWith(), S.EMPTY, 0,
                new Dest(36, new S("stone", "", 120, 99), 99)).detail());
        assertEquals(ShulkerDetail.SLOT,
                planner.swapPlayer(boxWith(0, sword()), S.EMPTY, 0, new Picky(36, S.EMPTY, 64, "diamond_sword"))
                        .detail());
        assertEquals(ShulkerDetail.SLOT, planner.swapPlayer(boxWith(), S.EMPTY, 27, new Dest(36, stone(1), 64)).detail());
        assertEquals(ShulkerDetail.SLOT, planner.swapPlayer(boxWith(), S.EMPTY, 0, null).detail());
        // Same item, different counts: a real exchange, as vanilla does.
        Plan<S> p = planner.swapPlayer(boxWith(0, stone(5)), S.EMPTY, 0, new Dest(36, stone(9), 64));
        assertTrue(p.ok());
        assertEquals(stone(9), p.inner().get(0));
        assertEquals(stone(5), p.parent().getFirst().after());
    }

    @Test
    void spreadMatchesVanillaEvenSplit() {
        // 64 over a cell, an equal stack and two player slots: 16 each, nothing left.
        List<S> b = boxWith(0, stone(10));
        Plan<S> p = planner.spread(b, stone(64), List.of(0, 5),
                List.of(new Dest(40, S.EMPTY, 99), new Dest(41, stone(60), 99)));
        assertTrue(p.ok());
        assertEquals(stone(26), p.inner().get(0));
        assertEquals(stone(16), p.inner().get(5));
        assertEquals(stone(16), p.parent().get(0).after());
        // 60 + 16 = 76 is over the item's 64: vanilla caps at 64 and keeps the rest on the cursor.
        assertEquals(stone(64), p.parent().get(1).after());
        assertEquals(stone(64 - 16 - 16 - 16 - 4), p.cursor());
        conserved(b, stone(64), p, List.of(S.EMPTY, stone(60)), List.of(stone(16), stone(64)));
        // Rounding down: 7 over 3 slots puts 2 in each and leaves 1.
        Plan<S> r = planner.spread(boxWith(), named(7), List.of(1, 2, 3), List.of());
        assertTrue(r.ok());
        assertEquals(named(2), r.inner().get(3));
        assertEquals(named(1), r.cursor());
        // A full destination still counts as a slot of the split (vanilla's set size), and receives nothing.
        Plan<S> f = planner.spread(boxWith(0, stone(64)), stone(4), List.of(0, 1), List.of());
        assertTrue(f.ok());
        assertEquals(stone(64), f.inner().get(0));
        assertEquals(stone(2), f.inner().get(1));
        assertEquals(stone(2), f.cursor());
    }

    @Test
    void spreadRefusesAnythingVanillaWouldNotSplitAllOrNothing() {
        assertEquals(ShulkerDetail.NOTHING, planner.spread(boxWith(), S.EMPTY, List.of(0, 1), List.of()).detail());
        assertEquals(ShulkerDetail.OP, planner.spread(boxWith(), stone(9), List.of(0), List.of()).detail());
        assertEquals(ShulkerDetail.OP, planner.spread(boxWith(), stone(9), List.of(),
                List.of(new Dest(40, S.EMPTY, 64), new Dest(41, S.EMPTY, 64))).detail());
        assertEquals(ShulkerDetail.OP, planner.spread(boxWith(), stone(2), List.of(0, 1, 2), List.of()).detail());
        assertEquals(ShulkerDetail.NOT_ALLOWED, planner.spread(boxWith(), new S("red_shulker_box", "", 4, 64),
                List.of(0, 1), List.of()).detail());
        assertEquals(ShulkerDetail.SLOT, planner.spread(boxWith(1, named(3)), stone(8), List.of(0, 1), List.of()).detail());
        assertEquals(ShulkerDetail.SLOT, planner.spread(boxWith(), stone(8), List.of(0, 0), List.of()).detail());
        assertEquals(ShulkerDetail.SLOT, planner.spread(boxWith(), stone(8), List.of(0),
                List.of(new Dest(40, S.EMPTY, 64), new Dest(40, S.EMPTY, 64))).detail());
        assertEquals(ShulkerDetail.SLOT, planner.spread(boxWith(), stone(8), List.of(0),
                List.of(new Picky(40, S.EMPTY, 64, "stone"))).detail());
        assertEquals(ShulkerDetail.SLOT, planner.spread(boxWith(), stone(8), List.of(0),
                List.of(new Dest(40, sword(), 64))).detail());
        assertEquals(ShulkerDetail.FULL, planner.spread(boxWith(0, stone(64), 1, stone(64)), stone(5),
                List.of(0, 1), List.of()).detail());
    }

    @Test
    void randomizedSwapsAndSpreadsConserveItems() {
        java.util.Random random = new java.util.Random(35);
        S[] kinds = {stone(1), named(1), sword(), new S("ender_pearl", "", 1, 16), box()};
        int swaps = 0;
        int spreads = 0;
        for (int round = 0; round < 4000; round++) {
            List<S> b = new ArrayList<>(Collections.nCopies(27, S.EMPTY));
            for (int i = 0; i < 27; i++) {
                if (random.nextInt(3) == 0) {
                    S k = kinds[random.nextInt(kinds.length - 1)];
                    b.set(i, ITEMS.withCount(k, 1 + random.nextInt(k.max())));
                }
            }
            S k = kinds[random.nextInt(kinds.length)];
            S held = random.nextInt(4) == 0 ? S.EMPTY : ITEMS.withCount(k, 1 + random.nextInt(k.max()));
            int inner = random.nextInt(27);
            Plan<S> p = planner.swapPlayer(b, S.EMPTY, inner, new Dest(36, held, random.nextBoolean() ? 64 : 16));
            if (p.ok()) {
                swaps++;
                conserved(b, S.EMPTY, p, List.of(held), List.of(p.parent().getFirst().after()));
            }
            S cursor = ITEMS.withCount(k, 1 + random.nextInt(k.max()));
            List<Integer> cells = new ArrayList<>();
            for (int i = 0; i < 27; i++) {
                if (random.nextInt(6) == 0) cells.add(i);
            }
            List<Dest> players = new ArrayList<>();
            List<S> playerBefore = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                if (random.nextBoolean()) {
                    S there = random.nextBoolean() ? S.EMPTY : ITEMS.withCount(cursor, 1 + random.nextInt(cursor.max()));
                    players.add(new Dest(50 + i, there, 64));
                    playerBefore.add(there);
                }
            }
            Plan<S> s = planner.spread(b, cursor, cells, players);
            if (!s.ok()) {
                continue;
            }
            spreads++;
            List<S> playerAfter = new ArrayList<>(playerBefore);
            for (var change : s.parent()) {
                playerAfter.set(players.indexOf(players.stream().filter(d -> d.index() == change.index())
                        .findFirst().orElseThrow()), change.after());
            }
            conserved(b, cursor, s, playerBefore, playerAfter);
            int per = ITEMS.count(cursor) / (cells.size() + players.size());
            for (int c : cells) {
                int gained = ITEMS.count(s.inner().get(c)) - ITEMS.count(b.get(c));
                assertTrue(gained >= 0 && gained <= per, "a cell gains at most its even share");
            }
        }
        assertTrue(swaps > 500, "too few accepted swaps: " + swaps);
        assertTrue(spreads > 200, "too few accepted spreads: " + spreads);
    }
}
