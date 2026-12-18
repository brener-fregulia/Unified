package unified.protocol.message;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.ProtocolLimits;
import unified.protocol.Target;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerOp;

/**
 * The frames of protocol V1 (docs/specifications/unified-server-protocol-v1.md §2–§3). Every record validates its
 * fields on construction, so an invalid frame can neither be decoded nor encoded.
 */
public sealed interface Message {
    MessageType type();

    /** Client → server. Starts (or restarts) negotiation. Sent only to servers that registered the channel. */
    record Hello(int minProtocol, int maxProtocol) implements Message {
        public Hello {
            versionRange(minProtocol, maxProtocol);
        }

        @Override
        public MessageType type() {
            return MessageType.HELLO;
        }
    }

    /** Server → client. The chosen protocol, a random session id, the advertised capabilities and the limits. */
    record Welcome(int protocol, long sessionId, List<Grant> grants, ServerLimits limits) implements Message {
        public Welcome {
            if (protocol < 1) {
                throw new ProtocolException(Reason.BAD_VERSION, "protocol " + protocol);
            }
            if (sessionId == 0) {
                throw new ProtocolException(Reason.BAD_VALUE, "session id 0");
            }
            grants = bounded(grants, ProtocolLimits.MAX_CAPABILITIES, Grant::id);
            if (limits == null) {
                throw new ProtocolException(Reason.BAD_VALUE, "no limits");
            }
        }

        @Override
        public MessageType type() {
            return MessageType.WELCOME;
        }
    }

    /** Server → client. No common protocol version; carries the server's range. The client stays client-only. */
    record VersionMismatch(int minProtocol, int maxProtocol) implements Message {
        public VersionMismatch {
            versionRange(minProtocol, maxProtocol);
        }

        @Override
        public MessageType type() {
            return MessageType.VERSION_MISMATCH;
        }
    }

    /** Client → server. One target in one dimension, up to {@link ProtocolLimits#MAX_QUERY_ITEMS} capabilities. */
    record Query(int requestId, NamespacedId dimension, Target target, List<CapabilityQuery> items)
            implements Message {
        public Query {
            checkRequestId(requestId, false);
            if (dimension == null || target == null) {
                throw new ProtocolException(Reason.BAD_TARGET, "no dimension or target");
            }
            items = bounded(items, ProtocolLimits.MAX_QUERY_ITEMS, CapabilityQuery::grantIndex);
            if (items.isEmpty()) {
                throw new ProtocolException(Reason.BAD_VALUE, "empty query");
            }
        }

        @Override
        public MessageType type() {
            return MessageType.QUERY;
        }
    }

    /** Server → client. One answer per queried capability. */
    record Result(int requestId, List<Answer> answers) implements Message {
        public Result {
            checkRequestId(requestId, false);
            answers = bounded(answers, ProtocolLimits.MAX_QUERY_ITEMS, Answer::grantIndex);
        }

        @Override
        public MessageType type() {
            return MessageType.RESULT;
        }
    }

    /** Server → client. The query was not processed (rate limit or overload); retry no sooner than the hint. */
    record Busy(int requestId, int retryAfterMillis) implements Message {
        public Busy {
            checkRequestId(requestId, false);
            if (retryAfterMillis < 0 || retryAfterMillis > ProtocolLimits.MAX_RETRY_AFTER_MILLIS) {
                throw new ProtocolException(Reason.BAD_VALUE, "retry " + retryAfterMillis);
            }
        }

        @Override
        public MessageType type() {
            return MessageType.BUSY;
        }
    }

    /** Server → client. A bounded error; request id 0 when not tied to a decodable query. */
    record Failure(int requestId, FailureCode code) implements Message {
        public Failure {
            checkRequestId(requestId, true);
            if (code == null) {
                throw new ProtocolException(Reason.BAD_ENUM, "no code");
            }
        }

        @Override
        public MessageType type() {
            return MessageType.FAILURE;
        }
    }

    /** Server → client (extension {@code unified:offer_changed}). The offer changed; send a new HELLO. */
    record OfferChanged() implements Message {
        @Override
        public MessageType type() {
            return MessageType.OFFER_CHANGED;
        }
    }

    /**
     * Client → server (extension {@code unified:schemas}): for each listed grant, the schemas the client reads (at most
     * four, each at least 1, unique). Listing an extension grant declares that the client uses it.
     */
    record Schemas(List<SchemaSet> sets) implements Message {
        public static final int MAX_SETS = ProtocolLimits.MAX_CAPABILITIES;

        public Schemas {
            sets = bounded(sets, MAX_SETS, SchemaSet::grantIndex);
        }

        @Override
        public MessageType type() {
            return MessageType.SCHEMAS;
        }
    }

    record SchemaSet(int grantIndex, List<Integer> schemas) {
        public static final int MAX_SCHEMAS = 4;

