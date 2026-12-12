package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;

/**
 * AT3 over a real loopback TCP connection to Fabric's in-process dedicated server, which runs in the PO-authorized
 * fixture directory. Adds to the SC2 dedicated checks: query suppression, frozen ticks, console and player
 * administration (permission levels, command tree, chat presentation), live configuration with audit and file
 * persistence, flood and low-limit recovery, live disable and enable, reconnect, disconnect cleanup and a server restart.
 * Also: the vanilla client's {@code /unified player} state and Unified Client's last-seen fallback without a companion.
 */
final class FabricTcpScenario {
    private static final Pattern QUERIES = Pattern.compile("Queries: (\\d+), answers: (\\d+), busy responses: (\\d+)");
    private static final Pattern DROPPED = Pattern.compile("Frames dropped: (\\d+), ignored: (\\d+)");
    private static final Pattern SUMMARY = Pattern.compile("Summary: \\d+ PASS, \\d+ WARN, 0 FAIL");
    private static final int FLOOD = 2_000;

    private final ServerRuntimeGameTest test;
    private final ClientGameTestContext ctx;

    FabricTcpScenario(ServerRuntimeGameTest test) {
        this.test = test;
        this.ctx = test.ctx;
    }

    /** SC8-02 and SC7-03 in singleplayer with both production JARs: one companion, its diagnostics. */
    void integratedDiagnostics() {
        List<String> status = console("unified status");
        has(status, "Companion: enabled and running", "integrated status");
        has(status, "Providers: trial_spawner_cooldown on, shulker_summary off for remote players; on for this"
                + " integrated server's host", "integrated status: Shulker state");
        validate("integrated");
        String name = playerName();
        List<String> player = console("unified player " + name);
        if (test.qol) {
            has(player, name + ": negotiated Unified session", "integrated player");
        } else {
            check(player.stream().anyMatch(l -> l.startsWith(name + ": no Unified session; no HELLO received")),
                    "integrated client without Unified: " + player);
        }
        List<String> namespaced = console("unified_server:unified stats");
        check(!namespaced.isEmpty() && namespaced.getFirst().startsWith("Unified Server Fabric statistics"),
                "namespaced label works: " + namespaced);
        long startup = LogCapture.lines().stream().filter(l -> l.contains("Unified Server Fabric")
                && l.contains("enabled")).count();
        LOGGER.info("[server-runtime] integrated diagnostics; start-up lines captured after init: {}", startup);
    }

    /** With the first connection still open. */
    void connected() {
        if (test.qol && test.companion) {
            querySuppression();
            frozenTicks();
            consoleDiagnostics();
            liveConfiguration();
            playerPermissions();
            floodAndLimits();
            disableAndEnable();
        } else if (test.qol) {
            lastSeenFallback();
        } else {
            vanillaClientState();
        }
    }

