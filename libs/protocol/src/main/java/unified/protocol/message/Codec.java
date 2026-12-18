package unified.protocol.message;

import unified.protocol.admin.AdminCodec;
import unified.protocol.admin.AdminDetail;
import unified.protocol.admin.AdminStatus;
import unified.protocol.message.Message.AdminRequest;
import unified.protocol.message.Message.AdminResult;
import unified.protocol.message.Message.OfferChanged;
import unified.protocol.message.Message.SaAction;
import unified.protocol.message.Message.SaSpread;
import unified.protocol.message.Message.SaResult;
import unified.protocol.message.Message.SaState;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.message.Message.SchemaSet;
import unified.protocol.message.Message.Schemas;

import java.util.ArrayList;
import java.util.List;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.ProtocolLimits;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.TargetKind;
import unified.protocol.message.Message.Busy;
import unified.protocol.message.Message.Bye;
import unified.protocol.message.Message.Failure;
import unified.protocol.message.Message.Hello;
import unified.protocol.message.Message.Query;
import unified.protocol.message.Message.Result;
import unified.protocol.message.Message.VersionMismatch;
import unified.protocol.message.Message.Welcome;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * Encodes and decodes whole frames: one type byte, then the type's fields, nothing after them. Decoding checks the
 * frame size for its direction first, then the type and direction, then every field, and finally rejects trailing
 * bytes. Every failure is a {@link ProtocolException}; no other exception escapes for any input.
 */
public final class Codec {
    private Codec() {
    }

    /** Minimum encoded sizes, used to bound list counts by the bytes actually present. */
    private static final int MIN_GRANT_BYTES = 6;
    private static final int MIN_QUERY_ITEM_BYTES = 2;
    private static final int MIN_ANSWER_BYTES = 2;

    public static byte[] encode(Message message, Direction direction) {
        if (!message.type().allowed(direction)) {
            throw new ProtocolException(Reason.WRONG_DIRECTION, message.type() + " is not " + direction);
        }
        WireWriter out = new WireWriter(direction.maxFrameBytes());
        out.u8(message.type().code());
        switch (message) {
            case Hello hello -> out.varint(hello.minProtocol()).varint(hello.maxProtocol());
            case Welcome welcome -> {
                out.varint(welcome.protocol()).i64(welcome.sessionId()).varint(welcome.grants().size());
                for (Grant grant : welcome.grants()) {
                    out.id(grant.id()).varint(grant.schema()).u8(grant.kind().code());
                }
                ServerLimits limits = welcome.limits();
                out.varint(limits.requestsPerSecond()).varint(limits.burst()).varint(limits.maxQueryItems());
            }
            case VersionMismatch mismatch -> out.varint(mismatch.minProtocol()).varint(mismatch.maxProtocol());
            case Query query -> {
                out.varint(query.requestId()).id(query.dimension());
                writeTarget(out, query.target());
                out.varint(query.items().size());
                for (CapabilityQuery item : query.items()) {
                    out.varint(item.grantIndex());
                    writeRevision(out, item.known());
                }
            }
            case Result result -> {
                out.varint(result.requestId()).varint(result.answers().size());
                for (Answer answer : result.answers()) {
                    out.varint(answer.grantIndex()).u8(answer.status().code());
                    if (answer.status() == Status.OK) {
                        writeRevision(out, answer.revision());
                        out.bytes(answer.data(), ProtocolLimits.MAX_ANSWER_DATA);
                    }
                }
            }
            case Busy busy -> out.varint(busy.requestId()).varint(busy.retryAfterMillis());
            case Failure failure -> out.varint(failure.requestId()).u8(failure.code().code());
            case Bye bye -> {
            }
            case OfferChanged changed -> {
            }
            case Schemas schemas -> {
                out.varint(schemas.sets().size());
                for (SchemaSet set : schemas.sets()) {
                    out.varint(set.grantIndex()).varint(set.schemas().size());
                    set.schemas().forEach(out::varint);
                }
            }
            case AdminRequest request -> {
                out.varint(request.requestId());
                AdminCodec.writeOp(out, request.op());
            }
            case AdminResult result -> {
                out.varint(result.requestId()).u8(result.op()).u8(result.status().code()).i64(result.revision());
                if (result.detail() != null) {
                    out.u8(result.detail().code());
                }
                if (result.payload() != null) {
                    AdminCodec.writePayload(out, result.op(), result.payload());
                }
            }
            case SaStateRequest r -> out.varint(r.requestId()).u8(r.containerId()).varint(r.stateId()).u8(r.slot());
            case SaState r -> saAnswer(out, r.requestId(), r.status(), r.detail(), r.token(), r.stateId());
            case SaAction a -> out.varint(a.requestId()).i64(a.token()).u8(a.containerId()).varint(a.stateId())
                    .i32(a.cursor()).u8(a.op().code()).u8(a.slot()).u8(a.inner()).u8(a.other())
                    .u8(a.amount().code());
            case SaResult r -> saAnswer(out, r.requestId(), r.status(), r.detail(), r.token(), r.stateId());
            case SaSpread r -> {
                out.varint(r.requestId()).i64(r.token()).u8(r.containerId()).varint(r.stateId()).i32(r.cursor())
                        .u8(r.slot()).i32(r.cellMask()).u8(r.players().size());
                for (int p : r.players()) {
                    out.u8(p);
                }
            }
        }
        return out.toByteArray();
    }

