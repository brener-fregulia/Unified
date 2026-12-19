package unified.protocol.server;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import unified.protocol.MonotonicClock;
import unified.protocol.message.Message;
import unified.protocol.message.Message.SaAction;
import unified.protocol.message.Message.SaResult;
import unified.protocol.message.Message.SaSpread;
import unified.protocol.message.Message.SaState;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerDetail;
import unified.protocol.shulker.ShulkerStatus;

/**
 * Answers Shulker Access frames for one endpoint (shulker-access-protocol-v1-draft.md §4–§6). Platform-neutral: the
 * {@link Backend} validates against the live game and performs the write; this desk owns what is protocol state.
 * Server thread only.
 *
 * <p>Order for each frame, per session:
 * <ol>
 *   <li>A session disabled by a {@code FAULT} gets {@code DENIED} for everything, replays included.</li>
 *   <li>Authorization now ({@link Backend#allowed}). It runs before a remembered result is returned, so a replay never
 *       reveals or confirms anything to a player who is no longer allowed (correction 7).</li>
 *   <li>The session bucket (20/s, burst 64, Q-SA16) includes replays.</li>
 *   <li>An identical request gets its remembered answer; the operation is never applied twice (correction 5).</li>
 *   <li>A lower, unremembered id is {@code INVALID REQUEST_ID}.</li>
 *   <li>The token is looked up and <em>consumed</em>: single use, whatever the outcome.</li>
 *   <li>The backend checks the observed menu state and cursor and applies the operation.</li>
 * </ol>
 */
public final class ShulkerDesk<P> {
    /** What a platform supplies. Every method runs on the server thread. */
    public interface Backend<P> {
        /** Whether {@code player} may use Shulker Access now (owner only in SA2). */
        boolean allowed(P player);

        default boolean observations() {
            return false;
        }

        /**
         * SA3.4: whether this engine applies single-item transfers ({@code QUICK_MOVE_OUT} and {@code QUICK_MOVE_IN}
         * with amount one, Q-SA33-1). Only then is {@code unified:shulker_single_transfer} offered.
         */
        default boolean singleTransfers() {
            return false;
        }

        /**
         * SA3.5: whether this engine applies {@code SWAP_PLAYER}, the hotbar and offhand swaps (Q-SA34-2). Only then is
         * {@code unified:shulker_player_swap} offered.
         */
        default boolean playerSwaps() {
            return false;
        }

        /**
         * SA3.5: whether this engine applies {@code SA_SPREAD}, the atomic even split (Q-SA34-2). Only then is
         * {@code unified:shulker_spread} offered.
         */
        default boolean spreads() {
            return false;
        }

        default boolean current(P player, Object binding) {
            return true;
        }

        /**
         * Validates a token request against the live menu. On {@code OK} the issue carries the platform's binding
         * (menu object, generation, slot, a copy of the box) that the token will stand for.
         */
        Issue issue(P player, SaStateRequest request);

        /**
         * Applies one action under {@code binding}. The backend must refuse ({@code STALE}) unless the observed state id
         * and cursor equal the server's state, and must return {@code FAULT} only after it resynchronized the player.
         */
        Outcome apply(P player, Object binding, SaAction action);

        /**
         * SA3.5: applies one even split under {@code binding}, all of it or nothing, with the same state, cursor and
         * fault rules as {@link #apply}. Called only when {@link #spreads()} is true.
         */
        default Outcome spread(P player, Object binding, SaSpread spread) {
            return Outcome.refuse(ShulkerStatus.INVALID, ShulkerDetail.OP, 0);
        }
    }

    /** The answer to a token request; {@code binding} only with {@code OK}. */
    public record Issue(ShulkerStatus status, int detail, int stateId, Object binding) {
        public static Issue refuse(ShulkerStatus status, int detail, int stateId) {
            return new Issue(status, detail, stateId, null);
        }
    }

    /** The result of an action; {@code binding} (for the fresh token) only with {@code OK}. */
    public record Outcome(ShulkerStatus status, int detail, int stateId, Object binding) {
        public static Outcome refuse(ShulkerStatus status, int detail, int stateId) {
            return new Outcome(status, detail, stateId, null);
        }
    }

    /** At most this many live tokens per session; the oldest is forgotten first. */
    public static final int MAX_TOKENS = 8;

    private record Exchange(Message request, Message answer) {}

