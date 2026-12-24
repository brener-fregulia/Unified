package unified.server.gametest;

import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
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
        h.assertTrue(index(first, Capabilities.ADMIN) >= 0, "unified:admin offered: " + first.grants());
        List<Message> replies = CompanionServerGameTest.send(companion, player, new Message.Schemas(List.of(
                new Message.SchemaSet(index(first, Capabilities.OFFER_CHANGED), List.of(1)),
                new Message.SchemaSet(index(first, Capabilities.ADMIN), List.of(1)))));
        h.assertTrue(replies.size() == 1 && replies.getFirst() instanceof Message.Welcome w
                && w.sessionId() == first.sessionId(), "regrant of the same session: " + replies);
        return (Message.Welcome) replies.getFirst();
    }

    static Message.AdminResult admin(GameTestHelper h, CompanionServer companion, FakePlayer player, int id,
            AdminOp op) {
        List<Message> replies = CompanionServerGameTest.send(companion, player, new Message.AdminRequest(id, op));
        h.assertTrue(replies.size() == 1 && replies.getFirst() instanceof Message.AdminResult, "RESULT " + replies);
        return (Message.AdminResult) replies.getFirst();
    }

    /**
     * A companion of its own with a manual clock (all game tests share tick 0, so the registered companion's global
     * budget is not this test's), with the production admin backend: real permissions and the server's LiveConfig.
     */
    static CompanionServer companion(GameTestHelper h, PermissionSet permissions) {
        return companion(h, permissions, new ManualClock());
    }

    static CompanionServer companion(GameTestHelper h, PermissionSet permissions, ManualClock clock) {
        CompanionServer companion = CompanionServerGameTest.companion(h, clock);
        // Fabric's FakePlayer ignores the ops list, so the test states the player's permission level; the production
        // predicates (unified:admin at level 3, unified:admin.config at level 4) decide.
        companion.attachAdmin(CompanionHost.instance().adminBackend(h.getLevel().getServer(),
                player -> player.createCommandSourceStack().withPermission(permissions)));
        return companion;
    }

    @GameTest
    public void aPlayerWithoutPermissionGetsInfoOnly(GameTestHelper h) {
        CompanionServer companion = companion(h, PermissionSet.NO_PERMISSIONS);
        FakePlayer player = CompanionServerGameTest.player(h, "admin-guest", h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        try {
            join(h, companion, player);
            Message.AdminResult info = admin(h, companion, player, 1, new AdminOp.Info());
            h.assertValueEqual(AdminStatus.OK, info.status(), "INFO is open");
            h.assertValueEqual(0L, info.revision(), "no revision without the read permission");
            AdminPayload.Info payload = (AdminPayload.Info) info.payload();
            h.assertValueEqual(CompanionHost.instance().platform(), payload.platform().toString(), "platform");
            h.assertValueEqual(AdminStatus.DENIED, admin(h, companion, player, 2, new AdminOp.Schema(0)).status(), "SCHEMA");
            h.assertValueEqual(AdminStatus.DENIED, admin(h, companion, player, 3, new AdminOp.Diagnostics(2)).status(),
                    "DIAGNOSTICS");
            h.assertValueEqual(AdminStatus.DENIED, admin(h, companion, player, 4,
                    new AdminOp.Set(0, "limits.burst", new AdminValue.Int(9))).status(), "SET");
        } finally {
            companion.disconnect(player.getUUID());
        }
        h.succeed();
    }

    @GameTest
    public void levelThreeReadsButCannotChange(GameTestHelper h) {
        CompanionServer companion = companion(h, LevelBasedPermissionSet.ADMIN);
        FakePlayer player = CompanionServerGameTest.player(h, "admin-reader", h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        try {
            join(h, companion, player);
            Message.AdminResult schema = admin(h, companion, player, 1, new AdminOp.Schema(0));
            h.assertValueEqual(AdminStatus.OK, schema.status(), "SCHEMA");
            h.assertTrue(((AdminPayload.SchemaPage) schema.payload()).entries().stream()
                    .noneMatch(e -> (e.flags() & AdminPayload.WRITABLE) != 0), "read-only at level 3");
            h.assertValueEqual(AdminStatus.OK, admin(h, companion, player, 2, new AdminOp.Diagnostics(1)).status(),
                    "CHECKS");
            h.assertValueEqual(AdminStatus.DENIED, admin(h, companion, player, 3,
                    new AdminOp.Set(schema.revision(), "limits.burst", new AdminValue.Int(9))).status(), "SET");
        } finally {
            companion.disconnect(player.getUUID());
        }
        h.succeed();
    }

    @GameTest
    public void anOperatorChangesTheLiveConfiguration(GameTestHelper h) {
        ManualClock clock = new ManualClock();
        CompanionServer companion = companion(h, LevelBasedPermissionSet.OWNER, clock);
        CompanionServer running = CompanionHost.current();
        var server = h.getLevel().getServer();
        FakePlayer player = CompanionServerGameTest.player(h, "admin-operator", h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        int burst = running.endpoint().offer().limits().burst();
        try {
            join(h, companion, player);
            Message.AdminResult info = admin(h, companion, player, 1, new AdminOp.Info());
            h.assertValueEqual(AdminStatus.OK, info.status(), "INFO");
            long revision = info.revision();
            Message.AdminResult schema = admin(h, companion, player, 2, new AdminOp.Schema(0));
            h.assertValueEqual(AdminStatus.OK, schema.status(), "SCHEMA for an operator: " + schema);
            AdminPayload.SchemaPage page = (AdminPayload.SchemaPage) schema.payload();
            h.assertTrue(page.entries().stream().allMatch(e -> (e.flags() & AdminPayload.WRITABLE) != 0),
                    "writable for an operator (level 4)");
            Message.AdminResult range = admin(h, companion, player, 3,
                    new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(1_000_000)));
            h.assertValueEqual(AdminDetail.RANGE, range.detail(), "out of range, nothing clamped");
            clock.advanceMillis(2_000); // the per-session request bucket: 2/s, burst 4
            h.assertValueEqual(AdminStatus.CONFLICT, admin(h, companion, player, 4,
                    new AdminOp.Set(revision + 5, "limits.burst", new AdminValue.Int(burst + 1))).status(), "stale");
            Message.AdminResult ok = admin(h, companion, player, 5,
                    new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(burst + 1)));
            h.assertValueEqual(AdminStatus.OK, ok.status(), "applied: " + ok);
            h.assertValueEqual(burst + 1, running.endpoint().offer().limits().burst(), "the running companion, live");
            clock.advanceMillis(1_000);
            h.assertValueEqual(ok, admin(h, companion, player, 5,
                    new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(burst + 1))), "duplicate replayed");
        } finally {
            companion.disconnect(player.getUUID());
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    "unified config set limits.burst " + burst);
        }
        h.assertValueEqual(burst, running.endpoint().offer().limits().burst(), "restored");
        h.succeed();
    }
}
