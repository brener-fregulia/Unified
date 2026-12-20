package unified.protocol.server;

import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.MessageType;

/**
 * Early admission of serverbound frames (protocol §6, steps 1–3; SC3.1, Q-SC13): decides from the frame's first byte,
 * the session and the budgets, <em>before</em> full decoding, whether a frame is decoded, refused with {@code BUSY} or
 * dropped silently. It never reads the world and never trusts anything in the frame besides the type byte (and, for a
 * {@code BUSY} reply, the request id it echoes). Frames that are admitted are still fully decoded and validated.
 *
 * <p>A session that received a {@code BUSY} or a {@code FAILURE} is <em>quiet</em> until the hinted time: its frames
 * are dropped without decoding or reply, so a flood costs one reply per window, not one per frame. A client that
 * honors the hint never sends during a quiet window. Quiet windows are short (at most the retry hint, or
 * {@link #QUIET_AFTER_FAILURE_NANOS}), so nobody is punished beyond the moment.
 *
 * <p>Server thread only; no locks. State is per session ({@link ServerSession}) plus the global per-tick budgets: the
 * request count, shared by every frame, and two time budgets. Shulker Access frames are admitted against, and charged
 * to, their own time budget ({@code limits.shulker_access_tick_micros}, SA4.1 [Approved 2026-12-20, PO]); queries,
 * admin requests and everything else use {@code limits.max_tick_micros}. Neither budget can starve the other. Both are
 * admission targets checked before a frame starts, never a limit on how long an admitted frame runs.
 */
public final class Admission {
    /** How long a session stays quiet after a {@code FAILURE} reply (malformed frame). */
    public static final long QUIET_AFTER_FAILURE_NANOS = 250_000_000L;
    /** {@code BUSY} hint when a global budget is spent: one tick at 20 ticks per second. */
    public static final int RETRY_NEXT_TICK_MILLIS = 50;

    private static final int HELLO = MessageType.HELLO.code();
    private static final int QUERY = MessageType.QUERY.code();
    private static final int ADMIN_REQUEST = MessageType.ADMIN_REQUEST.code();
    private static final int SA_STATE_REQUEST = MessageType.SA_STATE_REQUEST.code();
    private static final int SA_ACTION = MessageType.SA_ACTION.code();
    private static final int SA_SPREAD = MessageType.SA_SPREAD.code();

    /** What to do with a frame. No allocation: the adapter builds a reply only for the {@code BUSY_*} verdicts. */
    public enum Verdict {
        /** Not from a negotiated session and not a HELLO: drop, no reply, no state. */
        DROP_UNNEGOTIATED,
        /** The session is quiet after a recent BUSY or FAILURE: drop, no reply, not decoded. */
        DROP_QUIET,
        /** The player's token bucket is empty: reply BUSY with {@link #retryMillis()}; the session goes quiet. */
        BUSY_PLAYER,
        /** A global per-tick budget is spent: reply BUSY; the session goes quiet for one tick. */
        BUSY_SERVER,
        /** A query within every budget: decode and answer it (steps 4–10). */
        QUERY_ADMITTED,
        /** An admin request over the server's per-tick budgets: decoded only to answer BUSY (SC9.2). */
        ADMIN_BUSY,
        /** HELLO, BYE or an unknown type from a session, or a HELLO without one: decode and classify it. */
        DECODE
    }

    private final RequestBudget requests;
    private final TimeBudget time;
    private final TimeBudget shulkerTime;
    private final MonotonicClock clock;
    private int retryMillis;

    /** One time budget for every frame, Shulker Access included (as before SA4.1; tests). */
    public Admission(RequestBudget requests, TimeBudget time, MonotonicClock clock) {
        this(requests, time, time, clock);
    }

    /** {@code shulkerTime} admits and is charged for Shulker Access frames only; {@code time} for all others. */
    public Admission(RequestBudget requests, TimeBudget time, TimeBudget shulkerTime, MonotonicClock clock) {
        this.requests = requests;
        this.time = time;
        this.shulkerTime = shulkerTime;
        this.clock = clock;
    }

