package unified.protocol.server;

/**
 * SA4.1 development-only measurement of the Shulker Access path (PO brief 2026-12-19: narrowly scoped profiling of
 * request-budget exhaustion). Off unless the server JVM runs with {@code -Dunified.dev.saProfile=true}; then each
 * section keeps a count, a sum and a maximum in fixed arrays (no allocation, no history, no I/O) and
 * {@link #summary()} is appended to {@code /unified stats}. Disabled, every call is one static final check.
 * Server thread only. Not telemetry: nothing leaves the server.
 */
public final class SaProfile {
    /** Whether the server JVM enabled the measurement. */
    public static final boolean ENABLED = Boolean.getBoolean("unified.dev.saProfile");

    /** Measured sections and counted events. */
    public enum Section {
        /** A Shulker Access frame admitted by the global budgets; its whole processing (decode, answer, send). */
        FRAME,
        /** Decoding and classifying the admitted frame. */
        DECODE,
        /** The desk's answer: session checks, token bookkeeping and the engine. */
        ANSWER,
        /** Encoding the answer and handing it to the platform. */
        SEND,
        /** Engine: an observation (flush, checks, full resynchronization, capture). */
        OBSERVE,
        /** Engine: the shared preflight of a write (flush, token, state id, cursor). */
        PREFLIGHT,
        /** Engine: planning a write (planner, per-slot rules). */
        PLAN,
        /** Engine: the platform permit (Paper: the Unified event when a plugin listens). */
        PERMIT,
        /** Engine: storage identity and revalidation after the permit (prepareSave, resolve, unchanged). */
        REVALIDATE,
        /** Engine: publishing the planned stacks. */
        PUBLISH,
        /** Engine: post-commit notifications (setChanged, broadcastChanges). */
        NOTIFY,
        /** Engine: the full resynchronization after a write. */
        RESYNC,
        /** Engine: the read-back (capture and comparison). */
        READBACK,
        /** Event: refused BUSY because the tick's time budget was spent. */
        BUSY_TIME,
        /** Event: refused BUSY because the tick's request count was spent. */
        BUSY_COUNT,
        /** Event: refused BUSY by the session's own Shulker Access rate. */
        BUSY_SESSION,
        /** Event: refused BUSY because the session's previous frame was still being answered (reentrancy). */
        BUSY_REENTRANT,
        /** Event: a BUSY_TIME refusal: the nanoseconds already charged to that tick (sum, max). */
        BUSY_TICK_SPENT,
        /** Event: a BUSY_TIME refusal: Shulker Access frames already admitted in that tick (sum, max). */
        BUSY_TICK_FRAMES
    }

    private static final int N = Section.values().length;
    private static final long[] COUNT = new long[N];
    private static final long[] SUM = new long[N];
    private static final long[] MAX = new long[N];
    private static long frameTick = Long.MIN_VALUE;
    private static long framesInTick;

    private SaProfile() {
    }

    /** A start time for {@link #end}, or 0 when disabled. */
    public static long start() {
        return ENABLED ? System.nanoTime() : 0;
    }

    /** Charges the time since {@code started} to {@code section}. */
    public static void end(Section section, long started) {
        if (ENABLED) record(section, System.nanoTime() - started);
    }

    /** Counts one event with a value (nanoseconds or a count). */
    public static void record(Section section, long value) {
        if (!ENABLED) return;
        int i = section.ordinal();
        COUNT[i]++;
        SUM[i] += value;
        if (value > MAX[i]) MAX[i] = value;
    }

    /** An admitted Shulker Access frame in {@code tick}. */
    static void admitted(long tick) {
        if (!ENABLED) return;
        if (tick != frameTick) {
            frameTick = tick;
            framesInTick = 0;
        }
        framesInTick++;
    }

    /** A global-budget BUSY in {@code tick}, with what that tick had already spent. */
    static void busy(long tick, boolean time, long spentNanos) {
        if (!ENABLED) return;
        record(time ? Section.BUSY_TIME : Section.BUSY_COUNT, 0);
        if (time) {
            record(Section.BUSY_TICK_SPENT, spentNanos);
            record(Section.BUSY_TICK_FRAMES, tick == frameTick ? framesInTick : 0);
        }
    }

    /** One line per non-empty section: count, mean and maximum (microseconds for timed sections). */
    public static String summary() {
        StringBuilder out = new StringBuilder("SA profile (development, unified.dev.saProfile):");
        for (Section s : Section.values()) {
            int i = s.ordinal();
            if (COUNT[i] == 0) continue;
            boolean frames = s == Section.BUSY_TICK_FRAMES;
            boolean event = s.name().startsWith("BUSY_") && s != Section.BUSY_TICK_SPENT && !frames;
            out.append("\n  ").append(s.name().toLowerCase(java.util.Locale.ROOT)).append(" n=").append(COUNT[i]);
            if (event) continue;
            if (frames) {
                out.append(String.format(java.util.Locale.ROOT, " mean=%.1f max=%d", SUM[i] / (double) COUNT[i], MAX[i]));
            } else {
                out.append(String.format(java.util.Locale.ROOT, " mean=%.1fus max=%.1fus total=%.1fms",
                        SUM[i] / 1e3 / COUNT[i], MAX[i] / 1e3, SUM[i] / 1e6));
            }
        }
        return out.toString();
    }
}
