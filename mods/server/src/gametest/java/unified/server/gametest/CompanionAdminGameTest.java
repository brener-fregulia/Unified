package unified.server.gametest;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.server.CompanionServer;
import unified.server.UnifiedServerFabric;

/**
 * {@code /unified} (SC7) through the real command dispatcher of a headless dedicated server: registration and the
 * namespaced fallback, the permission, console execution, local validation, live counters and unknown players.
 */
public class CompanionAdminGameTest {
    /** A command source that keeps every line sent to it. */
    static final class Capture implements CommandSource {
        final List<String> lines = new ArrayList<>();

        @Override
        public void sendSystemMessage(Component message) {
            lines.add(message.getString());
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    }

    static CommandSourceStack source(MinecraftServer server, Capture capture, PermissionSet permissions) {
        return server.createCommandSourceStack().withSource(capture).withPermission(permissions);
    }

    /** Runs {@code command} as the server console (full permissions) and returns its lines. */
    static List<String> console(GameTestHelper h, String command) {
        MinecraftServer server = h.getLevel().getServer();
        Capture capture = new Capture();
        server.getCommands().performPrefixedCommand(source(server, capture, LevelBasedPermissionSet.OWNER), command);
        // The real output, kept in the test log as an example for documentation and manual QA comparisons.
        CompanionServerGameTest.LOGGER.info("/{}:\n  {}", command, String.join("\n  ", capture.lines));
        return capture.lines;
    }

    static boolean has(List<String> lines, String text) {
        return lines.stream().anyMatch(l -> l.contains(text));
    }

    @GameTest
    public void commandAndNamespacedFallbackAreRegistered(GameTestHelper h) {
        var root = h.getLevel().getServer().getCommands().getDispatcher().getRoot();
        h.assertTrue(root.getChild("unified") != null, "/unified registered");
        h.assertTrue(root.getChild("unified_server:unified") != null, "/unified_server:unified registered");
        for (String sub : List.of("help", "status", "validate", "stats", "player")) {
            h.assertTrue(root.getChild("unified").getChild(sub) != null, "subcommand " + sub);
        }
        h.succeed();
    }

    @GameTest
    public void onlyAdministratorsMayRunIt(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        var node = server.getCommands().getDispatcher().getRoot().getChild("unified");
        h.assertFalse(node.canUse(source(server, new Capture(), PermissionSet.NO_PERMISSIONS)), "a player");
        h.assertFalse(node.canUse(source(server, new Capture(), LevelBasedPermissionSet.GAMEMASTER)), "level 2");
        h.assertTrue(node.canUse(source(server, new Capture(), LevelBasedPermissionSet.ADMIN)), "level 3");
        h.assertTrue(node.canUse(server.createCommandSourceStack()), "the console");

        Capture denied = new Capture();
        server.getCommands().performPrefixedCommand(source(server, denied, LevelBasedPermissionSet.GAMEMASTER),
                "unified status");
        h.assertFalse(has(denied.lines, "Unified Server Fabric"), "no report without permission: " + denied.lines);
        h.succeed();
    }

    @GameTest
    public void consoleStatusAndValidate(GameTestHelper h) {
        List<String> status = console(h, "unified status");
        h.assertTrue(status.getFirst().startsWith("Unified Server Fabric "), "version line: " + status);
        h.assertTrue(has(status, "Platform: Fabric dedicated server"), "platform: " + status);
        h.assertTrue(has(status, "Companion: enabled and running"), "enabled: " + status);
        h.assertTrue(has(status, "Protocol versions: 1"), "protocol: " + status);
        h.assertTrue(has(status, "Channel unified:companion: incoming registered, outgoing registered"),
                "channel: " + status);
        h.assertTrue(has(status, "Capabilities: unified:trial_spawner_cooldown (schema 1)"), "grants: " + status);
        h.assertTrue(has(status, "Request limits: "), "limits: " + status);

        List<String> validate = console(h, "unified_server:unified validate");
        h.assertTrue(has(validate, "[PASS] Provider trial_spawner_cooldown"), "provider: " + validate);
        h.assertTrue(has(validate, "[PASS] Runtime dependencies"), "dependencies: " + validate);
        h.assertTrue(has(validate, "[PASS] Incoming channel"), "incoming: " + validate);
        h.assertTrue(has(validate, " 0 FAIL"), "no failure: " + validate);
        h.assertTrue(has(validate, "no client connection was tested"), "no end-to-end claim: " + validate);
        h.succeed();
    }

    @GameTest
    public void statsAndPlayerReadTheRunningCompanion(GameTestHelper h) {
        CompanionServer running = UnifiedServerFabric.current();
        FakePlayer player = CompanionServerGameTest.player(h, "admin-stats", h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        int before = running.sessionCount();
        running.receive(player, Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND), bytes -> { });
        try {
            List<String> stats = console(h, "unified stats");
            h.assertTrue(has(stats, "Active sessions: " + (before + 1)), "sessions: " + stats);
            h.assertTrue(has(stats, "Queries: " + running.stats().queries()), "queries: " + stats);
        } finally {
            running.disconnect(player.getUUID());
        }
        h.assertValueEqual(List.of("No online player named nobody-here"), console(h, "unified player nobody-here"),
                "unknown player");
        h.assertTrue(has(console(h, "unified player"), "Usage: /unified player <name>"), "usage");
        h.assertTrue(has(console(h, "unified"), "/unified validate"), "help");
        h.succeed();
    }
}
