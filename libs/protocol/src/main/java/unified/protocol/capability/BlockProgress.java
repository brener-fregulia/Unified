package unified.protocol.capability;

import unified.protocol.Capabilities;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.Revision;
import unified.protocol.TargetKind;
import unified.protocol.message.Grant;
import unified.protocol.time.TimedSnapshot;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * Data of {@code unified:block_progress}, schema 1 (TI-B1; TI-D2 §5.2): one {@code u8 kind}, then that kind's fields.
 * Countdowns are {@link TimedSnapshot}s in the level's game time. No item, stack, recipe or book text is ever carried.
 *
 * <pre>
 * 1 furnace family : bool lit; if lit: TS fuel, varint fuelTotal (0 = unknown);
 *                    bool cooking; if cooking: TS cook (remaining), varint cookTotal (&gt; 0)
 * 2 brewing stand  : u8 fuel; bool brewing; if brewing: TS brew (remaining), varint brewTotal (0 = unknown)
 * 3 beehive        : u8 occupants, u8 capacity (1..255, occupants &lt;= capacity)
 * 4 comparator     : u8 output (0..15)
 * 5 lectern        : bool hasBook; if hasBook: varint page, varint pages (page &lt; pages)
 * </pre>
 *
 * <p>The revision is the FNV-1a of a time-independent form: each snapshot contributes its end tick
 * ({@code referenceTick + remainingTicks}) and frozen flag instead of its reference, so an unchanged process is
 * answered {@code NOT_MODIFIED} however old the client's reading is.
 */
public sealed interface BlockProgress {
    NamespacedId ID = Capabilities.BLOCK_PROGRESS;
    int SCHEMA = 1;
    Grant GRANT = new Grant(ID, SCHEMA, TargetKind.BLOCK);
    int MAX_BYTES = 48;

    int kind();

    void writeFields(WireWriter out, boolean stable);

    /** Furnace, blast furnace, smoker. */
    record Furnace(TimedSnapshot fuel, int fuelTotal, TimedSnapshot cook, int cookTotal) implements BlockProgress {
        public Furnace {
            if (fuelTotal < 0 || (fuel == null && fuelTotal != 0)) {
                throw new ProtocolException(Reason.BAD_VALUE, "fuel");
            }
            if ((cook == null) != (cookTotal == 0) || cookTotal < 0) {
                throw new ProtocolException(Reason.BAD_VALUE, "cook");
            }
            check(fuel);
            check(cook);
        }

        public boolean lit() {
            return fuel != null;
        }

        public boolean cooking() {
            return cook != null;
        }

        @Override
        public int kind() {
            return 1;
        }

        @Override
        public void writeFields(WireWriter out, boolean stable) {
            out.bool(fuel != null);
            if (fuel != null) {
                snapshot(out, fuel, stable);
                out.varint(fuelTotal);
            }
            out.bool(cook != null);
            if (cook != null) {
                snapshot(out, cook, stable);
                out.varint(cookTotal);
            }
        }
    }

    /** Brewing stand. */
    record Brewing(int fuel, TimedSnapshot brew, int brewTotal) implements BlockProgress {
        public Brewing {
            if (fuel < 0 || fuel > 255 || brewTotal < 0 || (brew == null && brewTotal != 0)) {
                throw new ProtocolException(Reason.BAD_VALUE, "brewing");
            }
            check(brew);
        }

        public boolean brewing() {
            return brew != null;
        }

        @Override
        public int kind() {
            return 2;
        }

        @Override
        public void writeFields(WireWriter out, boolean stable) {
            out.u8(fuel).bool(brew != null);
            if (brew != null) {
                snapshot(out, brew, stable);
                out.varint(brewTotal);
            }
        }
    }

    /** Beehive or bee nest. */
    record Hive(int occupants, int capacity) implements BlockProgress {
        public Hive {
            if (capacity < 1 || capacity > 255 || occupants < 0 || occupants > capacity) {
                throw new ProtocolException(Reason.BAD_VALUE, "hive");
            }
        }

        @Override
        public int kind() {
            return 3;
        }

        @Override
        public void writeFields(WireWriter out, boolean stable) {
            out.u8(occupants).u8(capacity);
        }
    }

    /** Comparator output signal. */
    record Comparator(int output) implements BlockProgress {
        public Comparator {
            if (output < 0 || output > 15) {
                throw new ProtocolException(Reason.BAD_VALUE, "output");
            }
        }

        @Override
        public int kind() {
            return 4;
        }

        @Override
        public void writeFields(WireWriter out, boolean stable) {
            out.u8(output);
        }
    }

    /** Lectern: zero-based page and page count, never the text. {@code pages == 0} means no book. */
    record Lectern(int page, int pages) implements BlockProgress {
        public Lectern {
            if (pages < 0 || page < 0 || (pages == 0 ? page != 0 : page >= pages)) {
                throw new ProtocolException(Reason.BAD_VALUE, "lectern");
            }
        }

