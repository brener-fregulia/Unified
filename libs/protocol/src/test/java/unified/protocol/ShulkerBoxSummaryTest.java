package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.ShulkerBoxSummary.Slot;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.message.Status;

class ShulkerBoxSummaryTest {
    static final NamespacedId DIRT = NamespacedId.parse("minecraft:dirt");
    static final NamespacedId STONE = NamespacedId.parse("minecraft:stone");
    static final NamespacedId SIGN = NamespacedId.parse("minecraft:oak_sign");
    static final NamespacedId SWORD = NamespacedId.parse("minecraft:diamond_sword");
    static final NamespacedId BAMBOO = NamespacedId.parse("minecraft:bamboo_block");

    static List<Slot> slots(Slot... filled) {
        List<Slot> out = new ArrayList<>(Collections.nCopies(27, Slot.EMPTY));
        for (int i = 0; i < filled.length; i++) {
            out.set(i, filled[i]);
        }
        return out;
    }

    @Test
    void emptyBoxHasNoItemsAndZeroBars() {
        ShulkerBoxSummary empty = ShulkerBoxSummary.of(slots());
        assertEquals(ShulkerBoxSummary.empty(), empty);
        assertTrue(empty.isEmpty());
        assertNull(empty.firstItem());
        assertEquals(0.0, empty.capacityFraction());
        assertEquals(4, empty.encode().length);
    }

    @Test
    void partialBoxFollowsShulkerPreviewRules() {
        // First occupied: dirt; predominant: stone (larger total); capacity (16 + 64 + 64) / 64 / 27.
        ShulkerBoxSummary s = ShulkerBoxSummary.of(slots(new Slot(DIRT, 16, 64), new Slot(STONE, 64, 64),
                new Slot(STONE, 64, 64)));
        assertEquals(3, s.usedSlots());
        assertEquals(144, s.totalItems());
        assertEquals(DIRT, s.firstItem());
        assertEquals(STONE, s.predominantItem());
        assertEquals((int) Math.floor((0.25 + 2) / 27 * 10_000), s.capacity());
        assertFalse(s.full());
        assertEquals(3 / 27.0, s.slotFraction());
    }

    @Test
    void tieGoesToTheKindSeenFirstAndEmptySlotsAreSkipped() {
        List<Slot> in = slots(Slot.EMPTY, new Slot(STONE, 10, 64), new Slot(DIRT, 10, 64));
        ShulkerBoxSummary s = ShulkerBoxSummary.of(in);
        assertEquals(STONE, s.firstItem());
        assertEquals(STONE, s.predominantItem());
    }