    static final class State {
        final TokenBucket bucket;
        final LinkedHashMap<Long, Object> tokens = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Object> eldest) {
                return size() > MAX_TOKENS;
            }
        };
        final LinkedHashMap<Integer, Exchange> remembered = new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Integer, Exchange> eldest) {
                return size() > ShulkerAccessLimits.REMEMBERED;
            }
        };
        int highestId;
        boolean disabled;
        boolean processing;
        long actions;
        long refused;
        long faults;
        long replays;

        State(MonotonicClock clock) {
            bucket = new TokenBucket(ShulkerAccessLimits.RATE, ShulkerAccessLimits.BURST, clock);
        }
    }

    private final Backend<P> backend;
    private final MonotonicClock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<Long, State> sessions = new HashMap<>();

    public ShulkerDesk(Backend<P> backend, MonotonicClock clock) {
        this.backend = backend;
        this.clock = clock;
    }

    public Backend<P> backend() {
        return backend;
    }

    /** Retain rate limits, fault state and the request high-water mark across invalidations. */
    void invalidate(long session) {
        State state = sessions.get(session);
        if (state != null) {
            state.tokens.clear();
            state.remembered.clear();
        }
    }

    /** Whether a FAULT stopped Shulker Access for {@code session} (until it ends). */
    boolean stopped(long session) {
        State s = sessions.get(session);
        return s != null && s.disabled;
    }

    String counters(long session) {
        State s = sessions.get(session);
        return s == null ? "no requests" : "OK " + s.actions + ", refused " + s.refused
                + ", faults " + s.faults + ", replays " + s.replays;
    }

    void refresh(long session, P player) {
        State state = sessions.get(session);
        if (state == null || state.disabled) return;
        state.tokens.values().removeIf(binding -> !backend.current(player, binding));
    }

    /** The answer to one Shulker Access frame of {@code session}. */
    public Message answer(ServerSession session, P player, Message frame) {
        State state = sessions.computeIfAbsent(session.id(), id -> new State(clock));
        if (state.processing) {
            SaProfile.record(SaProfile.Section.BUSY_REENTRANT, 0);
            return busy(frame);
        }
        state.processing = true;
        try {
            return answer(session, player, frame, state);
        } finally {
            state.processing = false;
        }
    }

    private Message answer(ServerSession session, P player, Message frame, State state) {
        int requestId = requestId(frame);
        if (state.disabled || !backend.allowed(player)
                || backend.observations() && (!session.declared(unified.protocol.Capabilities.SHULKER_ACCESS)
                        || !session.grants().contains(unified.protocol.negotiation.Extensions.OBSERVATION))) {
            state.tokens.clear();
            state.remembered.clear();
            state.refused++;
            return refuse(frame, requestId, ShulkerStatus.DENIED, 0, 0);
        }
        if (!state.bucket.tryAcquire()) {
            SaProfile.record(SaProfile.Section.BUSY_SESSION, 0);
            return refuse(frame, requestId, ShulkerStatus.BUSY, 0, 0);
        }
        Exchange remembered = state.remembered.get(requestId);
        if (remembered != null && remembered.request().equals(frame)) {
            if (backend.observations() && remembered.answer() instanceof SaState issued
                    && issued.status() == ShulkerStatus.OK) {
                Object binding = state.tokens.get(issued.token());
                if (binding == null || !backend.current(player, binding)) {
                    return refuse(frame, requestId, ShulkerStatus.STALE, 0, 0);
                }
            }
            state.replays++;
            return remembered.answer();
        }
        if (requestId <= state.highestId) {
            return refuse(frame, requestId, ShulkerStatus.INVALID, ShulkerDetail.REQUEST_ID, 0);
        }
        Message answer = switch (frame) {
            case SaStateRequest request -> {
                Issue issue = backend.issue(player, request);
                yield issue.status() == ShulkerStatus.OK
                        ? new SaState(requestId, ShulkerStatus.OK, 0, token(state, issue.binding()), issue.stateId())
                        : new SaState(requestId, issue.status(), issue.detail(), 0, issue.stateId());
            }
            case SaAction action -> {
                Object binding = state.tokens.remove(action.token()); // single use, whatever the outcome
                if (single(action) && (!backend.singleTransfers()
                        || !session.declared(unified.protocol.Capabilities.SHULKER_SINGLE_TRANSFER))
                        || action.op() == unified.protocol.shulker.ShulkerOp.SWAP_PLAYER && (!backend.playerSwaps()
                                || !session.declared(unified.protocol.Capabilities.SHULKER_PLAYER_SWAP))) {
                    state.refused++; // SA3.4, SA3.5: never applied without the negotiated extension
                    yield new SaResult(requestId, ShulkerStatus.INVALID, ShulkerDetail.OP, 0, 0);
                }
                if (binding == null) {
                    state.refused++;
                    yield new SaResult(requestId, ShulkerStatus.STALE, 0, 0, 0);
                }
                yield settle(state, requestId, backend.apply(player, binding, action));
            }
            case SaSpread spread -> {
                Object binding = state.tokens.remove(spread.token()); // single use, whatever the outcome
                if (!backend.spreads() || !session.declared(unified.protocol.Capabilities.SHULKER_SPREAD)) {
                    state.refused++; // SA3.5: never applied without the negotiated extension
                    yield new SaResult(requestId, ShulkerStatus.INVALID, ShulkerDetail.OP, 0, 0);
                }
                if (binding == null) {
                    state.refused++;
                    yield new SaResult(requestId, ShulkerStatus.STALE, 0, 0, 0);
                }
                yield settle(state, requestId, backend.spread(player, binding, spread));
            }
            default -> throw new IllegalArgumentException("not a Shulker Access frame: " + frame.type());
        };
        state.highestId = requestId;
        state.remembered.put(requestId, new Exchange(frame, answer));
        return answer;
    }

    /** Counts a write's outcome, disables the session on a FAULT and builds the answer (a fresh token on OK). */
    private Message settle(State state, int requestId, Outcome outcome) {
        if (outcome.status() == ShulkerStatus.OK) state.actions++;
        else if (outcome.status() == ShulkerStatus.FAULT) state.faults++;
        else state.refused++;
        if (outcome.status() == ShulkerStatus.FAULT) {
            state.disabled = true;
            state.tokens.clear();
        }
        return outcome.status() == ShulkerStatus.OK
                ? new SaResult(requestId, ShulkerStatus.OK, 0, token(state, outcome.binding()),
                        outcome.stateId())
                : new SaResult(requestId, outcome.status(), outcome.detail(), 0, outcome.stateId());
    }

    /** The request id of a Shulker Access frame. */
    private static int requestId(Message frame) {
        return switch (frame) {
            case SaAction a -> a.requestId();
            case SaSpread s -> s.requestId();
            case SaStateRequest r -> r.requestId();
            default -> throw new IllegalArgumentException("not a Shulker Access request: " + frame.type());
        };
    }

    /** A single-item transfer (SA3.4): a quick move of amount one, legal only under the negotiated extension. */
    public static boolean single(SaAction action) {
        return action.amount() == unified.protocol.shulker.ShulkerAmount.ONE
                && (action.op() == unified.protocol.shulker.ShulkerOp.QUICK_MOVE_OUT
                        || action.op() == unified.protocol.shulker.ShulkerOp.QUICK_MOVE_IN);
    }

    /** {@code BUSY} for a frame over the server's global budgets; never remembered. */
    public static Message busy(Message frame) {
        return refuse(frame, requestId(frame), ShulkerStatus.BUSY, 0, 0);
    }

    /** {@code UNAVAILABLE} when no engine is attached (it was detached after the session negotiated). */
    static Message refuseUnavailable(Message frame) {
        return refuse(frame, requestId(frame), ShulkerStatus.UNAVAILABLE, 0, 0);
    }

    private static Message refuse(Message frame, int requestId, ShulkerStatus status, int detail, int stateId) {
        return frame instanceof SaAction || frame instanceof SaSpread
                ? new SaResult(requestId, status, detail, 0, stateId)
                : new SaState(requestId, status, detail, 0, stateId);
    }

    private long token(State state, Object binding) {
        long value;
        do {
            value = random.nextLong();
        } while (value == 0 || state.tokens.containsKey(value));
        state.tokens.put(value, binding);
        return value;
    }

    /** Forgets every token of every session (the menu or world changed for everyone: stop, reload, detach). */
    public void clear() {
        sessions.clear();
    }

    /** Forgets a session (BYE, disconnect, re-HELLO). */
    public void drop(long sessionId) {
        sessions.remove(sessionId);
    }

    /** Development and tests: whether the session was disabled by a fault. */
    public boolean disabledForDevelopment(long sessionId) {
        State state = sessions.get(sessionId);
        return state != null && state.disabled;
    }
}
