package unified.server.gametest;

import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import unified.protocol.negotiation.Extensions;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.Answer;
import unified.protocol.message.Status;
import unified.server.UnifiedServerFabric;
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
    private static final Identifier CHANNEL = Identifier.parse(ProtocolLimits.CHANNEL);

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
        h.assertTrue(config != null && config.getChild("get") != null, "config and config get registered");
        var set = config.getChild("set");
        var reload = root.getChild("reload");
        var admin = CompanionAdminGameTest.source(server, new CompanionAdminGameTest.Capture(),
                LevelBasedPermissionSet.ADMIN);
        var owner = CompanionAdminGameTest.source(server, new CompanionAdminGameTest.Capture(),
                LevelBasedPermissionSet.OWNER);
        h.assertTrue(config.canUse(admin), "level 3 reads the configuration");
        h.assertFalse(set.canUse(admin), "level 3 cannot change it");
        h.assertFalse(reload.canUse(admin), "level 3 cannot reload");
        h.assertTrue(set.canUse(owner) && reload.canUse(owner), "level 4 can");
        h.assertTrue(set.canUse(server.createCommandSourceStack()), "the console can");
        // The administrator gate sits on /unified itself (Brigadier checks each node on the path).
        h.assertFalse(root.canUse(CompanionAdminGameTest.source(server, new CompanionAdminGameTest.Capture(),
                PermissionSet.NO_PERMISSIONS)), "a player cannot read it");

        CompanionAdminGameTest.Capture denied = new CompanionAdminGameTest.Capture();
        server.getCommands().performPrefixedCommand(admin.withSource(denied), "unified config set limits.burst 2");
        h.assertValueEqual(8, UnifiedServerFabric.current().offer().limits().burst(), "unchanged by level 3");
        h.succeed();
    }

    @GameTest
    public void invalidValuesAndUnknownKeysAreRefused(GameTestHelper h) {
        h.assertTrue(has(console(h, "unified config set limits.burst 999"), "limits.burst must be from 1 to 64"),
                "range");
        h.assertTrue(has(console(h, "unified config set enabled yes"), "enabled must be true or false"), "type");
        h.assertTrue(has(console(h, "unified config set limits.nope 1"), "Unknown key limits.nope"), "unknown key");
        h.assertValueEqual(List.of("limits.burst", "  Current: 8", "  Type: integer",
                "  Default: 8", "  Accepted: 1 to 64"),
                console(h, "unified config get limits.burst"), "nothing changed");
        List<String> listing = console(h, "unified config");
        h.assertTrue(listing.getFirst().startsWith("Unified Server config (revision "), "listing: " + listing);
        h.assertValueEqual(List.of("General", "Providers", "Limits", "Diagnostics", "Updates"),
                List.of(listing.get(1), listing.get(3), listing.get(11), listing.get(18), listing.get(20)), "section order");
        h.assertTrue(listing.stream().allMatch(line -> line.length() <= 56 && !line.contains("§")),
                "short plain-text lines: " + listing);
        // Corrected in SA4.1: seven providers (TI-B1, TI-E1, SA3) and four limits, one continued on a second line.
        h.assertValueEqual(22, listing.size(), "header, five sections, fifteen keys and one continuation");
        h.succeed();
    }

    @GameTest
    public void aProviderDisabledLiveIsUnsupportedForAnOpenSession(GameTestHelper h) {
        CompanionServer running = UnifiedServerFabric.current();
        BlockPos pos = CompanionServerGameTest.coolingSpawner(h, false, 1200);
        FakePlayer player = CompanionServerGameTest.player(h, "live-provider", pos, 2);
        try {
            CompanionServerGameTest.hello(h, running, player);
            Answer before = CompanionServerGameTest.answer(h, CompanionServerGameTest.send(running, player,
                    CompanionServerGameTest.query(1, h.getLevel(), pos)));
            h.assertValueEqual(Status.OK, before.status(), "answered while on");

            List<String> off = console(h, "unified config set providers.trial_spawner_cooldown false");
            h.assertTrue(off.getFirst().startsWith("Config updated (revision "), "applied: " + off);
            h.assertValueEqual("providers.trial_spawner_cooldown: true -> false", off.get(1), "old and new");
            List<String> reload = console(h, "unified reload");
            h.assertValueEqual(List.of(off.getFirst().replace("Config updated", "Reloaded config"), "No changes"),
                    reload, "reload keeps the revision when unchanged");
            h.assertTrue(has(off, "answer UNSUPPORTED on the next query"), "effect stated: " + off);
            h.assertTrue(UnifiedServerFabric.current() == running, "same companion, session kept");
            Answer after = CompanionServerGameTest.answer(h, CompanionServerGameTest.send(running, player,
                    CompanionServerGameTest.query(2, h.getLevel(), pos)));
            h.assertValueEqual(Status.UNSUPPORTED, after.status(), "never answered from the old grant");
            h.assertValueEqual(List.of(unified.protocol.capability.EntityOwner.GRANT, unified.protocol.capability.BlockProgress.GRANT,
                    unified.protocol.capability.EntityTimers.GRANT, Extensions.OFFER_CHANGED,
                    Extensions.SCHEMAS, Extensions.ADMIN),
                    running.offer().enabled(), "not offered to new sessions");
        } finally {
            console(h, "unified config set providers.trial_spawner_cooldown true");
            running.disconnect(player.getUUID());
        }
        h.assertValueEqual(7, running.offer().enabled().size(), "restored (four providers, three SC9.2 extensions)");
        h.succeed();
    }

    @GameTest
    public void enabledRegistersAndUnregistersTheReceiverLive(GameTestHelper h) {
        CompanionServer before = UnifiedServerFabric.current();
        BlockPos pos = CompanionServerGameTest.coolingSpawner(h, false, 1200);
        FakePlayer player = CompanionServerGameTest.player(h, "live-enabled", pos, 2);
        CompanionServerGameTest.hello(h, before, player);
        try {
            List<String> off = console(h, "unified config set enabled false");
            h.assertTrue(has(off, "Companion disabled. All sessions ended (BYE)."), "disabled: " + off);
            h.assertTrue(UnifiedServerFabric.current() == null, "no companion while disabled");
            h.assertFalse(before.hasSession(player.getUUID()), "the open session was ended");
            h.assertFalse(ServerPlayNetworking.getGlobalReceivers().contains(CHANNEL), "receiver unregistered");
            h.assertTrue(has(console(h, "unified status"), "Companion: disabled by unified-server.json"), "status");
            h.assertTrue(has(console(h, "unified validate"), "[WARN] Companion: disabled"), "validate still works");
        } finally {
            List<String> on = console(h, "unified config set enabled true");
            h.assertTrue(has(on, "Connected players must reconnect"), "no live-discovery claim: " + on);
        }
        CompanionServer after = UnifiedServerFabric.current();
        h.assertTrue(after != null && after != before, "a new companion runs");
        h.assertTrue(ServerPlayNetworking.getGlobalReceivers().contains(CHANNEL), "receiver registered again");
        h.assertTrue(has(console(h, "unified status"), "Companion: enabled and running"), "running again");
        h.assertTrue(has(console(h, "unified validate"), " 0 FAIL"), "healthy again");
        h.succeed();
    }
}