    @Test
    void mixedStackLimitsUseEachStacksOwnMaximum() {
        // The PO's SP1 example: 25 full bamboo slots, 40 bamboo and 14 signs fill every slot but not the box.
        List<Slot> in = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            in.add(new Slot(BAMBOO, 64, 64));
        }
        in.add(new Slot(BAMBOO, 40, 64));
        in.add(new Slot(SIGN, 14, 16));
        ShulkerBoxSummary s = ShulkerBoxSummary.of(in);
        assertEquals(27, s.usedSlots());
        assertEquals(1654, s.totalItems());
        assertEquals((int) Math.floor(26.5 / 27 * 10_000), s.capacity());
        assertFalse(s.full());
        assertEquals(1.0, s.slotFraction());
    }

    @Test
    void fullOnlyWhenEverySlotReachesItsLimit() {
        List<Slot> swords = new ArrayList<>(Collections.nCopies(27, new Slot(SWORD, 1, 1)));
        assertTrue(ShulkerBoxSummary.of(swords).full());
        List<Slot> almost = new ArrayList<>(Collections.nCopies(27, new Slot(STONE, 64, 64)));
        almost.set(26, new Slot(STONE, 63, 64));
        ShulkerBoxSummary s = ShulkerBoxSummary.of(almost);
        assertFalse(s.full());
        assertEquals((int) Math.floor((26 + 63 / 64.0) / 27 * 10_000), s.capacity());
        // Oversized and broken limits count as one full slot, never more.
        List<Slot> odd = new ArrayList<>(Collections.nCopies(27, new Slot(STONE, 200, 64)));
        odd.set(0, new Slot(STONE, 5, 0));
        assertTrue(ShulkerBoxSummary.of(odd).full());
    }

    @Test
    void aSingleItemStillShowsSomeCapacity() {
        assertEquals(3, ShulkerBoxSummary.of(slots(new Slot(DIRT, 1, 99))).capacity());
    }

    @Test
    void roundTripsWithinTheBound() {
        NamespacedId longest = NamespacedId.of("a", "b".repeat(ProtocolLimits.MAX_ID_BYTES - 2));
        NamespacedId other = NamespacedId.of("c", "d".repeat(ProtocolLimits.MAX_ID_BYTES - 2));
        for (ShulkerBoxSummary value : List.of(ShulkerBoxSummary.empty(),
                new ShulkerBoxSummary(27, 27, ShulkerBoxSummary.MAX_ITEMS, 10_000, longest, other),
                new ShulkerBoxSummary(27, 1, 1, 1, DIRT, DIRT))) {
            byte[] bytes = value.encode();
            assertTrue(bytes.length <= 143, "length " + bytes.length);
            assertEquals(value, ShulkerBoxSummary.decode(bytes));
        }
    }

    @Test
    void rejectsInconsistentSummaries() {
        assertThrows(ProtocolException.class, () -> new ShulkerBoxSummary(27, 0, 1, 0, null, null));
        assertThrows(ProtocolException.class, () -> new ShulkerBoxSummary(27, 1, 1, 1, null, null));
        assertThrows(ProtocolException.class, () -> new ShulkerBoxSummary(27, 26, 26, 10_000, DIRT, DIRT));
        assertThrows(ProtocolException.class, () -> new ShulkerBoxSummary(27, 28, 28, 1, DIRT, DIRT));
        assertThrows(ProtocolException.class, () -> new ShulkerBoxSummary(9, 0, 0, 0, null, null));
        assertThrows(ProtocolException.class, () -> new ShulkerBoxSummary(27, 1, 1, 10_001, DIRT, DIRT));
    }

    @Test
    void revisionIsDeterministicAndFollowsEveryPresentedField() {
        ShulkerBoxSummary base = new ShulkerBoxSummary(27, 3, 80, 55, DIRT, STONE);
        assertEquals(base.revision(), new ShulkerBoxSummary(27, 3, 80, 55, DIRT, STONE).revision());
        // Pinned value: every platform computes the same 64-bit FNV-1a over the same bytes.
        assertEquals(ShulkerBoxSummary.fingerprint(base.encode()), base.revision().value());
        assertEquals(0xcbf29ce484222325L, ShulkerBoxSummary.fingerprint(new byte[0]));
        assertEquals(0xaf63dc4c8601ec8cL, ShulkerBoxSummary.fingerprint(new byte[] {'a'}));
        for (ShulkerBoxSummary changed : List.of(new ShulkerBoxSummary(27, 4, 80, 55, DIRT, STONE),
                new ShulkerBoxSummary(27, 3, 81, 55, DIRT, STONE), new ShulkerBoxSummary(27, 3, 80, 56, DIRT, STONE),
                new ShulkerBoxSummary(27, 3, 80, 55, STONE, STONE), new ShulkerBoxSummary(27, 3, 80, 55, DIRT, DIRT))) {
            assertNotEquals(base.revision(), changed.revision(), changed.toString());
        }
    }

    // --- Serialized sizes (SC8 payload analysis; byte counts only, no timing) ---

    static final NamespacedId OVERWORLD = NamespacedId.parse("minecraft:overworld");
    static final Target BOX = new Target.Block(-1_234, 64, 5_678, NamespacedId.parse("minecraft:light_blue_shulker_box"));

    static int query(Revision known) {
        return Codec.encode(new Message.Query(42, OVERWORLD, BOX, List.of(new CapabilityQuery(1, known))),
                Direction.SERVERBOUND).length;
    }

    static int result(Answer answer) {
        return Codec.encode(new Message.Result(42, List.of(answer)), Direction.CLIENTBOUND).length;
    }

    /** Typical and largest vanilla summaries: different first and predominant items with long ids. */
    static List<ShulkerBoxSummary> samples() {
        return List.of(new ShulkerBoxSummary(27, 3, 80, 55, DIRT, STONE),
                new ShulkerBoxSummary(27, 27, 1654, 9_814, BAMBOO, BAMBOO),
                new ShulkerBoxSummary(27, 12, 400, 2_300, NamespacedId.parse("minecraft:light_blue_glazed_terracotta"),
                        NamespacedId.parse("minecraft:waxed_weathered_cut_copper_stairs")));
    }

    @Test
    void serializedSizes() {
        int queryPlain = query(Revision.NONE);
        int queryKnown = query(Revision.of(-7));
        // A cached revision costs exactly the i64 on every query.
        assertEquals(queryPlain + 8, queryKnown);
        int notModified = result(Answer.of(1, Status.NOT_MODIFIED));
        StringBuilder report = new StringBuilder("SC8 sizes: query " + queryPlain + " B, query+revision " + queryKnown
                + " B, NOT_MODIFIED " + notModified + " B\n");
        for (ShulkerBoxSummary s : samples()) {
            byte[] data = s.encode();
            int fullPlain = result(Answer.ok(1, Revision.NONE, data));
            int fullRevision = result(Answer.ok(1, s.revision(), data));
            assertEquals(fullPlain + 8, fullRevision);
            // Per unchanged repeat: without revisions query + full; with them query+revision + NOT_MODIFIED.
            int withoutRevisions = queryPlain + fullPlain;
            int unchangedWith = queryKnown + notModified;
            int changedWith = queryKnown + fullRevision;
            assertTrue(unchangedWith < withoutRevisions);
            // Extra cost of a changed answer with revisions: 16 bytes (the revision in both directions).
            assertEquals(16, changedWith - withoutRevisions);
            int saved = withoutRevisions - unchangedWith;
            report.append(String.format(java.util.Locale.ROOT,
                    "data %d B, full %d B (+rev %d B); round trip plain %d B, unchanged %d B (saves %d B), "
                            + "changed %d B; break-even: revisions win when more than %.1f%% of repeats are "
                            + "unchanged%n", data.length, fullPlain, fullRevision, withoutRevisions, unchangedWith,
                    saved, changedWith, 100.0 * 16 / (16 + saved)));
        }
        // Repeated unchanged queries: n polls cost n × (query+revision + NOT_MODIFIED) after the first full answer.
        ShulkerBoxSummary s = samples().getFirst();
        int first = queryPlain + result(Answer.ok(1, s.revision(), s.encode()));
        int tenWith = first + 9 * (queryKnown + notModified);
        int tenWithout = 10 * (queryPlain + result(Answer.ok(1, Revision.NONE, s.encode())));
        assertTrue(tenWith < tenWithout);
        report.append("10 unchanged polls: ").append(tenWith).append(" B with revisions, ").append(tenWithout)
                .append(" B without\n");
        System.out.print(report);
    }
}
