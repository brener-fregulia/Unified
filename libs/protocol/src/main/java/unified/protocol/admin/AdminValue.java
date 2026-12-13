package unified.protocol.admin;

import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/** A typed configuration value: {@code u8 type} (1 BOOL, 2 INT, 3 ENUM), then {@code bool}, {@code i32} or {@code id}. */
public sealed interface AdminValue {
    int BOOL = 1;
    int INT = 2;
    int ENUM = 3;

    int type();

    /** The value as {@code /unified config set} would take it. */
    String text();

    record Bool(boolean value) implements AdminValue {
        public int type() {
            return BOOL;
        }

        public String text() {
            return Boolean.toString(value);
        }
    }

    record Int(int value) implements AdminValue {
        public int type() {
            return INT;
        }

        public String text() {
            return Integer.toString(value);
        }
    }

    record Choice(NamespacedId value) implements AdminValue {
        public Choice {
            if (value == null) {
                throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "no choice");
            }
        }

        public int type() {
            return ENUM;
        }

        public String text() {
            return value.toString();
        }
    }

    /** The value of a config object: a Boolean or an Integer. */
    static AdminValue of(Object value) {
        if (value instanceof Boolean b) {
            return new Bool(b);
        }
        if (value instanceof Integer i) {
            return new Int(i);
        }
        throw new IllegalArgumentException("not a configuration value: " + value);
    }

    /** Writes the value without its type byte (the type is written by the caller). */
    static void writeBare(WireWriter out, AdminValue value) {
        switch (value) {
            case Bool b -> out.bool(b.value());
            case Int i -> out.i32(i.value());
            case Choice c -> out.id(c.value());
        }
    }

    static AdminValue readBare(WireReader in, int type) {
        return switch (type) {
            case BOOL -> new Bool(in.bool());
            case INT -> new Int(in.i32());
            case ENUM -> new Choice(in.id());
            default -> throw new ProtocolException(ProtocolException.Reason.BAD_ENUM, "value type " + type);
        };
    }

    static void write(WireWriter out, AdminValue value) {
        out.u8(value.type());
        writeBare(out, value);
    }

    static AdminValue read(WireReader in) {
        return readBare(in, in.u8());
    }
}
