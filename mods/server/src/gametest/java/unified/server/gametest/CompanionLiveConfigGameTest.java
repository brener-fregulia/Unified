package unified.server.gametest;

import static unified.server.gametest.Checks.assertFalse;
import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;

import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import unified.protocol.negotiation.Extensions;
import unified.protocol.message.Answer;
import unified.protocol.message.Status;
import unified.server.common.CompanionHost;
import unified.server.common.CompanionServer;

/**
 * Live configuration (SC9.1) through the real command dispatcher of a headless dedicated server: the configuration
 * permission (level 4 fallback), strict refusals, a provider disabled under an open session, and {@code enabled}
 * registering and unregistering the channel's receiver at run time.
 *
 * <p>These tests change the running companion's shared configuration, so each one restores it before returning; the
 * game-test framework runs test functions one at a time on the server thread, so no other test sees the change.
 */
public class CompanionLiveConfigGameTest {

    private static List<String> console(GameTestHelper h, String command) {
        return CompanionAdminGameTest.console(h, command);
    }

    private static boolean has(List<String> lines, String text) {
        return CompanionAdminGameTest.has(lines, text);
    }

    @GameTest
    public void changingNeedsTheConfigurationPermission(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        var root = CommandTree.root().getChild("unified");
        var config = root.getChild("config");
        assertTrue(h, config != null && config.getChild("get") != null, "config and config get registered");
        var set = config.getChild("set");
        var reload = root.getChild("reload");
        var admin = CompanionAdminGameTest.source(server, new CompanionAdminGameTest.Capture(),
                EraOperators.ADMIN);
        var owner = CompanionAdminGameTest.source(server, new CompanionAdminGameTest.Capture(),
                EraOperators.OWNER);
        assertTrue(h, config.canUse(admin), "level 3 reads the configuration");
        assertFalse(h, set.canUse(admin), "level 3 cannot change it");
        assertFalse(h, reload.canUse(admin), "level 3 cannot reload");
        assertTrue(h, set.canUse(owner) && reload.canUse(owner), "level 4 can");
        assertTrue(h, set.canUse(server.createCommandSourceStack()), "the console can");
        // The administrator gate sits on /unified itself (Brigadier checks each node on the path).
        assertFalse(h, root.canUse(CompanionAdminGameTest.source(server, new CompanionAdminGameTest.Capture(),
                EraOperators.NONE)), "a player cannot read it");

        CompanionAdminGameTest.Capture denied = new CompanionAdminGameTest.Capture();
        server.getCommands().performPrefixedCommand(admin.withSource(denied), "unified config set limits.burst 2");
        assertValueEqual(h, 8, CompanionHost.current().offer().limits().burst(), "unchanged by level 3");
        h.succeed();
    }

    @GameTest
    public void invalidValuesAndUnknownKeysAreRefused(GameTestHelper h) {
        assertTrue(h, has(console(h, "unified config set limits.burst 999"), "limits.burst must be from 1 to 64"),
                "range");
        assertTrue(h, has(console(h, "unified config set enabled yes"), "enabled must be true or false"), "type");
        assertTrue(h, has(console(h, "unified config set limits.nope 1"), "Unknown key limits.nope"), "unknown key");
        assertValueEqual(h, List.of("limits.burst", "  Current: 8", "  Type: integer",
                "  Default: 8", "  Accepted: 1 to 64"),
                console(h, "unified config get limits.burst"), "nothing changed");
        List<String> listing = console(h, "unified config");
        assertTrue(h, listing.getFirst().startsWith("Unified Server config (revision "), "listing: " + listing);
        assertValueEqual(h, List.of("General", "Providers", "Limits", "Diagnostics", "Updates"),
                List.of(listing.get(1), listing.get(3), listing.get(11), listing.get(18), listing.get(20)),
                        "section order");
        assertTrue(h, listing.stream().allMatch(line -> line.length() <= 56 && !line.contains("§")),
                "short plain-text lines: " + listing);
        // Corrected in SA4.1: seven providers (TI-B1, TI-E1, SA3) and four limits, one continued on a second line.
        assertValueEqual(h, 22, listing.size(), "header, five sections, fifteen keys and one continuation");
        h.succeed();
    }

