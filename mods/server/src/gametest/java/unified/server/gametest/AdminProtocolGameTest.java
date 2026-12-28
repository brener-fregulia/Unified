package unified.server.gametest;

import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;

import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import unified.protocol.Capabilities;
import unified.protocol.admin.AdminDetail;
import unified.protocol.admin.AdminOp;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.message.Message;
import unified.server.common.CompanionHost;
import unified.server.common.CompanionServer;

/**
 * SC9.2 on the dedicated Fabric server: typed administration through the registered companion, with the real
 * {@code unified:admin} / {@code unified:admin.config} permissions (op fallback levels 3 and 4) checked on every
 * request, and writes through the same LiveConfig, file and audit as {@code /unified config set}.
 */
public class AdminProtocolGameTest {
    private static int index(Message.Welcome welcome, unified.protocol.NamespacedId id) {
        for (int i = 0; i < welcome.grants().size(); i++) {
            if (welcome.grants().get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** HELLO, then SCHEMAS declaring offer_changed and admin; returns the regrant. */
    static Message.Welcome join(GameTestHelper h, CompanionServer companion, FakePlayer player) {
        Message.Welcome first = CompanionServerGameTest.hello(h, companion, player);
        assertTrue(h, index(first, Capabilities.ADMIN) >= 0, "unified:admin offered: " + first.grants());
        List<Message> replies = CompanionServerGameTest.send(companion, player, new Message.Schemas(List.of(
                new Message.SchemaSet(index(first, Capabilities.OFFER_CHANGED), List.of(1)),
                new Message.SchemaSet(index(first, Capabilities.ADMIN), List.of(1)))));
        assertTrue(h, replies.size() == 1 && replies.getFirst() instanceof Message.Welcome w
                && w.sessionId() == first.sessionId(), "regrant of the same session: " + replies);
        return (Message.Welcome) replies.getFirst();
    }

    static Message.AdminResult admin(GameTestHelper h, CompanionServer companion, FakePlayer player, int id,
            AdminOp op) {
        List<Message> replies = CompanionServerGameTest.send(companion, player, new Message.AdminRequest(id, op));
        assertTrue(h, replies.size() == 1 && replies.getFirst() instanceof Message.AdminResult, "RESULT " + replies);
        return (Message.AdminResult) replies.getFirst();
    }

    /**
     * A companion of its own with a manual clock (all game tests share tick 0, so the registered companion's global
     * budget is not this test's), with the production admin backend: real permissions and the server's LiveConfig.
     */
    static CompanionServer companion(GameTestHelper h, int permissions) {
        return companion(h, permissions, new ManualClock());
    }

    static CompanionServer companion(GameTestHelper h, int permissions, ManualClock clock) {
        CompanionServer companion = CompanionServerGameTest.companion(h, clock);
        // Fabric's FakePlayer ignores the ops list, so the test states the player's permission level; the production
        // predicates (unified:admin at level 3, unified:admin.config at level 4) decide.
        companion.attachAdmin(CompanionHost.instance().adminBackend(h.getLevel().getServer(),
                player -> EraOperators.with(player.createCommandSourceStack(), permissions)));
        return companion;
    }

    @GameTest
    public void aPlayerWithoutPermissionGetsInfoOnly(GameTestHelper h) {
        CompanionServer companion = companion(h, EraOperators.NONE);
        FakePlayer player = CompanionServerGameTest.player(h, "admin-guest",
                h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        try {
            join(h, companion, player);
            Message.AdminResult info = admin(h, companion, player, 1, new AdminOp.Info());
            assertValueEqual(h, AdminStatus.OK, info.status(), "INFO is open");
            assertValueEqual(h, 0L, info.revision(), "no revision without the read permission");
            AdminPayload.Info payload = (AdminPayload.Info) info.payload();
            assertValueEqual(h, CompanionHost.instance().platform(), payload.platform().toString(), "platform");
            assertValueEqual(h, AdminStatus.DENIED, admin(h, companion, player, 2, new AdminOp.Schema(0)).status(),
                    "SCHEMA");
            assertValueEqual(h, AdminStatus.DENIED, admin(h, companion, player, 3, new AdminOp.Diagnostics(2)).status(),
                    "DIAGNOSTICS");
            assertValueEqual(h, AdminStatus.DENIED, admin(h, companion, player, 4,
                    new AdminOp.Set(0, "limits.burst", new AdminValue.Int(9))).status(), "SET");
        } finally {
            companion.disconnect(player.getUUID());
        }
        h.succeed();
    }

    @GameTest
    public void levelThreeReadsButCannotChange(GameTestHelper h) {
        CompanionServer companion = companion(h, EraOperators.ADMIN);
        FakePlayer player = CompanionServerGameTest.player(h, "admin-reader",
                h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        try {
            join(h, companion, player);
            Message.AdminResult schema = admin(h, companion, player, 1, new AdminOp.Schema(0));
            assertValueEqual(h, AdminStatus.OK, schema.status(), "SCHEMA");
            assertTrue(h, ((AdminPayload.SchemaPage) schema.payload()).entries().stream()
                    .noneMatch(e -> (e.flags() & AdminPayload.WRITABLE) != 0), "read-only at level 3");
            assertValueEqual(h, AdminStatus.OK, admin(h, companion, player, 2, new AdminOp.Diagnostics(1)).status(),
                    "CHECKS");
            assertValueEqual(h, AdminStatus.DENIED, admin(h, companion, player, 3,
                    new AdminOp.Set(schema.revision(), "limits.burst", new AdminValue.Int(9))).status(), "SET");
        } finally {
            companion.disconnect(player.getUUID());
        }
        h.succeed();
    }

    @GameTest
    public void anOperatorChangesTheLiveConfiguration(GameTestHelper h) {
        ManualClock clock = new ManualClock();
        CompanionServer companion = companion(h, EraOperators.OWNER, clock);
        CompanionServer running = CompanionHost.current();
        var server = h.getLevel().getServer();
        FakePlayer player = CompanionServerGameTest.player(h, "admin-operator",
                h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        int burst = running.endpoint().offer().limits().burst();
        try {
            join(h, companion, player);
            Message.AdminResult info = admin(h, companion, player, 1, new AdminOp.Info());
            assertValueEqual(h, AdminStatus.OK, info.status(), "INFO");
            long revision = info.revision();
            Message.AdminResult schema = admin(h, companion, player, 2, new AdminOp.Schema(0));
            assertValueEqual(h, AdminStatus.OK, schema.status(), "SCHEMA for an operator: " + schema);
            AdminPayload.SchemaPage page = (AdminPayload.SchemaPage) schema.payload();
            assertTrue(h, page.entries().stream().allMatch(e -> (e.flags() & AdminPayload.WRITABLE) != 0),
                    "writable for an operator (level 4)");
            Message.AdminResult range = admin(h, companion, player, 3,
                    new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(1_000_000)));
            assertValueEqual(h, AdminDetail.RANGE, range.detail(), "out of range, nothing clamped");
            clock.advanceMillis(2_000); // the per-session request bucket: 2/s, burst 4
            assertValueEqual(h, AdminStatus.CONFLICT, admin(h, companion, player, 4,
                    new AdminOp.Set(revision + 5, "limits.burst", new AdminValue.Int(burst + 1))).status(), "stale");
            Message.AdminResult ok = admin(h, companion, player, 5,
                    new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(burst + 1)));
            assertValueEqual(h, AdminStatus.OK, ok.status(), "applied: " + ok);
            assertValueEqual(h, burst + 1, running.endpoint().offer().limits().burst(), "the running companion, live");
            clock.advanceMillis(1_000);
            assertValueEqual(h, ok, admin(h, companion, player, 5,
                    new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(burst + 1))), "duplicate replayed");
        } finally {
            companion.disconnect(player.getUUID());
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    "unified config set limits.burst " + burst);
        }
        assertValueEqual(h, burst, running.endpoint().offer().limits().burst(), "restored");
        h.succeed();
    }
}
