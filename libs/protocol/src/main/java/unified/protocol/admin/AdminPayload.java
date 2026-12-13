package unified.protocol.admin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * The fields of an {@code OK} {@code ADMIN_RESULT} (administration specification §5.4). No free text, markup or URL:
 * versions are {@code ascii} tokens, everything else is ids, numbers and typed values the client translates.
 */
public sealed interface AdminPayload {
    int MAX_VERSION_BYTES = 32;
    int MAX_MINECRAFT_BYTES = 16;
    int MAX_ENTRIES = 16;
    int MAX_CHOICES = 8;
    int MAX_DIAGNOSTICS = 32;

    /** Results of SET and RELOAD: the header's revision is the new one. */
    record None() implements AdminPayload {
    }

    record Info(String productVersion, NamespacedId platform, String minecraftVersion, int protocolMin,
            int protocolMax) implements AdminPayload {
        public Info {
            ascii(productVersion, MAX_VERSION_BYTES);
            ascii(minecraftVersion, MAX_MINECRAFT_BYTES);
            if (platform == null || protocolMin < 1 || protocolMax < protocolMin) {
                throw new ProtocolException(Reason.BAD_VALUE, "info");
            }
        }
    }

    /** Entry flags (§5.4). */
    int WRITABLE = 1;
    int LIVE = 1 << 1;
    int RESTART_PENDING = 1 << 2;
    int SENSITIVE = 1 << 3;

    record Entry(String key, NamespacedId category, int flags, AdminValue value, int min, int max,
            List<NamespacedId> choices) implements AdminPayload {
        public Entry {
            AdminOp.checkKey(key);
            if (category == null || value == null || flags < 0 || flags > 0x0F) {
                throw new ProtocolException(Reason.BAD_VALUE, "entry");
            }
            choices = List.copyOf(choices == null ? List.of() : choices);
            if (value.type() == AdminValue.INT && min > max || choices.size() > MAX_CHOICES) {
                throw new ProtocolException(Reason.BAD_VALUE, "entry bounds");
            }
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }
    }

    record SchemaPage(int page, int pageCount, List<Entry> entries) implements AdminPayload {
        public SchemaPage {
            entries = List.copyOf(entries);
            if (pageCount < 1 || page < 0 || page >= pageCount || pageCount > 255 || entries.size() > MAX_ENTRIES) {
                throw new ProtocolException(Reason.BAD_VALUE, "schema page");
            }
            Set<String> keys = new HashSet<>();
            for (Entry entry : entries) {
                if (!keys.add(entry.key())) {
                    throw new ProtocolException(Reason.DUPLICATE, entry.key());
                }
            }
        }
    }

    /** Check results: 0 PASS, 1 WARN, 2 FAIL. */
    record Check(NamespacedId id, int result) {
        public Check {
            if (id == null || result < 0 || result > 2) {
                throw new ProtocolException(Reason.BAD_VALUE, "check");
            }
        }
    }

    record Counter(NamespacedId id, long value) {
        public Counter {
            if (id == null) {
                throw new ProtocolException(Reason.BAD_VALUE, "counter");
            }
        }
    }

    record Checks(List<Check> checks) implements AdminPayload {
        public Checks {
            checks = List.copyOf(checks);
            if (checks.size() > MAX_DIAGNOSTICS) {
                throw new ProtocolException(Reason.TOO_MANY, "checks");
            }
        }
    }

    record Counters(List<Counter> counters) implements AdminPayload {
        public Counters {
            counters = List.copyOf(counters);
            if (counters.size() > MAX_DIAGNOSTICS) {
                throw new ProtocolException(Reason.TOO_MANY, "counters");
            }
        }
    }