    /**
     * @param from the direction the frame travelled; a frame type not allowed in it is rejected
     */
    public static Message decode(byte[] frame, Direction from) {
        if (frame == null || frame.length == 0) {
            throw new ProtocolException(Reason.TRUNCATED, "empty frame");
        }
        if (frame.length > from.maxFrameBytes()) {
            throw new ProtocolException(Reason.TOO_LARGE, frame.length + " > " + from.maxFrameBytes());
        }
        WireReader in = new WireReader(frame);
        int code = in.u8();
        MessageType type = MessageType.byCode(code);
        if (type == null) {
            throw new ProtocolException(Reason.UNKNOWN_TYPE, "0x" + Integer.toHexString(code));
        }
        if (!type.allowed(from)) {
            throw new ProtocolException(Reason.WRONG_DIRECTION, type + " is not " + from);
        }
        Message message = switch (type) {
            case HELLO -> new Hello(in.varint(), in.varint());
            case WELCOME -> {
                int protocol = in.varint();
                long session = in.i64();
                int count = in.count(ProtocolLimits.MAX_CAPABILITIES, MIN_GRANT_BYTES);
                List<Grant> grants = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    grants.add(new Grant(in.id(), in.varint(), TargetKind.byCode(in.u8())));
                }
                yield new Welcome(protocol, session, grants, new ServerLimits(in.varint(), in.varint(), in.varint()));
            }
            case VERSION_MISMATCH -> new VersionMismatch(in.varint(), in.varint());
            case QUERY -> {
                int requestId = in.varint();
                var dimension = in.id();
                Target target = readTarget(in);
                int count = in.count(ProtocolLimits.MAX_QUERY_ITEMS, MIN_QUERY_ITEM_BYTES);
                List<CapabilityQuery> items = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    items.add(new CapabilityQuery(in.varint(), readRevision(in)));
                }
                yield new Query(requestId, dimension, target, items);
            }
            case RESULT -> {
                int requestId = in.varint();
                int count = in.count(ProtocolLimits.MAX_QUERY_ITEMS, MIN_ANSWER_BYTES);
                List<Answer> answers = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    int index = in.varint();
                    Status status = Status.byCode(in.u8());
                    answers.add(status == Status.OK
                            ? Answer.ok(index, readRevision(in), in.bytes(ProtocolLimits.MAX_ANSWER_DATA))
                            : Answer.of(index, status));
                }
                yield new Result(requestId, answers);
            }
            case BUSY -> new Busy(in.varint(), in.varint());
            case FAILURE -> new Failure(in.varint(), FailureCode.byCode(in.u8()));
            case BYE -> new Bye();
            case OFFER_CHANGED -> new OfferChanged();
            case SCHEMAS -> {
                int count = in.count(Schemas.MAX_SETS, 2);
                List<SchemaSet> sets = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    int index = in.varint();
                    int n = in.count(SchemaSet.MAX_SCHEMAS, 1);
                    List<Integer> schemas = new ArrayList<>(n);
                    for (int j = 0; j < n; j++) {
                        schemas.add(in.varint());
                    }
                    sets.add(new SchemaSet(index, schemas));
                }
                yield new Schemas(sets);
            }
            case ADMIN_REQUEST -> new AdminRequest(in.varint(), AdminCodec.readOp(in));
            case ADMIN_RESULT -> {
                int requestId = in.varint();
                int op = in.u8();
                AdminStatus status = AdminStatus.byCode(in.u8());
                long revision = in.i64();
                AdminDetail detail = status == AdminStatus.INVALID ? AdminDetail.byCode(in.u8()) : null;
                yield new AdminResult(requestId, op, status, revision, detail,
                        status == AdminStatus.OK ? AdminCodec.readPayload(in, op) : null);
            }
            case SA_STATE_REQUEST -> new SaStateRequest(in.varint(), in.u8(), in.varint(), in.u8());
            case SA_STATE -> {
                int id = in.varint();
                var status = unified.protocol.shulker.ShulkerStatus.byCode(in.u8());
                int detail = status == unified.protocol.shulker.ShulkerStatus.INVALID ? in.u8() : 0;
                long token = status == unified.protocol.shulker.ShulkerStatus.OK ? in.i64() : 0;
                yield new SaState(id, status, detail, token, in.varint());
            }
            case SA_ACTION -> new SaAction(in.varint(), in.i64(), in.u8(), in.varint(), in.i32(),
                    unified.protocol.shulker.ShulkerOp.byCode(in.u8()), in.u8(), in.u8(), in.u8(),
                    unified.protocol.shulker.ShulkerAmount.byCode(in.u8()));
            case SA_SPREAD -> {
                int id = in.varint();
                long token = in.i64();
                int container = in.u8();
                int state = in.varint();
                int cursor = in.i32();
                int slot = in.u8();
                int mask = in.i32();
                int n = in.u8();
                if (n > unified.protocol.shulker.ShulkerAccessLimits.MAX_SPREAD_PLAYERS) {
                    throw new ProtocolException(Reason.BAD_VALUE, "shulker spread slots"); // before any allocation
                }
                java.util.List<Integer> players = new java.util.ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    players.add(in.u8());
                }
                yield new SaSpread(id, token, container, state, cursor, slot, mask, players);
            }
            case SA_RESULT -> {
                int id = in.varint();
                var status = unified.protocol.shulker.ShulkerStatus.byCode(in.u8());
                int detail = status == unified.protocol.shulker.ShulkerStatus.INVALID ? in.u8() : 0;
                long token = status == unified.protocol.shulker.ShulkerStatus.OK ? in.i64() : 0;
                yield new SaResult(id, status, detail, token, in.varint());
            }
        };
        in.end();
        return message;
    }

    private static void saAnswer(WireWriter out, int requestId, unified.protocol.shulker.ShulkerStatus status,
            int detail, long token, int stateId) {
        out.varint(requestId).u8(status.code());
        if (status == unified.protocol.shulker.ShulkerStatus.INVALID) {
            out.u8(detail);
        }
        if (status == unified.protocol.shulker.ShulkerStatus.OK) {
            out.i64(token);
        }
        out.varint(stateId);
    }

    private static void writeTarget(WireWriter out, Target target) {
        out.u8(target.kind().code());
        switch (target) {
            case Target.Block block -> out.i32(block.x()).i32(block.y()).i32(block.z()).id(block.blockType());
            case Target.Entity entity -> out.varint(entity.networkId()).uuid(entity.uuid()).id(entity.entityType());
        }
    }

    private static Target readTarget(WireReader in) {
        return switch (TargetKind.byCode(in.u8())) {
            case BLOCK -> new Target.Block(in.i32(), in.i32(), in.i32(), in.id());
            case ENTITY -> new Target.Entity(in.varint(), in.uuid(), in.id());
        };
    }

    private static void writeRevision(WireWriter out, Revision revision) {
        out.bool(revision.present());
        if (revision.present()) {
            out.i64(revision.value());
        }
    }

    private static Revision readRevision(WireReader in) {
        return in.bool() ? Revision.of(in.i64()) : Revision.NONE;
    }
}
