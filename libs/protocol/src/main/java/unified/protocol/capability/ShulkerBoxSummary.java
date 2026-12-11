package unified.protocol.capability;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import unified.protocol.Capabilities;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.Revision;
import unified.protocol.TargetKind;
import unified.protocol.message.Grant;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * Data of {@code unified:shulker_summary}, schema 1 (SC8): what a placed Shulker Box holds, summarized for Target
 * Info. Never the inventory itself: no per-slot list, no count per kind, no components or NBT.
 *
 * <p>Wire layout: {@code u8 totalSlots}, {@code u8 usedSlots}, {@code varint totalItems}, {@code varint capacity}
 * (basis points, 0–10 000), then only when {@code usedSlots > 0}: {@code id firstItem}, {@code bool sameItem} and,
 * when not the same, {@code id predominantItem}. At most 143 bytes, far below the 448-byte answer limit.
 *
 * <p>Rules shared by every platform ({@link #of}): {@code capacity} is {@code ⌊Σ min(count ÷ maxStackSize, 1) ÷
 * totalSlots × 10 000⌋}, with each stack's own limit (a broken limit counts as one full slot), and is exactly 10 000
 * only when every slot is full; {@code firstItem} is the item of the first occupied slot; {@code predominantItem} the
 * kind with the largest total ignoring components, ties going to the kind seen first in slot order. These are Shulker
 * Preview's rules (shulker-preview-v1.md §5, §15.1, §17.1), so the client can follow its icon-source preference.
 *
 * <p>Revision: a 64-bit FNV-1a fingerprint of the encoded data, so it covers every field the client presents and
 * nothing else. Not cryptographic; it is compared for equality only, after authorization (protocol §5).
 */
public record ShulkerBoxSummary(int totalSlots, int usedSlots, int totalItems, int capacity, NamespacedId firstItem,
        NamespacedId predominantItem) {
    public static final NamespacedId ID = Capabilities.SHULKER_SUMMARY;
    public static final int SCHEMA = 1;
    public static final Grant GRANT = new Grant(ID, SCHEMA, TargetKind.BLOCK);
    /** A Shulker Box's slots; schema 1 accepts no other size. */
    public static final int SLOTS = 27;
    /** {@link #capacity} of a full box. */
    public static final int FULL = 10_000;
    /** Sanity bound for {@link #totalItems}: 27 slots of the largest stack a component allows, with ample room. */
    public static final int MAX_ITEMS = 1_000_000;
    /** Two {@code u8}, two VarInts, two ids (VarInt length and at most 64 bytes) and the flag. */
    static final int MAX_BYTES = 2 + 5 + 5 + 65 + 1 + 65;

    /**
     * One slot as the server reads it.
     *
     * @param item the item's registry id, or {@code null} for an empty slot
     * @param maxStackSize the stack's own limit ({@code ItemStack.getMaxStackSize()}, component included)
     */
    public record Slot(NamespacedId item, int count, int maxStackSize) {
        public static final Slot EMPTY = new Slot(null, 0, 0);

        boolean empty() {
            return item == null || count <= 0;
        }
    }

    public ShulkerBoxSummary {
        if (totalSlots != SLOTS) {
            throw new ProtocolException(Reason.BAD_VALUE, "slots");
        }
        if (usedSlots < 0 || usedSlots > totalSlots || totalItems < usedSlots || totalItems > MAX_ITEMS
                || capacity < 0 || capacity > FULL) {
            throw new ProtocolException(Reason.BAD_VALUE, "counts");
        }
        boolean empty = usedSlots == 0;
        if (empty != (totalItems == 0) || empty != (capacity == 0) || empty != (firstItem == null)
                || empty != (predominantItem == null)) {
            throw new ProtocolException(Reason.BAD_VALUE, "items exactly when not empty");
        }
        if (capacity == FULL && usedSlots != totalSlots) {
            throw new ProtocolException(Reason.BAD_VALUE, "full with free slots");
        }
    }

    public static ShulkerBoxSummary empty() {
        return new ShulkerBoxSummary(SLOTS, 0, 0, 0, null, null);
    }

    /** Summarizes the box's slots in slot order; missing slots count as empty, extra ones are ignored. */
    public static ShulkerBoxSummary of(List<Slot> input) {
        Objects.requireNonNull(input, "input");
        int used = 0;
        long items = 0;
        double occupancy = 0.0;
        boolean everySlotFull = true;
        NamespacedId first = null;
        Map<NamespacedId, long[]> totals = new LinkedHashMap<>();
        for (int i = 0; i < SLOTS; i++) {
            Slot slot = i < input.size() ? input.get(i) : null;
            if (slot == null || slot.empty()) {
                everySlotFull = false;
                continue;
            }
            used++;
            items += slot.count();
            if (first == null) {
                first = slot.item();
            }
            // LinkedHashMap keeps first-seen order, which is the tie rule below.
            totals.computeIfAbsent(slot.item(), k -> new long[1])[0] += slot.count();
            boolean broken = slot.maxStackSize() <= 0;
            occupancy += broken ? 1.0 : Math.min(1.0, (double) slot.count() / slot.maxStackSize());
            everySlotFull &= broken || slot.count() >= slot.maxStackSize();
        }
        if (used == 0) {
            return empty();
        }
        NamespacedId predominant = null;
        long best = -1;
        for (Map.Entry<NamespacedId, long[]> entry : totals.entrySet()) {
            if (entry.getValue()[0] > best) {
                best = entry.getValue()[0];
                predominant = entry.getKey();
            }
        }
        int capacity = everySlotFull ? FULL
                : Math.clamp((long) Math.floor(occupancy / SLOTS * FULL), 1, FULL - 1);
        return new ShulkerBoxSummary(SLOTS, used, (int) Math.min(items, MAX_ITEMS), capacity, first, predominant);
    }

    public boolean isEmpty() {
        return usedSlots == 0;
    }

    public boolean full() {
        return capacity == FULL;
    }

    /** The item capacity as a fraction, 0–1 (exactly 1 only when full). */
    public double capacityFraction() {
        return capacity / (double) FULL;
    }

    /** Occupied slots over all slots, 0–1. */
    public double slotFraction() {
        return usedSlots / (double) totalSlots;
    }

    public byte[] encode() {
        WireWriter out = new WireWriter(MAX_BYTES);
        out.u8(totalSlots).u8(usedSlots).varint(totalItems).varint(capacity);
        if (usedSlots > 0) {
            out.id(firstItem);
            boolean same = firstItem.equals(predominantItem);
            out.bool(same);
            if (!same) {
                out.id(predominantItem);
            }
        }
        return out.toByteArray();
    }

    public static ShulkerBoxSummary decode(byte[] data) {
        WireReader in = new WireReader(data);
        int total = in.u8();
        int used = in.u8();
        int items = in.varint();
        int capacity = in.varint();
        NamespacedId first = null, predominant = null;
        if (used > 0) {
            first = in.id();
            predominant = in.bool() ? first : in.id();
        }
        in.end();
        return new ShulkerBoxSummary(total, used, items, capacity, first, predominant);
    }

    /** The revision of this summary: {@link #fingerprint} of its encoding. */
    public Revision revision() {
        return Revision.of(fingerprint(encode()));
    }

    /** 64-bit FNV-1a: deterministic on every platform, cheap, equality only (not a security measure). */
    public static long fingerprint(byte[] data) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : data) {
            hash ^= b & 0xff;
            hash *= 0x100000001b3L;
        }
        return hash;
    }
}
