package unified.protocol;

import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerDetail;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerStatus;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import unified.protocol.capability.BlockProgress;
import unified.protocol.capability.EntityOwner;
import unified.protocol.capability.EntityTimers;
import unified.protocol.admin.AdminDetail;
import unified.protocol.admin.AdminOp;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.negotiation.Extensions;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.message.Status;
import unified.protocol.time.TimedSnapshot;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

/**
 * Byte-level interoperability vectors (src/test/resources/unified/protocol/vectors-v1.txt), produced by an encoder
 * written independently of this codec. Every valid vector must encode to exactly its bytes and decode back to an
 * equal message; every invalid vector must be rejected with the listed reason. Future Fabric and Paper adapter tests
 * reuse the same file.
 */
class VectorsTest {
    record Vector(boolean valid, String name, String direction, String reason, byte[] bytes) {
    }

    static List<Vector> vectors() throws IOException {
        List<Vector> vectors = new ArrayList<>();
        try (var in = new BufferedReader(new InputStreamReader(
                VectorsTest.class.getResourceAsStream("vectors-v1.txt"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                String[] f = line.split(" ");
                boolean valid = f[0].equals("valid");
                String hex = valid ? f[3] : f[4];
                vectors.add(new Vector(valid, f[1], f[2], valid ? null : f[3],
                        hex.equals("-") ? new byte[0] : HexFormat.of().parseHex(hex)));
            }
        }
        return vectors;
    }

    static final Grant COOLDOWN = new Grant(Capabilities.TRIAL_SPAWNER_COOLDOWN, 1, TargetKind.BLOCK);
    // The ids reserved by SC1 and retired by TI-O1 stay in this frame vector: a WELCOME may carry ids a client does
    // not know, and the bytes are unchanged.
    static final Grant OWNER = new Grant(NamespacedId.parse("unified:tame_owner"), 1, TargetKind.ENTITY);
    static final Grant OWNER_NAME = new Grant(NamespacedId.parse("unified:owner_name"), 1, TargetKind.ENTITY);

    static byte[] snapshot(TimedSnapshot snapshot) {
        WireWriter out = new WireWriter(64);
        snapshot.write(out);
        return out.toByteArray();
    }

    static final Map<String, Object> EXPECTED = Map.ofEntries(
            Map.entry("sa_state_request", new Message.SaStateRequest(9, 3, 300, 12)),
            Map.entry("sa_state_ok", new Message.SaState(9, ShulkerStatus.OK, 0, 0x0102030405060708L, 300)),
            Map.entry("sa_state_stale", new Message.SaState(9, ShulkerStatus.STALE, 0, 0, 301)),
            Map.entry("sa_action_extract", new Message.SaAction(10, -2L, 3, 301, -123456, ShulkerOp.EXTRACT, 12, 4, 0,
                    ShulkerAmount.HALF)),
            Map.entry("sa_action_quick_in", new Message.SaAction(11, 7L, 0, 32767, 0, ShulkerOp.QUICK_MOVE_IN, 40,
                    ShulkerAccessLimits.AUTO_SLOT, 9, ShulkerAmount.ALL)),
            // SA3.4 single-item transfers (extension unified:shulker_single_transfer, Q-SA33-1).
            Map.entry("sa_action_single_in", new Message.SaAction(11, 7L, 0, 32767, 0, ShulkerOp.QUICK_MOVE_IN, 40,
                    255, 9, ShulkerAmount.ONE)),
            Map.entry("sa_action_single_in_cell", new Message.SaAction(11, 7L, 0, 32767, 0, ShulkerOp.QUICK_MOVE_IN, 40,
                    4, 9, ShulkerAmount.ONE)),
            Map.entry("sa_action_single_out", new Message.SaAction(11, 7L, 0, 32767, 0, ShulkerOp.QUICK_MOVE_OUT, 40,
                    4, 9, ShulkerAmount.ONE)),
            Map.entry("sa_swap_hotbar", new Message.SaAction(11, 7L, 0, 32767, 0, ShulkerOp.SWAP_PLAYER, 40, 4, 3,
                    ShulkerAmount.ALL)),
            Map.entry("sa_swap_offhand", new Message.SaAction(11, 7L, 0, 32767, 0, ShulkerOp.SWAP_PLAYER, 40, 4, 40,
                    ShulkerAmount.ALL)),
            Map.entry("sa_spread_mixed", new Message.SaSpread(12, 7L, 0, 32767, 0, 40, 0b101, List.of(10, 11))),
            Map.entry("sa_spread_cells", new Message.SaSpread(12, 7L, 0, 32767, 0, 40, 0b11, List.of())),
            Map.entry("sa_spread_last_cell", new Message.SaSpread(12, 7L, 0, 32767, 0, 255, 1 << 26, List.of(0))),
            Map.entry("sa_result_ok", new Message.SaResult(10, ShulkerStatus.OK, 0, Long.MAX_VALUE, 302)),
            Map.entry("sa_result_invalid", new Message.SaResult(10, ShulkerStatus.INVALID, ShulkerDetail.NOT_ALLOWED, 0,
                    301)),
            Map.entry("sa_result_fault", new Message.SaResult(10, ShulkerStatus.FAULT, 0, 0, 305)),
            Map.entry("hello_v1", new Message.Hello(1, 1)),
            Map.entry("hello_range", new Message.Hello(1, 3)),
            Map.entry("query_block", new Message.Query(7, NamespacedId.parse("minecraft:overworld"),
                    new Target.Block(-12, 64, 300, NamespacedId.parse("minecraft:trial_spawner")),
                    List.of(new CapabilityQuery(0, Revision.NONE),
                            new CapabilityQuery(2, Revision.of(0x0123456789ABCDEFL))))),
            Map.entry("query_entity", new Message.Query(300, NamespacedId.parse("minecraft:the_nether"),
                    new Target.Entity(1234, UUID.fromString("12345678-9abc-def0-1122-334455667788"),
                            NamespacedId.parse("minecraft:horse")),
                    List.of(new CapabilityQuery(1, Revision.NONE)))),
            Map.entry("bye_serverbound", new Message.Bye()),
            Map.entry("welcome", new Message.Welcome(1, 0x1122334455667788L, List.of(COOLDOWN, OWNER, OWNER_NAME),
                    new ServerLimits(4, 8, 8))),
            Map.entry("version_mismatch", new Message.VersionMismatch(2, 3)),
            Map.entry("result_mixed", new Message.Result(7, List.of(
                    Answer.ok(0, Revision.of(-1),
                            snapshot(new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, 123456789, 600, false))),
                    Answer.of(2, Status.NOT_MODIFIED),
                    Answer.of(3, Status.UNSUPPORTED),
                    Answer.of(1, Status.DENIED),
                    Answer.of(4, Status.UNAVAILABLE)))),
            Map.entry("busy", new Message.Busy(7, 250)),
            Map.entry("failure", new Message.Failure(0, FailureCode.MALFORMED)),
            Map.entry("bye_clientbound", new Message.Bye()),
            Map.entry("offer_changed", new Message.OfferChanged()),
            Map.entry("schemas", new Message.Schemas(List.of(new Message.SchemaSet(5, List.of(1)),
                    new Message.SchemaSet(6, List.of(1, 2))))),
            Map.entry("welcome_extensions", new Message.Welcome(1, 0x1122334455667788L,
                    List.of(Extensions.OFFER_CHANGED, Extensions.SCHEMAS, Extensions.ADMIN),
                    new ServerLimits(4, 8, 8))),
            Map.entry("admin_info", new Message.AdminRequest(1, new AdminOp.Info())),
            Map.entry("admin_schema", new Message.AdminRequest(2, new AdminOp.Schema(0))),
            Map.entry("admin_set_int", new Message.AdminRequest(3, new AdminOp.Set(7, "limits.burst",
                    new AdminValue.Int(16)))),
            Map.entry("admin_set_bool", new Message.AdminRequest(4, new AdminOp.Set(7, "providers.entity_timers",
                    new AdminValue.Bool(false)))),
            Map.entry("admin_reload", new Message.AdminRequest(5, new AdminOp.Reload(7))),
            Map.entry("admin_diagnostics", new Message.AdminRequest(6, new AdminOp.Diagnostics(2))),
            Map.entry("admin_unknown_op", new Message.AdminRequest(300, new AdminOp.Unknown(9))),
            Map.entry("admin_result_info", new Message.AdminResult(1, 1, AdminStatus.OK, 0, null,
                    new AdminPayload.Info("26.3.0-alpha.1", NamespacedId.of("unified", "fabric"), "26.3", 1, 1))),
            Map.entry("admin_result_schema", new Message.AdminResult(2, 2, AdminStatus.OK, 7, null,
                    new AdminPayload.SchemaPage(0, 1, List.of(
                            new AdminPayload.Entry("enabled", NamespacedId.of("unified", "general"), 3,
                                    new AdminValue.Bool(true), 0, 0, List.of()),
                            new AdminPayload.Entry("limits.burst", NamespacedId.of("unified", "limits"), 3,
                                    new AdminValue.Int(8), 1, 64, List.of()))))),
            Map.entry("admin_result_set_ok", new Message.AdminResult(3, 3, AdminStatus.OK, 8, null,
                    new AdminPayload.None())),
            Map.entry("admin_result_conflict", Message.AdminResult.of(4, 3, AdminStatus.CONFLICT, 8)),
            Map.entry("admin_result_invalid", new Message.AdminResult(5, 3, AdminStatus.INVALID, 7,
                    AdminDetail.RANGE, null)),
            Map.entry("admin_result_denied", Message.AdminResult.of(6, 3, AdminStatus.DENIED, 0)),
            Map.entry("admin_result_counters", new Message.AdminResult(6, 5, AdminStatus.OK, 7, null,
                    new AdminPayload.Counters(List.of(new AdminPayload.Counter(NamespacedId.of("unified", "queries"),
                            42))))),
            Map.entry("admin_result_checks", new Message.AdminResult(7, 5, AdminStatus.OK, 7, null,
                    new AdminPayload.Checks(List.of(new AdminPayload.Check(NamespacedId.of("unified", "protocol"),
                            0))))),
            Map.entry("timed_snapshot_frozen",
                    new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, -5, Integer.MAX_VALUE, true)),
            Map.entry("cooldown_cooling", TrialSpawnerCooldown.coolingDown(1000, 1600, false)),
            Map.entry("cooldown_idle", TrialSpawnerCooldown.notCoolingDown()),
            Map.entry("shulker_empty", ShulkerBoxSummary.empty()),
            Map.entry("shulker_mixed", new ShulkerBoxSummary(27, 3, 80, 55, NamespacedId.parse("minecraft:dirt"),
                    NamespacedId.parse("minecraft:stone"))),
            Map.entry("entity_owner_none", EntityOwner.none()),
            Map.entry("entity_owner_unnamed", new EntityOwner(true,
                    UUID.fromString("12345678-9abc-def0-1122-334455667788"), null)),
            Map.entry("entity_owner_named", new EntityOwner(true,
                    UUID.fromString("12345678-9abc-def0-1122-334455667788"), "Alex")),
            Map.entry("block_progress_furnace_cooking", new BlockProgress.Furnace(snap(1500, false), 1600,
                    snap(150, false), 200)),
            Map.entry("block_progress_furnace_idle", new BlockProgress.Furnace(null, 0, null, 0)),
            Map.entry("block_progress_brewing", new BlockProgress.Brewing(17, snap(300, true), 400)),
            Map.entry("block_progress_hive", new BlockProgress.Hive(2, 3)),
            Map.entry("block_progress_comparator", new BlockProgress.Comparator(15)),
            Map.entry("block_progress_lectern", new BlockProgress.Lectern(2, 5)),
            Map.entry("block_progress_lectern_empty", new BlockProgress.Lectern(0, 0)),
            Map.entry("entity_timers_none", EntityTimers.none()),
            Map.entry("entity_timers_baby", new EntityTimers(snap(24000, false), null, null, null, null, -1, false)),
            Map.entry("entity_timers_locked", new EntityTimers(null, null, null, null, null, -1, true)),
            Map.entry("entity_timers_parent", new EntityTimers(null, snap(6000, false), snap(600, true), null,
                    snap(300, false), -1, false)),
            Map.entry("entity_timers_converting", new EntityTimers(null, null, null, snap(3600, false), null, -1,
                    false)),
            Map.entry("entity_timers_villager", new EntityTimers(null, null, null, null, null, 2, false)),
            Map.entry("shulker_full_same", new ShulkerBoxSummary(27, 27, 1728, 10_000,
                    NamespacedId.parse("minecraft:stone"), NamespacedId.parse("minecraft:stone"))));