        public SchemaSet {
            if (grantIndex < 0 || grantIndex >= ProtocolLimits.MAX_CAPABILITIES) {
                throw new ProtocolException(Reason.BAD_VALUE, "grant index " + grantIndex);
            }
            schemas = bounded(schemas, MAX_SCHEMAS, s -> s);
            if (schemas.isEmpty() || schemas.stream().anyMatch(s -> s < 1)) {
                throw new ProtocolException(Reason.BAD_VALUE, "schemas");
            }
        }
    }

    /** Client → server (extension {@code unified:admin}). One typed operation; never command text. */
    record AdminRequest(int requestId, unified.protocol.admin.AdminOp op) implements Message {
        public AdminRequest {
            checkRequestId(requestId, false);
            if (op == null) {
                throw new ProtocolException(Reason.BAD_VALUE, "no op");
            }
        }

        @Override
        public MessageType type() {
            return MessageType.ADMIN_REQUEST;
        }
    }

    /**
     * Server → client (extension {@code unified:admin}). {@code detail} follows only {@code INVALID}; {@code payload}
     * only {@code OK}.
     */
    record AdminResult(int requestId, int op, unified.protocol.admin.AdminStatus status, long revision,
            unified.protocol.admin.AdminDetail detail, unified.protocol.admin.AdminPayload payload) implements Message {
        public AdminResult {
            checkRequestId(requestId, false);
            if (op < 0 || op > 255 || status == null
                    || (status == unified.protocol.admin.AdminStatus.INVALID) != (detail != null)
                    || (status == unified.protocol.admin.AdminStatus.OK) != (payload != null)) {
                throw new ProtocolException(Reason.BAD_VALUE, "admin result");
            }
        }

        public static AdminResult of(int requestId, int op, unified.protocol.admin.AdminStatus status, long revision) {
            return new AdminResult(requestId, op, status, revision, null, null);
        }

        @Override
        public MessageType type() {
            return MessageType.ADMIN_RESULT;
        }
    }

    /**
     * Client → server (extension {@code unified:shulker_access}): asks for a token for the box at {@code slot} of the
     * open menu {@code containerId}, as the client observes it at menu state {@code stateId}.
     */
    record SaStateRequest(int requestId, int containerId, int stateId, int slot) implements Message {
        public SaStateRequest {
            checkRequestId(requestId, false);
            saRange(containerId, stateId, slot);
        }

        @Override
        public MessageType type() {
            return MessageType.SA_STATE_REQUEST;
        }
    }

    /** Server → client: the token ({@code 0} unless {@code OK}) and the server's state id. */
    record SaState(int requestId, unified.protocol.shulker.ShulkerStatus status, int detail, long token, int stateId)
            implements Message {
        public SaState {
            checkRequestId(requestId, false);
            saAnswer(status, detail, token, stateId);
        }

        @Override
        public MessageType type() {
            return MessageType.SA_STATE;
        }
    }

    /**
     * Client → server: one operation. {@code stateId} and {@code cursor} are what the client observed when the player
     * acted; the server refuses ({@code STALE}) unless both equal its own state. {@code inner} is an inner slot 0–26
     * or {@link unified.protocol.shulker.ShulkerAccessLimits#AUTO_SLOT}; {@code other} is the parent slot of
     * {@code QUICK_MOVE_IN}, or the player destination of a single-item {@code QUICK_MOVE_OUT} (SA3.4), 0 otherwise.
     */
    record SaAction(int requestId, long token, int containerId, int stateId, int cursor,
            ShulkerOp op, int slot, int inner, int other,
            ShulkerAmount amount) implements Message {
        public SaAction {
            checkRequestId(requestId, false);
            saRange(containerId, stateId, slot);
            if (token == 0 || op == null || amount == null || inner < 0 || inner > 255
                    || inner >= unified.protocol.shulker.ShulkerAccessLimits.SLOTS
                            && inner != unified.protocol.shulker.ShulkerAccessLimits.AUTO_SLOT
                    || other < 0 || other > unified.protocol.shulker.ShulkerAccessLimits.MAX_MENU_SLOT) {
                throw new ProtocolException(Reason.BAD_VALUE, "shulker action");
            }
            boolean auto = inner == ShulkerAccessLimits.AUTO_SLOT;
            boolean valid = switch (op) {
                case EXTRACT -> !auto && other == 0 && amount != ShulkerAmount.ONE;
                case INSERT -> other == 0 && amount != ShulkerAmount.HALF;
                case SWAP -> !auto && other == 0 && amount == ShulkerAmount.ALL;
                // SA3.4 single-item transfer (extension unified:shulker_single_transfer): amount one, an explicit
                // player slot in other, never the box's own slot.
                case QUICK_MOVE_OUT -> !auto && (amount == ShulkerAmount.ALL && other == 0
                        || amount == ShulkerAmount.ONE && other != 0 && other != slot);
                case QUICK_MOVE_IN -> other != slot && (auto && amount == ShulkerAmount.ALL
                        || amount == ShulkerAmount.ONE);
                // SA3.5 (extension unified:shulker_player_swap): other is vanilla's swap button, a hotbar slot 0-8 or
                // the offhand (40), never a menu slot.
                case SWAP_PLAYER -> !auto && amount == ShulkerAmount.ALL
                        && (other < ShulkerAccessLimits.HOTBAR || other == ShulkerAccessLimits.OFFHAND_BUTTON);
            };
            if (!valid) {
                throw new ProtocolException(Reason.BAD_VALUE, "shulker operation fields");
            }
        }

        @Override
        public MessageType type() {
            return MessageType.SA_ACTION;
        }
    }