    /**
     * @param session the player's open session, or {@code null}
     * @param tick the adapter's current server tick, for the global budgets
     */
    public Verdict admit(ServerSession session, byte[] frame, long tick) {
        int type = frame.length == 0 ? -1 : frame[0] & 0xFF;
        if (session == null) {
            return type == HELLO ? Verdict.DECODE : Verdict.DROP_UNNEGOTIATED;
        }
        long now = clock.nanos();
        if (session.quietAt(now)) {
            return Verdict.DROP_QUIET;
        }
        if ((type == ADMIN_REQUEST || type == SA_STATE_REQUEST || type == SA_ACTION || type == SA_SPREAD)
                && !session.closed()) {
            // SC9.2 (and SA2): these frames pass the global budgets before decoding; their own per-session bucket
            // comes after. Over budget they are decoded only to echo their id in a BUSY of their own type.
            TimeBudget budget = type == ADMIN_REQUEST ? time : shulkerTime;
            if (!budget.hasRemaining(tick)) {
                if (type != ADMIN_REQUEST) SaProfile.busy(tick, true, budget.spent(tick));
                return Verdict.ADMIN_BUSY;
            }
            if (!requests.tryAcquire(tick)) {
                SaProfile.busy(tick, false, 0);
                return Verdict.ADMIN_BUSY;
            }
            if (type != ADMIN_REQUEST) SaProfile.admitted(tick);
            return Verdict.DECODE;
        }
        if (type != QUERY || session.closed()) {
            return Verdict.DECODE;
        }
        if (!session.bucket().tryAcquire()) {
            retryMillis = Math.max(1, Math.min(session.bucket().millisUntilNext(),
                    ProtocolLimits.MAX_RETRY_AFTER_MILLIS));
            session.quietUntil(now + retryMillis * 1_000_000L);
            return Verdict.BUSY_PLAYER;
        }
        if (!time.hasRemaining(tick) || !requests.tryAcquire(tick)) {
            retryMillis = RETRY_NEXT_TICK_MILLIS;
            session.quietUntil(now + retryMillis * 1_000_000L);
            return Verdict.BUSY_SERVER;
        }
        return Verdict.QUERY_ADMITTED;
    }

    /** Whether {@code type} is a Shulker Access request frame (SA4.1 development profile only). */
    static boolean shulkerFrame(int type) {
        return type == SA_STATE_REQUEST || type == SA_ACTION || type == SA_SPREAD;
    }

    /** The retry hint of the last {@code BUSY_*} verdict. */
    public int retryMillis() {
        return retryMillis;
    }

    /** After replying with a {@code FAILURE}: drop this session's frames for {@link #QUIET_AFTER_FAILURE_NANOS}. */
    public void quietAfterFailure(ServerSession session) {
        session.quietUntil(clock.nanos() + QUIET_AFTER_FAILURE_NANOS);
    }

    /** Charges server-thread work done for admitted frames (decoding, validation, reply) to the general time budget. */
    public void charge(long tick, long nanos) {
        time.charge(tick, nanos);
    }

    /** Charges an admitted frame's work to the budget that admitted it: Shulker Access's own, or the general one. */
    public void charge(long tick, long nanos, byte[] frame) {
        (frame.length > 0 && shulkerFrame(frame[0] & 0xFF) ? shulkerTime : time).charge(tick, nanos);
    }

    /**
     * The request id of a QUERY frame, read without decoding the rest, for echoing in {@code BUSY}; {@code -1} when it
     * is not a well-formed id (then nothing is sent).
     */
    public static int peekRequestId(byte[] frame) {
        int value = 0;
        for (int i = 0; i < 5; i++) {
            if (1 + i >= frame.length) {
                return -1;
            }
            int b = frame[1 + i] & 0xFF;
            value |= (b & 0x7F) << (7 * i);
            if ((b & 0x80) == 0) {
                return value >= 1 ? value : -1;
            }
        }
        return -1;
    }
}
