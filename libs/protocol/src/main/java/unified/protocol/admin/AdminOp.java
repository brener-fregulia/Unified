package unified.protocol.admin;

import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * The operations of {@code ADMIN_REQUEST} (administration specification §5.3). Typed fields only: no command text,
 * nothing a server could execute. An op code this side does not know decodes as {@link Unknown} (its remaining bytes
 * are skipped) so the server can answer {@code UNSUPPORTED_OPERATION} instead of a malformed-frame failure.
 */
public sealed interface AdminOp {
    int INFO = 1;
    int SCHEMA = 2;
    int SET = 3;
    int RELOAD = 4;
    int DIAGNOSTICS = 5;
    /** Key syntax of the registry (administration specification §1), at most 64 bytes. */
    int MAX_KEY_BYTES = 64;
    java.util.regex.Pattern KEY = java.util.regex.Pattern.compile("[a-z0-9_]+(\\.[a-z0-9_]+)*");

    int code();

    /** Whether the op can change the configuration (stricter rate limit, configuration permission). */
    default boolean writes() {
        return false;
    }

    record Info() implements AdminOp {
        public int code() {
            return INFO;
        }
    }

    record Schema(int page) implements AdminOp {
        public Schema {
            if (page < 0 || page > 255) {
                throw new ProtocolException(Reason.BAD_VALUE, "page " + page);
            }
        }

        public int code() {
            return SCHEMA;
        }
    }

    record Set(long baseRevision, String key, AdminValue value) implements AdminOp {
        public Set {
            checkKey(key);
            if (value == null) {
                throw new ProtocolException(Reason.BAD_VALUE, "no value");
            }
        }

        public int code() {
            return SET;
        }

        @Override
        public boolean writes() {
            return true;
        }
    }

    record Reload(long baseRevision) implements AdminOp {
        public int code() {
            return RELOAD;
        }

        @Override
        public boolean writes() {
            return true;
        }
    }

    record Diagnostics(int kind) implements AdminOp {
        public static final int CHECKS = 1;
        public static final int COUNTERS = 2;

        public Diagnostics {
            if (kind != CHECKS && kind != COUNTERS) {
                throw new ProtocolException(Reason.BAD_ENUM, "diagnostics kind " + kind);
            }
        }

        public int code() {
            return DIAGNOSTICS;
        }
    }

    /** An op code this build does not know (decoded only, never encoded by Unified). */
    record Unknown(int code) implements AdminOp {
        public Unknown {
            if (code < 0 || code > 255 || code >= INFO && code <= DIAGNOSTICS) {
                throw new ProtocolException(Reason.BAD_ENUM, "op " + code);
            }
        }
    }

    static void checkKey(String key) {
        if (key == null || key.isEmpty() || key.length() > MAX_KEY_BYTES) {
            throw new ProtocolException(Reason.BAD_STRING, "key");
        }
        if (!KEY.matcher(key).matches()) {
            throw new ProtocolException(Reason.BAD_STRING, "key syntax");
        }
    }

    static void write(WireWriter out, AdminOp op) {
        out.u8(op.code());
        switch (op) {
            case Info info -> {
            }
            case Schema schema -> out.varint(schema.page());
            case Set set -> {
                out.i64(set.baseRevision()).string(set.key(), MAX_KEY_BYTES);
                AdminValue.write(out, set.value());
            }
            case Reload reload -> out.i64(reload.baseRevision());
            case Diagnostics diagnostics -> out.u8(diagnostics.kind());
            case Unknown unknown -> {
                // Only its code: Unified never sends an op it does not know; tests use this to stand for a newer peer.
            }
        }
    }

    static AdminOp read(WireReader in) {
        int code = in.u8();
        return switch (code) {
            case INFO -> new Info();
            case SCHEMA -> new Schema(in.varint());
            case SET -> {
                long base = in.i64();
                String key = in.string(MAX_KEY_BYTES);
                yield new Set(base, key, AdminValue.read(in));
            }
            case RELOAD -> new Reload(in.i64());
            case DIAGNOSTICS -> new Diagnostics(in.u8());
            default -> {
                while (in.remaining() > 0) {
                    in.u8(); // a newer op's fields: bounded by the frame limit, skipped
                }
                yield new Unknown(code);
            }
        };
    }
}