    /**
     * Client → server, SA3.5 extension {@code unified:shulker_spread} (Q-SA34-2): vanilla's left-drag even split of
     * the cursor over the inner slots in {@code cellMask} (bit i = inner slot i, bits 27-31 zero) and the parent's
     * player slots {@code players} (menu slots, strictly ascending, never the box's own slot), as one atomic
     * operation. At least one inner slot, two or more destinations in all, at most
     * {@link unified.protocol.shulker.ShulkerAccessLimits#MAX_SPREAD_PLAYERS} player slots. The answer is an
     * {@link SaResult}.
     */
    record SaSpread(int requestId, long token, int containerId, int stateId, int cursor, int slot, int cellMask,
            java.util.List<Integer> players) implements Message {
        public SaSpread {
            checkRequestId(requestId, false);
            saRange(containerId, stateId, slot);
            if (token == 0 || players == null || players.size() > ShulkerAccessLimits.MAX_SPREAD_PLAYERS
                    || (cellMask & ~ShulkerAccessLimits.CELL_MASK) != 0 || cellMask == 0
                    || Integer.bitCount(cellMask) + players.size() < 2) {
                throw new ProtocolException(Reason.BAD_VALUE, "shulker spread");
            }
            int previous = -1;
            for (Integer p : players) {
                if (p == null || p <= previous || p > ShulkerAccessLimits.MAX_MENU_SLOT || p == slot) {
                    throw new ProtocolException(Reason.BAD_VALUE, "shulker spread slots");
                }
                previous = p;
            }
            players = java.util.List.copyOf(players);
        }

        @Override
        public MessageType type() {
            return MessageType.SA_SPREAD;
        }
    }

    /**
     * Server → client. On {@code OK}: the state id after the write (the client's sync is complete once its menu
     * reaches it) and a fresh token. Otherwise {@code token} is 0 and {@code stateId} is the server's current one.
     */
    record SaResult(int requestId, unified.protocol.shulker.ShulkerStatus status, int detail, long token, int stateId)
            implements Message {
        public SaResult {
            checkRequestId(requestId, false);
            saAnswer(status, detail, token, stateId);
        }

        @Override
        public MessageType type() {
            return MessageType.SA_RESULT;
        }
    }

    private static void saRange(int containerId, int stateId, int slot) {
        if (containerId < 0 || containerId > 255 || stateId < 0
                || stateId > unified.protocol.shulker.ShulkerAccessLimits.STATE_MASK || slot < 0
                || slot > unified.protocol.shulker.ShulkerAccessLimits.MAX_MENU_SLOT) {
            throw new ProtocolException(Reason.BAD_VALUE, "shulker menu reference");
        }
    }

    private static void saAnswer(unified.protocol.shulker.ShulkerStatus status, int detail, long token, int stateId) {
        boolean ok = status == unified.protocol.shulker.ShulkerStatus.OK;
        if (status == null || detail < 0 || detail > 255
                || (status == unified.protocol.shulker.ShulkerStatus.INVALID) != (detail != 0)
                || ok != (token != 0) || stateId < 0
                || stateId > unified.protocol.shulker.ShulkerAccessLimits.STATE_MASK) {
            throw new ProtocolException(Reason.BAD_VALUE, "shulker answer");
        }
    }

    /** Either direction. Ends the session; a disconnect ends it too. */
    record Bye() implements Message {
        @Override
        public MessageType type() {
            return MessageType.BYE;
        }
    }

    private static void versionRange(int min, int max) {
        if (min < 1 || max < min) {
            throw new ProtocolException(Reason.BAD_VERSION, min + ".." + max);
        }
    }

    private static void checkRequestId(int id, boolean zeroAllowed) {
        if (id < (zeroAllowed ? 0 : 1)) {
            throw new ProtocolException(Reason.BAD_REQUEST_ID, Integer.toString(id));
        }
    }

    private static <T> List<T> bounded(List<T> items, int max, Function<T, Object> key) {
        if (items == null) {
            throw new ProtocolException(Reason.BAD_VALUE, "no list");
        }
        if (items.size() > max) {
            throw new ProtocolException(Reason.TOO_MANY, items.size() + " > " + max);
        }
        Set<Object> seen = new HashSet<>();
        for (T item : items) {
            if (item == null) {
                throw new ProtocolException(Reason.BAD_VALUE, "null item");
            }
            if (!seen.add(key.apply(item))) {
                throw new ProtocolException(Reason.DUPLICATE, String.valueOf(key.apply(item)));
            }
        }
        return List.copyOf(items);
    }
}