    static TimedSnapshot snap(int remaining, boolean frozen) {
        return new TimedSnapshot(TimedSnapshot.Clock.LEVEL_GAME_TIME, 1000, remaining, frozen);
    }

    static Object decode(Vector v) {
        if (v.direction().equals("ENTITY_TIMERS")) {
            return EntityTimers.decode(v.bytes());
        }
        if (v.direction().equals("BLOCK_PROGRESS")) {
            return BlockProgress.decode(v.bytes());
        }
        if (v.direction().equals("ENTITY_OWNER")) {
            return EntityOwner.decode(v.bytes());
        }
        if (v.direction().equals("SHULKER_SUMMARY")) {
            return ShulkerBoxSummary.decode(v.bytes());
        }
        if (v.direction().equals("TRIAL_SPAWNER_COOLDOWN")) {
            return TrialSpawnerCooldown.decode(v.bytes());
        }
        if (v.direction().equals("DATA")) {
            WireReader in = new WireReader(v.bytes());
            TimedSnapshot snapshot = TimedSnapshot.read(in);
            in.end();
            return snapshot;
        }
        return Codec.decode(v.bytes(), Direction.valueOf(v.direction()));
    }

    static byte[] encode(Vector v, Object value) {
        if (value instanceof TrialSpawnerCooldown cooldown) {
            return cooldown.encode();
        }
        if (value instanceof EntityOwner owner) {
            return owner.encode();
        }
        if (value instanceof EntityTimers timers) {
            return timers.encode();
        }
        if (value instanceof BlockProgress progress) {
            return progress.encode();
        }
        if (value instanceof ShulkerBoxSummary summary) {
            return summary.encode();
        }
        if (value instanceof TimedSnapshot snapshot) {
            return snapshot(snapshot);
        }
        return Codec.encode((Message) value, Direction.valueOf(v.direction()));
    }