    /** After the first connection was closed, the server still running. */
    void afterDisconnect(TestDedicatedServerContext dedicated) {
        if (!test.companion) {
            return;
        }
        ctx.waitTicks(10);
        check(test.server.computeOnServer(s -> CompanionProbe.sessions()) == 0,
                "dedicated: the disconnect removed the session");
        if (!test.qol) {
            return;
        }
        // Reconnect: the provider enabled live is offered to the new session (§15.3), and the default
        // trial-spawner provider answers again.
        try (TestDedicatedServerConnection connection = dedicated.connect()) {
            connection.waitForChunksRender();
            test.setUp();
            ctx.waitTicks(40);
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "reconnect: negotiated again");
            check(test.server.computeOnServer(s -> CompanionProbe.sessions()) == 1, "reconnect: one session");
            test.shulker("reconnect", true);
            // SC8-04 (3): a locked box shows no contents at all.
            test.server.runCommand("data merge block 0 100 2 {lock:{items:\"minecraft:diamond\"}}");
            ctx.waitTicks(40);
            check(test.lines().stream().noneMatch(l -> l.startsWith("Contents")),
                    "locked box: no contents, " + test.lines());
            test.coolingSpawner(2_400);
            int seconds = test.waitForExact("reconnect");
            check(seconds > 60 && seconds <= 120, "reconnect: exact cooldown, was " + seconds);
            ctx.takeScreenshot("at3-fabric-reconnected");
        }
        ctx.waitTicks(10);
        check(test.server.computeOnServer(s -> CompanionProbe.sessions()) == 0, "second disconnect: no session");
    }

    /** A new dedicated server in the same fixture after the first one stopped. */
    void afterRestart(TestDedicatedServerContext restarted) {
        check(restarted.computeOnServer(s -> CompanionProbe.sessions()) == 0, "restart: a fresh companion");
        try (TestDedicatedServerConnection connection = restarted.connect()) {
            connection.waitForChunksRender();
            test.setUp();
            ctx.waitTicks(40);
            check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "restart: negotiated");
            check(ctx.computeOnClient(mc -> QolProbe.hasShulkerGrant()), "restart: the saved opt-in still applies");
            test.coolingSpawner(1_200);
            check(test.waitForExact("restart") <= 60, "restart: exact cooldown");
            String file = read(configFile());
            check(file.contains("\"shulker_summary\": true") && file.contains("\"note\""),
                    "restart: the saved file kept the change and the unknown key: " + file);
        }
        ctx.waitTicks(10);
        check(restarted.computeOnServer(s -> CompanionProbe.sessions()) == 0, "restart: disconnect cleanup");
    }

    // ---- Companion and Unified Client ----

    private void querySuppression() {
        test.coolingSpawner(36_000);
        test.waitForExact("suppression");
        long before = queries();
        test.server.runCommand("setblock 0 100 2 stone");
        ctx.waitTicks(60);
        check(queries() == before, "stone: no query, sent " + (queries() - before));
        test.server.runCommand("setblock 0 100 2 air");
        test.server.runCommand("summon minecraft:pig 0.5 100 2.5 {NoAI:1b,Silent:1b,Tags:[\"at3\"]}");
        ctx.waitTicks(60);
        check(queries() == before, "pig: no query, sent " + (queries() - before));
        test.server.runCommand("kill @e[type=minecraft:pig,tag=at3]");
        test.server.runCommand("setblock 0 100 2 grass_block");
        ctx.waitTicks(60);
        check(queries() == before, "grass: no query, sent " + (queries() - before));
        test.server.runCommand("setblock 0 100 2 air");
    }

    private void frozenTicks() {
        test.coolingSpawner(6_000);
        test.waitForExact("freeze");
        test.server.runCommand("tick freeze");
        check(test.waitForLine("Cooldown paused, ", 20 * 15), "frozen ticks shown as paused: " + test.lines());
        test.server.runCommand("tick unfreeze");
        test.waitForExact("unfreeze");
    }

    private void consoleDiagnostics() {
        List<String> status = console("unified status");
        check(status.getFirst().startsWith("Unified Server Fabric "), "status heading: " + status);
        has(status, "Companion: enabled and running", "status");
        has(status, "Active sessions: 1", "status");
        has(status, "Providers: trial_spawner_cooldown on, shulker_summary off (default; opt-in)", "status");
        validate("dedicated");
        check(QUERIES.matcher(String.join("\n", console("unified stats"))).find(), "stats counters");
        String name = playerName();
        String uuid = ctx.computeOnClient(mc -> mc.player.getUUID().toString());
        List<String> player = console("unified player " + name);
        has(player, name + ": negotiated Unified session", "player");
        has(player, "Protocol: 1", "player");
        check(player.stream().anyMatch(l -> l.startsWith("Granted capabilities: ")
                && l.contains("unified:trial_spawner_cooldown")), "granted capabilities: " + player);
        check(player.stream().noneMatch(l -> l.contains(uuid)), "no UUID in the player view");
        has(console("unified player Nobody"), "No online player named Nobody", "absent player");
        check(console("unified_server:unified stats").getFirst().startsWith("Unified Server Fabric statistics"),
                "namespaced label");
        check(console("unified config").getFirst().startsWith("Unified Server config (revision "), "config listing");
    }

    /** SC9.1-01 and SC9.1-05 (refusals) from the console, audit lines from the server log. */
    private void liveConfiguration() {
        Path file = configFile();
        LogCapture.clear();
        List<String> set = console("unified config set providers.shulker_summary true");
        check(set.getFirst().startsWith("Config updated (revision "), "set applied: " + set);
        has(set, "providers.shulker_summary: false -> true", "set change line");
        check(LogCapture.lines().stream().anyMatch(l -> l.startsWith("INFO Unified Server configuration revision ")
                && l.contains("providers.shulker_summary false -> true by console via console")),
                "audit line: " + LogCapture.lines());
        check(read(file).contains("\"shulker_summary\": true"), "saved: " + read(file));
        check(Files.exists(file.resolveSibling(file.getFileName() + ".bak")), ".bak written");
        check(!Files.exists(file.resolveSibling(file.getFileName() + ".tmp")), "no .tmp left");
        // An open session is not offered a provider enabled later (§15.3).
        check(!ctx.computeOnClient(mc -> QolProbe.hasShulkerGrant()), "open session keeps its grants");

        String burst = config("limits.burst");
        List<String> refused = console("unified config set limits.burst 99");
        check(refused.stream().anyMatch(l -> l.contains("1") && l.contains("64")), "refused with range: " + refused);
        check(config("limits.burst").equals(burst), "refused value not applied");

        // A hand edit with an unknown key and a new value, then reload.
        String edited = read(file).replaceFirst("\\{", "{\n  \"note\": \"mine\",")
                .replaceFirst("\"requests_per_second\": \\d+", "\"requests_per_second\": 2");
        write(file, edited);
        List<String> reload = console("unified reload");
        check(reload.getFirst().startsWith("Reloaded config (revision "), "reload applied: " + reload);
        has(reload, "Kept note (not used by this version)", "reload unknown key");
        check(config("limits.requests_per_second").equals("2"), "reloaded value");
        check(read(file).contains("\"note\": \"mine\""), "the file keeps the unknown key");

        // Invalid JSON: reload refused, the running configuration unchanged, the file untouched.
        String good = read(file);
        write(file, "{ broken");
        List<String> broken = console("unified reload");
        check(broken.stream().anyMatch(l -> l.contains("is not valid JSON") && l.contains("nothing changed")),
                "broken file refused: " + broken);
        check(config("limits.requests_per_second").equals("2"), "running configuration unchanged");
        check(read(file).equals("{ broken"), "file untouched");
        write(file, good);
        check(console("unified reload").contains("No changes"), "restored file: no changes");
        console("unified config set limits.requests_per_second " + defaultOf("limits.requests_per_second"));

        // Provider off live: the open session gets UNSUPPORTED and the client falls back to client-only lines.
        console("unified config set providers.trial_spawner_cooldown false");
        test.coolingSpawner(36_000);
        ctx.waitTicks(60);
        test.expectLine("State: Cooling down", "provider off");
        check(test.lines().stream().noneMatch(l -> l.startsWith("Cooldown ends")), "provider off: no time "
                + test.lines());
        console("unified config set providers.trial_spawner_cooldown true");
    }

    /** SC7-02-like over the network and SC9.1-06: tree, refusals, chat presentation, an audit line naming the player. */
    private void playerPermissions() {
        String name = playerName();
        setLevel(name, null);
        ctx.waitFor(mc -> !hasNode(mc, "unified"), 200);
        ChatCapture.clear();
        send("unified status");
        ctx.waitFor(mc -> !ChatCapture.messages().isEmpty(), 200);
        check(ChatCapture.texts().stream().noneMatch(l -> l.contains("Companion:")), "non-operator: nothing reported");

        setLevel(name, LevelBasedPermissionSet.ADMIN);
        ctx.waitFor(mc -> hasNode(mc, "unified"), 200);
        check(ctx.computeOnClient(mc -> !hasNode(mc, "unified", "config", "set") && !hasNode(mc, "unified", "reload")),
                "level 3: set and reload not offered");
        ChatCapture.clear();
        send("unified config");
        ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.startsWith("  log_rejections")), 200);
        List<Component> listing = ChatCapture.messages();
        check(bold(listing, "General") && bold(listing, "Limits") && !bold(listing, "  enabled = true | boolean | "
                + "default true"), "bold section headings only: " + ChatCapture.texts());
        ChatCapture.clear();
        send("unified validate");
        ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> SUMMARY.matcher(t).find()), 200);
        check(ChatCapture.messages().stream().filter(c -> c.getString().startsWith("[PASS]"))
                .allMatch(c -> TextColor.fromLegacyFormat(ChatFormatting.GREEN).equals(c.getStyle().getColor())),
                "PASS lines are green");
        String burst = config("limits.burst");
        send("unified config set limits.burst 4");
        ctx.waitTicks(20);
        check(config("limits.burst").equals(burst), "level 3 cannot change the configuration");

        setLevel(name, LevelBasedPermissionSet.OWNER);
        ctx.waitFor(mc -> hasNode(mc, "unified", "config", "set"), 200);
        LogCapture.clear();
        ChatCapture.clear();
        send("unified config set limits.burst 4");
        ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.startsWith("Config updated")), 200);
        check(config("limits.burst").equals("4"), "level 4 changed the configuration");
        check(LogCapture.lines().stream().anyMatch(l -> l.contains("limits.burst " + burst + " -> 4 by " + name)
                && l.endsWith("via command")), "audit names the player: " + LogCapture.lines());
        console("unified config set limits.burst " + burst);
        setLevel(name, null);
        ctx.waitFor(mc -> !hasNode(mc, "unified"), 200);
        ctx.takeScreenshot("at3-fabric-admin-chat");
    }

    /** SC3-03 and SC9.1-03 (5) functionally: a flood and very low limits never disconnect; defaults answer again. */
    private void floodAndLimits() {
        long[] before = counters();
        ctx.runOnClient(mc -> {
            for (int i = 1; i <= FLOOD; i++) {
                ClientPlayNetworking.send(new RawFrame(Codec.encode(new Message.Query(2_000_000 + i,
                        NamespacedId.parse("minecraft:overworld"), new Target.Block(0, 100, 2,
                        NamespacedId.parse("minecraft:trial_spawner")),
                        List.of(new CapabilityQuery(0, Revision.NONE))), Direction.SERVERBOUND)));
            }
            for (int i = 0; i < 50; i++) {
                ClientPlayNetworking.send(new RawFrame(new byte[] {(byte) 0x7F, 1, 2, 3, (byte) i}));
            }
        });
        ctx.waitTicks(40);
        check(ctx.computeOnClient(mc -> mc.player != null && mc.level != null), "flood: still connected");
        long[] after = counters();
        check(after[2] - before[2] <= 10, "flood: bounded BUSY replies, " + (after[2] - before[2]));
        check(after[3] - before[3] >= FLOOD - 50, "flood: dropped unread, " + (after[3] - before[3]));
        test.coolingSpawner(4_800);
        int recovered = test.waitForExact("after flood");
        check(recovered > 180 && recovered <= 240, "answered again after the flood, was " + recovered);

        String rps = config("limits.requests_per_second");
        String tick = config("limits.requests_per_tick");
        console("unified config set limits.requests_per_second 1");
        console("unified config set limits.requests_per_tick 1");
        for (int i = 0; i < 6; i++) {
            test.coolingSpawner(1_200 + 200L * i);
            check(test.waitForLine("State: Cooling down", 40), "client-only line always shown under low limits");
        }
        check(ctx.computeOnClient(mc -> mc.player != null && mc.level != null), "low limits: still connected");
        LOGGER.info("[server-runtime] low limits: counters {}", (Object) counters());
        console("unified config set limits.requests_per_second " + rps);
        console("unified config set limits.requests_per_tick " + tick);
        ctx.waitTicks(40);
        test.coolingSpawner(3_600);
        int restored = test.waitForExact("limits restored");
        check(restored > 120 && restored <= 180, "exact cooldown with the restored limits, was " + restored);
    }

    /** SC9.1-02: live disable ends the session with BYE; enabling asks players to reconnect (checked after reconnect). */
    private void disableAndEnable() {
        List<String> off = console("unified config set enabled false");
        has(off, "Companion disabled. All sessions ended (BYE).", "disable");
        ctx.waitFor(mc -> QolProbe.session() == null, 200);
        test.coolingSpawner(36_000);
        ctx.waitTicks(40);
        test.expectLine("State: Cooling down", "disabled");
        check(test.lines().stream().noneMatch(l -> l.startsWith("Cooldown ends")), "disabled: client-only");
        has(console("unified status"), "Active sessions: 0", "disabled status");
        List<String> on = console("unified config set enabled true");
        has(on, "Companion enabled. Connected players must reconnect.", "enable");
        ctx.waitTicks(40);
        check(ctx.computeOnClient(mc -> mc.player != null && mc.level != null), "never kicked");
        boolean session = ctx.computeOnClient(mc -> QolProbe.session() != null);
        LOGGER.info("[server-runtime] after live enable without reconnecting, session {} (observation only)",
                session);
    }

    // ---- Unified Client without a companion; a client without Unified ----

    /** SC8-06 (1), TI-AC-13: no session, then the box opened through the real use key shows last-seen contents. */
    private void lastSeenFallback() {
        check(ctx.computeOnClient(mc -> QolProbe.session()) == null, "no companion: no session");
        test.server.runCommand("setblock 0 100 2 shulker_box{Items:[{Slot:0b,id:\"minecraft:dirt\",count:16}]}");
        ctx.waitTicks(20);
        check(test.lines().stream().noneMatch(l -> l.startsWith("Contents")), "not opened: no contents");
        openAndCloseTarget(ctx);
        check(test.waitForLine("Contents as last seen", 100), "last seen after opening: " + test.lines());
        ctx.takeScreenshot("at3-fabric-last-seen");
        test.server.runCommand("setblock 0 100 2 air");
    }

    /** SC2-02, SC3-01 (3): the server reports no HELLO and no queries for a client without Unified. */
    private void vanillaClientState() {
        String name = playerName();
        List<String> player = console("unified player " + name);
        check(player.stream().anyMatch(l -> l.startsWith(name + ": no Unified session; no HELLO received")),
                "vanilla client: " + player);
        check(String.join("\n", console("unified stats")).contains("Queries: 0, answers: 0"), "no queries");
    }

    static void openAndCloseTarget(ClientGameTestContext ctx) {
        ctx.getInput().pressKey(options -> options.keyUse);
        ctx.waitFor(mc -> mc.gui.screen() instanceof ShulkerBoxScreen, 200);
        ctx.takeScreenshot("at3-shulker-opened");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitFor(mc -> mc.gui.screen() == null, 100);
    }

    // ---- helpers ----

    private List<String> console(String command) {
        List<String> lines = test.server.computeOnServer(s -> ConsoleCommands.run(s, command));
        LOGGER.info("[server-runtime] console /{} -> {}", command, lines);
        return lines;
    }

    private void validate(String where) {
        List<String> validate = console("unified validate");
        check(validate.stream().anyMatch(l -> SUMMARY.matcher(l).matches()), where + ": validate 0 FAIL " + validate);
        check(validate.stream().anyMatch(l -> l.startsWith("Local checks only")), where + ": local checks note");
    }

    private String config(String key) {
        return value(console("unified config get " + key), "  Current: ");
    }

    private String defaultOf(String key) {
        return value(console("unified config get " + key), "  Default: ");
    }

    private static String value(List<String> lines, String prefix) {
        return lines.stream().filter(l -> l.startsWith(prefix)).map(l -> l.substring(prefix.length())).findFirst()
                .orElseThrow(() -> new AssertionError("no " + prefix.strip() + " in " + lines));
    }

    private long queries() {
        return test.server.computeOnServer(s -> CompanionProbe.queries());
    }

    /** queries, answers, busy, dropped. */
    private long[] counters() {
        String stats = String.join("\n", console("unified stats"));
        Matcher q = QUERIES.matcher(stats);
        Matcher d = DROPPED.matcher(stats);
        check(q.find() && d.find(), "stats: " + stats);
        return new long[] {Long.parseLong(q.group(1)), Long.parseLong(q.group(2)), Long.parseLong(q.group(3)),
                Long.parseLong(d.group(1))};
    }

    private String playerName() {
        return ctx.computeOnClient(mc -> mc.getUser().getName());
    }

    private void setLevel(String name, LevelBasedPermissionSet level) {
        test.server.runOnServer(s -> {
            ServerPlayer player = s.getPlayerList().getPlayerByName(name);
            check(player != null, "online: " + name);
            s.getPlayerList().deop(player.nameAndId());
            if (level != null) {
                s.getPlayerList().op(player.nameAndId(), Optional.of(level), Optional.of(false));
            }
            s.getPlayerList().sendPlayerPermissionLevel(player);
        });
    }

    private void send(String command) {
        ctx.runOnClient(mc -> mc.getConnection().sendCommand(command));
    }

    private static boolean hasNode(Minecraft mc, String... path) {
        if (mc.getConnection() == null) {
            return false;
        }
        var node = (com.mojang.brigadier.tree.CommandNode<?>) mc.getConnection().getCommands().getRoot();
        for (String name : path) {
            node = node.getChild(name);
            if (node == null) {
                return false;
            }
        }
        return true;
    }

    private static boolean bold(List<Component> messages, String text) {
        return messages.stream().anyMatch(c -> c.getString().equals(text) && c.getStyle().isBold());
    }

    private static void has(List<String> lines, String expected, String where) {
        check(lines.contains(expected), where + ": \"" + expected + "\" in " + lines);
    }

    static Path configFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("unified-server.json");
    }

    static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    static void write(Path path, String text) {
        try {
            Files.writeString(path, text);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }
}