    @GameTest
    public void aProviderDisabledLiveIsUnsupportedForAnOpenSession(GameTestHelper h) {
        CompanionServer running = CompanionHost.current();
        BlockPos pos = CompanionServerGameTest.coolingSpawner(h, false, 1200);
        FakePlayer player = CompanionServerGameTest.player(h, "live-provider", pos, 2);
        // Other tests of the same tick ask the same companion; on a slow machine they spend its time budget.
        String budget = "unified config set limits.max_tick_micros ";
        int usual = unified.protocol.server.CompanionConfig.defaults().maxTickMicros();
        console(h, budget + unified.protocol.server.CompanionConfig.MAX_MICROS);
        try {
            CompanionServerGameTest.hello(h, running, player);
            Answer before = CompanionServerGameTest.answer(h, CompanionServerGameTest.send(running, player,
                    CompanionServerGameTest.query(1, h.getLevel(), pos)));
            assertValueEqual(h, Status.OK, before.status(), "answered while on");

            List<String> off = console(h, "unified config set providers.trial_spawner_cooldown false");
            assertTrue(h, off.getFirst().startsWith("Config updated (revision "), "applied: " + off);
            assertValueEqual(h, "providers.trial_spawner_cooldown: true -> false", off.get(1), "old and new");
            List<String> reload = console(h, "unified reload");
            assertValueEqual(h, List.of(off.getFirst().replace("Config updated", "Reloaded config"), "No changes"),
                    reload, "reload keeps the revision when unchanged");
            assertTrue(h, has(off, "answer UNSUPPORTED on the next query"), "effect stated: " + off);
            assertTrue(h, CompanionHost.current() == running, "same companion, session kept");
            Answer after = CompanionServerGameTest.answer(h, CompanionServerGameTest.send(running, player,
                    CompanionServerGameTest.query(2, h.getLevel(), pos)));
            assertValueEqual(h, Status.UNSUPPORTED, after.status(), "never answered from the old grant");
            assertValueEqual(h, List.of(unified.protocol.capability.EntityOwner.GRANT,
                    unified.protocol.capability.BlockProgress.GRANT,
                    unified.protocol.capability.EntityTimers.GRANT, Extensions.OFFER_CHANGED,
                    Extensions.SCHEMAS, Extensions.ADMIN),
                    running.offer().enabled(), "not offered to new sessions");
        } finally {
            console(h, "unified config set providers.trial_spawner_cooldown true");
            running.disconnect(player.getUUID());
            console(h, budget + usual);
        }
        assertValueEqual(h, 7, running.offer().enabled().size(), "restored (four providers, three SC9.2 extensions)");
        h.succeed();
    }

    @GameTest
    public void enabledRegistersAndUnregistersTheReceiverLive(GameTestHelper h) {
        CompanionServer before = CompanionHost.current();
        BlockPos pos = CompanionServerGameTest.coolingSpawner(h, false, 1200);
        FakePlayer player = CompanionServerGameTest.player(h, "live-enabled", pos, 2);
        CompanionServerGameTest.hello(h, before, player);
        try {
            List<String> off = console(h, "unified config set enabled false");
            assertTrue(h, has(off, "Companion disabled. All sessions ended (BYE)."), "disabled: " + off);
            assertTrue(h, CompanionHost.current() == null, "no companion while disabled");
            assertFalse(h, before.hasSession(player.getUUID()), "the open session was ended");
            assertFalse(h, CompanionHost.instance().receiving(), "receiver unregistered");
            assertTrue(h, has(console(h, "unified status"), "Companion: disabled by unified-server.json"), "status");
            assertTrue(h, has(console(h, "unified validate"), "[WARN] Companion: disabled"), "validate still works");
        } finally {
            List<String> on = console(h, "unified config set enabled true");
            assertTrue(h, has(on, "Connected players must reconnect"), "no live-discovery claim: " + on);
        }
        CompanionServer after = CompanionHost.current();
        assertTrue(h, after != null && after != before, "a new companion runs");
        assertTrue(h, CompanionHost.instance().receiving(), "receiver registered again");
        assertTrue(h, has(console(h, "unified status"), "Companion: enabled and running"), "running again");
        assertTrue(h, has(console(h, "unified validate"), " 0 FAIL"), "healthy again");
        h.succeed();
    }
}