    @TestFactory
    List<DynamicTest> validVectorsRoundTripByteForByte() throws IOException {
        List<DynamicTest> tests = new ArrayList<>();
        for (Vector v : vectors()) {
            if (v.valid()) {
                tests.add(DynamicTest.dynamicTest(v.name(), () -> {
                    Object expected = EXPECTED.get(v.name());
                    assertTrue(expected != null, "no Java value for vector " + v.name());
                    assertArrayEquals(v.bytes(), encode(v, expected), "encoding");
                    assertEquals(expected, decode(v), "decoding");
                }));
            }
        }
        return tests;
    }

    @TestFactory
    List<DynamicTest> invalidVectorsAreRejectedWithTheirReason() throws IOException {
        List<DynamicTest> tests = new ArrayList<>();
        for (Vector v : vectors()) {
            if (!v.valid()) {
                tests.add(DynamicTest.dynamicTest(v.name(), () -> {
                    ProtocolException e = assertThrows(ProtocolException.class, () -> decode(v));
                    assertEquals(ProtocolException.Reason.valueOf(v.reason()), e.reason(), e.getMessage());
                }));
            }
        }
        return tests;
    }

    @Test
    void everyExpectedValueHasAVector() throws IOException {
        long valid = vectors().stream().filter(Vector::valid).count();
        assertEquals(EXPECTED.size(), valid);
    }
}
