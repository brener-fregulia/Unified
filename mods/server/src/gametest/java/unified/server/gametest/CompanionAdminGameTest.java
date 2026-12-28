package unified.server.gametest;

import static unified.server.gametest.Checks.assertFalse;
import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.server.common.CompanionServer;
import unified.server.common.CompanionHost;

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

    static CommandSourceStack source(MinecraftServer server, Capture capture, int permissions) {
        return EraOperators.with(server.createCommandSourceStack().withSource(capture), permissions);
    }

    /** Runs {@code command} as the server console (full permissions) and returns its lines. */
    static List<String> console(GameTestHelper h, String command) {
        MinecraftServer server = h.getLevel().getServer();
        Capture capture = new Capture();
        server.getCommands().performPrefixedCommand(source(server, capture, EraOperators.OWNER), command);
        // The real output, kept in the test log as an example for documentation and manual QA comparisons.
        CompanionServerGameTest.LOGGER.info("/{}:\n  {}", command, String.join("\n  ", capture.lines));
        return capture.lines;
    }

    static boolean has(List<String> lines, String text) {
        return lines.stream().anyMatch(l -> l.contains(text));
    }

    @GameTest
    public void commandAndNamespacedFallbackAreRegistered(GameTestHelper h) {
        var root = CommandTree.root();
        assertTrue(h, root.getChild("unified") != null, "/unified registered");
        assertTrue(h, root.getChild("unified_server:unified") != null, "/unified_server:unified registered");
        for (String sub : List.of("help", "status", "validate", "stats", "player")) {
            assertTrue(h, root.getChild("unified").getChild(sub) != null, "subcommand " + sub);
        }
        h.succeed();
    }

    @GameTest
    public void onlyAdministratorsMayRunIt(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        var node = CommandTree.root().getChild("unified");
        assertFalse(h, node.canUse(source(server, new Capture(), EraOperators.NONE)), "a player");
        assertFalse(h, node.canUse(source(server, new Capture(), EraOperators.GAMEMASTER)), "level 2");
        assertTrue(h, node.canUse(source(server, new Capture(), EraOperators.ADMIN)), "level 3");
        assertTrue(h, node.canUse(server.createCommandSourceStack()), "the console");

        Capture denied = new Capture();
        server.getCommands().performPrefixedCommand(source(server, denied, EraOperators.GAMEMASTER),
                "unified status");
        assertFalse(h, has(denied.lines, "Unified Server "), "no report without permission: " + denied.lines);
        h.succeed();
    }

    @GameTest
    public void consoleStatusAndValidate(GameTestHelper h) {
        List<String> status = console(h, "unified status");
        assertTrue(h, status.getFirst().startsWith(CompanionHost.instance().name() + " "), "version line: " + status);
        assertTrue(h, has(status,
                "Platform: " + CompanionHost.instance().name().substring("Unified Server ".length()) + " dedicated server"), "platform: " + status);
        assertTrue(h, has(status, "Companion: enabled and running"), "enabled: " + status);
        assertTrue(h, has(status, "Protocol versions: 1"), "protocol: " + status);
        assertTrue(h, has(status, "Channel unified:companion: incoming registered, outgoing registered"),
                "channel: " + status);
        assertTrue(h, has(status, "Capabilities: unified:trial_spawner_cooldown (schema 1)"), "grants: " + status);
        assertTrue(h, has(status, "Request limits: "), "limits: " + status);

        List<String> validate = console(h, "unified_server:unified validate");
        assertTrue(h, has(validate, "[PASS] Companion core"), "core: " + validate);
        assertTrue(h, has(validate, "[PASS] Runtime dependencies"), "dependencies: " + validate);
        assertTrue(h, has(validate, "[PASS] Incoming channel"), "incoming: " + validate);
        assertTrue(h, has(validate, " 0 FAIL"), "no failure: " + validate);
        assertTrue(h, has(validate, "no client connection was tested"), "no end-to-end claim: " + validate);
        h.succeed();
    }

    @GameTest
    public void statsAndPlayerReadTheRunningCompanion(GameTestHelper h) {
        CompanionServer running = CompanionHost.current();
        FakePlayer player = CompanionServerGameTest.player(h, "admin-stats",
                h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        int before = running.sessionCount();
        running.receive(player, Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND), bytes -> { });
        try {
            List<String> stats = console(h, "unified stats");
            assertTrue(h, has(stats, "Active sessions: " + (before + 1)), "sessions: " + stats);
            assertTrue(h, has(stats, "Queries: " + running.stats().queries()), "queries: " + stats);
        } finally {
            running.disconnect(player.getUUID());
        }
        assertValueEqual(h, List.of("No online player named nobody-here"), console(h, "unified player nobody-here"),
                "unknown player");
        assertTrue(h, has(console(h, "unified player"), "Usage: /unified player <name>"), "usage");
        assertTrue(h, has(console(h, "unified"), "/unified validate"), "help");
        h.succeed();
    }
}