        public boolean hasBook() {
            return pages > 0;
        }

        @Override
        public int kind() {
            return 5;
        }

        @Override
        public void writeFields(WireWriter out, boolean stable) {
            out.bool(pages > 0);
            if (pages > 0) {
                out.varint(page).varint(pages);
            }
        }
    }

    private static void check(TimedSnapshot snapshot) {
        if (snapshot != null && snapshot.clock() != TimedSnapshot.Clock.LEVEL_GAME_TIME) {
            throw new ProtocolException(Reason.BAD_VALUE, "clock");
        }
    }

    private static void snapshot(WireWriter out, TimedSnapshot s, boolean stable) {
        if (stable) {
            // Counting: the end tick is constant. Frozen or stalled: the remaining ticks are.
            out.i64(s.frozen() ? s.remainingTicks() : s.referenceTick() + s.remainingTicks()).u8(s.frozen() ? 1 : 0);
        } else {
            s.write(out);
        }
    }

    /** A snapshot of {@code remaining} ticks at {@code gameTime}. */
    static TimedSnapshot at(long gameTime, int remaining, boolean frozen) {
        return new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, gameTime, Math.max(0, remaining), frozen);
    }

    /**
     * A furnace reading from raw counters, as both platforms read them. Cooking counts only while lit: unlit progress
     * falls back and is not a countdown. {@code litTotal} 0 means unknown.
     */
    static Furnace furnace(long gameTime, boolean frozen, int litRemaining, int litTotal, int cookSpent,
            int cookTotal) {
        return furnace(gameTime, frozen, false, litRemaining, litTotal, cookSpent, cookTotal);
    }

    /**
     * As above; {@code stalled} when the furnace burns but cannot cook (no recipe for the input, or the result slot
     * cannot take the result): its timer stands still, so the cook snapshot is sent frozen (shown as paused) while
     * the fuel keeps counting down.
     */
    static Furnace furnace(long gameTime, boolean frozen, boolean stalled, int litRemaining, int litTotal,
            int cookSpent, int cookTotal) {
        boolean lit = litRemaining > 0;
        boolean cooking = lit && cookTotal > 0 && cookSpent > 0 && cookSpent <= cookTotal;
        return new Furnace(lit ? at(gameTime, litRemaining, frozen) : null, lit ? Math.max(0, litTotal) : 0,
                cooking ? at(gameTime, cookTotal - cookSpent, frozen || stalled) : null, cooking ? cookTotal : 0);
    }

    /** {@code brewTime} counts down while brewing; 0 when idle. {@code brewTotal} 0 means unknown. */
    static Brewing brewing(long gameTime, boolean frozen, int fuel, int brewTime, int brewTotal) {
        boolean on = brewTime > 0;
        return new Brewing(Math.min(255, Math.max(0, fuel)), on ? at(gameTime, brewTime, frozen) : null,
                on ? Math.max(0, brewTotal) : 0);
    }

    default byte[] encode() {
        WireWriter out = new WireWriter(MAX_BYTES);
        out.u8(kind());
        writeFields(out, false);
        return out.toByteArray();
    }

    default Revision revision() {
        WireWriter out = new WireWriter(MAX_BYTES);
        out.u8(kind());
        writeFields(out, true);
        return Revision.of(ShulkerBoxSummary.fingerprint(out.toByteArray()));
    }

    static BlockProgress decode(byte[] data) {
        WireReader in = new WireReader(data);
        int kind = in.u8();
        BlockProgress value = switch (kind) {
            case 1 -> {
                TimedSnapshot fuel = null;
                int fuelTotal = 0;
                if (in.bool()) {
                    fuel = TimedSnapshot.read(in);
                    fuelTotal = in.varint();
                }
                TimedSnapshot cook = null;
                int cookTotal = 0;
                if (in.bool()) {
                    cook = TimedSnapshot.read(in);
                    cookTotal = in.varint();
                    if (cookTotal == 0) {
                        throw new ProtocolException(Reason.BAD_VALUE, "cook total");
                    }
                }
                yield new Furnace(fuel, fuelTotal, cook, cookTotal);
            }
            case 2 -> {
                int fuel = in.u8();
                TimedSnapshot brew = null;
                int total = 0;
                if (in.bool()) {
                    brew = TimedSnapshot.read(in);
                    total = in.varint();
                }
                yield new Brewing(fuel, brew, total);
            }
            case 3 -> new Hive(in.u8(), in.u8());
            case 4 -> new Comparator(in.u8());
            case 5 -> {
                if (!in.bool()) {
                    yield new Lectern(0, 0);
                }
                int page = in.varint();
                int pages = in.varint();
                if (pages == 0) {
                    throw new ProtocolException(Reason.BAD_VALUE, "pages");
                }
                yield new Lectern(page, pages);
            }
            default -> throw new ProtocolException(Reason.BAD_ENUM, "kind " + kind);
        };
        in.end();
        return value;
    }
}