    static void ascii(String value, int max) {
        if (value == null || value.isEmpty() || value.length() > max) {
            throw new ProtocolException(Reason.BAD_STRING, "ascii");
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '.' || c == '+'
                    || c == '_' || c == '-')) {
                throw new ProtocolException(Reason.BAD_STRING, "ascii character");
            }
        }
    }

    /** Writes the OK fields of {@code op}. */
    static void write(WireWriter out, int op, AdminPayload payload) {
        switch (op) {
            case AdminOp.INFO -> {
                Info info = (Info) payload;
                out.string(info.productVersion(), MAX_VERSION_BYTES).id(info.platform())
                        .string(info.minecraftVersion(), MAX_MINECRAFT_BYTES).varint(info.protocolMin())
                        .varint(info.protocolMax());
            }
            case AdminOp.SCHEMA -> {
                SchemaPage page = (SchemaPage) payload;
                out.varint(page.page()).varint(page.pageCount()).varint(page.entries().size());
                for (Entry entry : page.entries()) {
                    out.string(entry.key(), AdminOp.MAX_KEY_BYTES).id(entry.category()).u8(entry.value().type())
                            .u8(entry.flags());
                    AdminValue.writeBare(out, entry.value());
                    if (entry.value().type() == AdminValue.INT) {
                        out.i32(entry.min()).i32(entry.max());
                    } else if (entry.value().type() == AdminValue.ENUM) {
                        out.varint(entry.choices().size());
                        entry.choices().forEach(out::id);
                    }
                }
            }
            case AdminOp.SET, AdminOp.RELOAD -> {
                if (!(payload instanceof None)) {
                    throw new ProtocolException(Reason.BAD_VALUE, "set payload");
                }
            }
            case AdminOp.DIAGNOSTICS -> {
                if (payload instanceof Checks checks) {
                    out.u8(AdminOp.Diagnostics.CHECKS).varint(checks.checks().size());
                    checks.checks().forEach(c -> out.id(c.id()).u8(c.result()));
                } else {
                    Counters counters = (Counters) payload;
                    out.u8(AdminOp.Diagnostics.COUNTERS).varint(counters.counters().size());
                    counters.counters().forEach(c -> out.id(c.id()).i64(c.value()));
                }
            }
            default -> throw new ProtocolException(Reason.BAD_ENUM, "op " + op);
        }
    }

    static AdminPayload read(WireReader in, int op) {
        return switch (op) {
            case AdminOp.INFO -> new Info(asciiRead(in, MAX_VERSION_BYTES), in.id(),
                    asciiRead(in, MAX_MINECRAFT_BYTES), in.varint(), in.varint());
            case AdminOp.SCHEMA -> {
                int page = in.varint();
                int pageCount = in.varint();
                int count = in.count(MAX_ENTRIES, 6);
                List<Entry> entries = new java.util.ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    String key = in.string(AdminOp.MAX_KEY_BYTES);
                    NamespacedId category = in.id();
                    int type = in.u8();
                    int flags = in.u8();
                    AdminValue value = AdminValue.readBare(in, type);
                    int min = 0;
                    int max = 0;
                    List<NamespacedId> choices = List.of();
                    if (type == AdminValue.INT) {
                        min = in.i32();
                        max = in.i32();
                    } else if (type == AdminValue.ENUM) {
                        int n = in.count(MAX_CHOICES, 2);
                        List<NamespacedId> list = new java.util.ArrayList<>(n);
                        for (int j = 0; j < n; j++) {
                            list.add(in.id());
                        }
                        choices = list;
                    }
                    entries.add(new Entry(key, category, flags, value, min, max, choices));
                }
                yield new SchemaPage(page, pageCount, entries);
            }
            case AdminOp.SET, AdminOp.RELOAD -> new None();
            case AdminOp.DIAGNOSTICS -> {
                int kind = in.u8();
                if (kind == AdminOp.Diagnostics.CHECKS) {
                    int n = in.count(MAX_DIAGNOSTICS, 3);
                    List<Check> checks = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        checks.add(new Check(in.id(), in.u8()));
                    }
                    yield new Checks(checks);
                }
                if (kind == AdminOp.Diagnostics.COUNTERS) {
                    int n = in.count(MAX_DIAGNOSTICS, 10);
                    List<Counter> counters = new java.util.ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        counters.add(new Counter(in.id(), in.i64()));
                    }
                    yield new Counters(counters);
                }
                throw new ProtocolException(Reason.BAD_ENUM, "diagnostics kind " + kind);
            }
            default -> throw new ProtocolException(Reason.BAD_ENUM, "op " + op);
        };
    }

    private static String asciiRead(WireReader in, int max) {
        String value = in.string(max);
        ascii(value, max);
        return value;
    }
}
