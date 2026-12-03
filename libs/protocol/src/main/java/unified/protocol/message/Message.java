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
