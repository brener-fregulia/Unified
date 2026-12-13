package unified.protocol.admin;

import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/** Public entry points for {@link unified.protocol.message.Codec}: the op and payload codecs are package-level. */
public final class AdminCodec {
    private AdminCodec() {
    }

    public static void writeOp(WireWriter out, AdminOp op) {
        AdminOp.write(out, op);
    }

    public static AdminOp readOp(WireReader in) {
        return AdminOp.read(in);
    }

    public static void writePayload(WireWriter out, int op, AdminPayload payload) {
        AdminPayload.write(out, op, payload);
    }

    public static AdminPayload readPayload(WireReader in, int op) {
        return AdminPayload.read(in, op);
    }
}
