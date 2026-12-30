package unified.server.runtimetest;

import unified.client.era.ClientEra;
import unified.test.era.EraData;
import unified.test.era.TestEra;
import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

/**
 * AT3 over a real loopback TCP connection to a Fabric dedicated server running in its own JVM (AT3.1) in the
 * PO-authorized fixture directory, driven only through its console. Adds to the SC2 dedicated checks: query suppression, frozen ticks, console and player
 * administration (permission levels, command tree, chat presentation), live configuration with audit and file
 * persistence, flood and low-limit recovery, live disable and enable, reconnect, disconnect cleanup, and a real process
 * restart that must load the configuration and ops.json changed on disk while the server was stopped.
 * Also: the vanilla client's {@code /unified player} state and Unified Client's last-seen fallback without a companion.
 */
final class FabricTcpScenario {
    private static final Pattern QUERIES = Pattern.compile("Queries: (\\d+), answers: (\\d+), busy responses: (\\d+)");
    private static final Pattern DROPPED = Pattern.compile("Frames dropped: (\\d+), ignored: (\\d+)");
    private static final Pattern SUMMARY = Pattern.compile("Summary: \\d+ PASS, \\d+ WARN, 0 FAIL");
    private static final int FLOOD = 2_000;

    private final ServerRuntimeGameTest test;
    private final ClientGameTestContext ctx;
    /** The player's offline name and UUID, captured while connected (for ops.json while the server is down). */
    private String player;
    private String uuid;
    /** The burst value written to the file while the server was stopped. */
    private static final String STOPPED_BURST = "7";

    /** The product's name on the server's loader; the client is always Fabric. */
    private static final String PRODUCT = "Unified Server " + switch (System.getProperty("unified_server.test.loader", "")) {
        case "neoforge" -> "NeoForge";
        case "forge" -> "Forge";
        default -> "Fabric";
    };

    FabricTcpScenario(ServerRuntimeGameTest test) {
        this.test = test;
        this.ctx = test.ctx;
    }

    /** SC8-02 and SC7-03 in singleplayer with both production JARs: one companion, its diagnostics. */
    void integratedDiagnostics() {
        List<String> status = console("unified status");
        has(status, "Companion: enabled and running", "integrated status");
        has(status, "Providers: trial_spawner_cooldown on, shulker_summary off for remote players; on for this"
                + " integrated server's host, entity_owner on (names on), block_progress on, entity_timers on, shulker_access off",
                "integrated status: provider states");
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
        check(!namespaced.isEmpty() && namespaced.getFirst().startsWith(PRODUCT + " statistics"),
                "namespaced label works: " + namespaced);
        long startup = LogCapture.lines().stream().filter(l -> l.contains("Unified Server Fabric")
                && l.contains("enabled")).count();
        LOGGER.info("[server-runtime] integrated diagnostics; start-up lines captured after init: {}", startup);
    }

    /** With the first connection still open. */
    void connected() {
        player = playerName();
        uuid = ctx.computeOnClient(mc -> mc.player.getUUID().toString());
        if (test.qol && test.companion) {
            querySuppression();
            OwnerScenario.run(ctx, test.side::command, test::lines, "fabric");
            ProgressScenario.run(ctx, test.side::command, test::lines, "fabric", false);
            TimersScenario.run(ctx, test.side::command, test::lines, "fabric");
            frozenTicks();
            consoleDiagnostics();
            liveConfiguration();
            playerPermissions();
            AdminProtocolScenario.run(ctx, test.side::command, this::console, this::config, test.process::mark,
                    this::audit, playerName(), "fabric");
            ServerSettingsUiScenario.operator(ctx, test.side::command, this::config, this::console, playerName(),
                    "fabric"); // SC9.3
            floodAndLimits();
            disableAndEnable();
        } else if (test.qol) {
            lastSeenFallback();
            inventorySortAbsent();
        } else {
            vanillaClientState();
        }
    }

    /** After the first connection was closed, the server still running. */
    void afterDisconnect(int port) {
        if (!test.companion) {
            return;
        }
        check(sessionsBecome(0), "dedicated: the disconnect removed the session");
        if (!test.qol) {
            return;
        }
        // Reconnect: the provider enabled live is offered to the new session (§15.3), and the default
        // trial-spawner provider answers again.
        test.connect(port);
        test.setUp();
        ctx.waitTicks(40);
        check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "reconnect: negotiated again");
        check(sessionsBecome(1), "reconnect: one session");
        test.shulker("reconnect", true);
        // SC8-04 (3): a locked box shows no contents at all.
        test.side.command("data merge block 0 100 2 " + EraData.lock("minecraft:diamond"));
        // The game drops a lock written in another version's format without a word.
        List<String> box = console("data get block 0 100 2");
        check(box.stream().anyMatch(l -> l.matches("(?s).*\\b[Ll]ock: .*")), "locked box: the lock was saved, " + box);
        ctx.waitTicks(40);
        check(test.lines().stream().noneMatch(l -> l.startsWith("Contents")), "locked box: no contents, " + test.lines());
        test.coolingSpawner(2_400);
        int seconds = test.waitForExact("reconnect");
        check(seconds > 60 && seconds <= 120, "reconnect: exact cooldown, was " + seconds);
        ctx.takeScreenshot("at3-fabric-reconnected");
        ServerSettingsUiScenario.disable(ctx, test.side::command, this::console, player, "fabric"); // SC9.3
        test.disconnect();
        check(sessionsBecome(0), "second disconnect: no session");
    }

    /**
     * The server process has stopped: an administrator edits the configuration file by hand (a new burst, the unknown
     * key kept) and gives the player permission level 3 in ops.json. Only a new process can pick these up.
     */
    void whileStopped(Path dir) {
        Path file = dir.resolve("config").resolve("unified-server.json");
        String saved = read(file);
        check(saved.contains("\"shulker_summary\": true") && saved.contains("\"note\""),
                "stopped: the file kept the live change and the unknown key: " + saved);
        check(!Files.exists(file.resolveSibling(file.getFileName() + ".tmp")), "stopped: no .tmp left");
        write(file, saved.replaceFirst("\"burst\": \\d+", "\"burst\": " + STOPPED_BURST));
        write(dir.resolve("ops.json"), "[{\"uuid\": \"" + uuid + "\", \"name\": \"" + player
                + "\", \"level\": 3, \"bypassesPlayerLimit\": false}]\n");
    }

    /** A new server process in the same fixture after the first one stopped. */
    void afterRestart(int port) {
        check(test.side.sessions() == 0, "restart: a fresh companion");
        check(config("limits.burst").equals(STOPPED_BURST), "restart: the hand-edited file was loaded");
        check(config("providers.shulker_summary").equals("true"), "restart: the saved opt-in was loaded");
        test.connect(port);
        test.setUp();
        ctx.waitTicks(40);
        check(ctx.computeOnClient(mc -> QolProbe.session()) != null, "restart: negotiated");
        check(ctx.computeOnClient(mc -> QolProbe.hasShulkerGrant()), "restart: the saved opt-in applies");
        test.coolingSpawner(1_200);
        check(test.waitForExact("restart") <= 60, "restart: exact cooldown");
        levelThree();
        ServerSettingsUiScenario.reader(ctx, "fabric"); // SC9.3: level 3 reads, never edits
        check(read(configFile()).contains("\"note\""), "restart: the unknown key is still kept");
        test.disconnect();
        check(sessionsBecome(0), "restart: disconnect cleanup");
    }

    // ---- Companion and Unified Client ----

    private void querySuppression() {
        test.coolingSpawner(36_000);
        test.waitForExact("suppression");
        long before = queries();
        test.side.command("setblock 0 100 2 stone");
        ctx.waitTicks(60);
        check(queries() == before, "stone: no query, sent " + (queries() - before));
        test.side.command("setblock 0 100 2 air");
        test.side.command("summon minecraft:husk 0.5 100 2.5 {NoAI:1b,Silent:1b,Tags:[\"at3\"]}");
        ctx.waitTicks(60);
        check(queries() == before, "husk (no owner, no timers): no query, sent " + (queries() - before));
        test.side.command("kill @e[type=minecraft:husk,tag=at3]");
        test.side.command("setblock 0 100 2 grass_block");
        ctx.waitTicks(60);
        check(queries() == before, "grass: no query, sent " + (queries() - before));
        test.side.command("setblock 0 100 2 air");
    }

    private void frozenTicks() {
        test.coolingSpawner(6_000);
        test.waitForExact("freeze");
        test.side.command("tick freeze");
        check(test.waitForLine("Cooldown paused, ", 20 * 15), "frozen ticks shown as paused: " + test.lines());
        test.side.command("tick unfreeze");
        // The paused answer is revalidated when it ages out (10 s TTL plus grace), so wait longer than that.
        test.waitForExact("unfreeze", 20 * 25);
    }

    private void consoleDiagnostics() {
        List<String> status = console("unified status");
        check(status.getFirst().startsWith(PRODUCT + " "), "status heading: " + status);
        has(status, "Companion: enabled and running", "status");
        has(status, "Active sessions: 1", "status");
        has(status, "Providers: trial_spawner_cooldown on, shulker_summary off (default; opt-in), entity_owner on"
                + " (names on), block_progress on, entity_timers on, shulker_access off", "status");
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
        check(console("unified_server:unified stats").getFirst().startsWith(PRODUCT + " statistics"),
                "namespaced label");
        check(console("unified config").getFirst().startsWith("Unified Server config (revision "), "config listing");
    }

    /** SC9.1-01 and SC9.1-05 (refusals) from the console, audit lines from the server log. */
    private void liveConfiguration() {
        Path file = configFile();
        int log = test.process.mark();
        List<String> set = console("unified config set providers.shulker_summary true");
        check(set.getFirst().startsWith("Config updated (revision "), "set applied: " + set);
        has(set, "providers.shulker_summary: false -> true", "set change line");
        check(audit(log).stream().anyMatch(l -> l.contains("providers.shulker_summary false -> true by console via"
                + " console")), "audit line: " + audit(log));
        check(read(file).contains("\"shulker_summary\": true"), "saved: " + read(file));
        check(Files.exists(file.resolveSibling(file.getFileName() + ".bak")), ".bak written");
        check(!Files.exists(file.resolveSibling(file.getFileName() + ".tmp")), "no .tmp left");
        // SC9.2: the open session hears OFFER_CHANGED and renegotiates, so the provider enabled later is granted.
        ctx.waitFor(mc -> QolProbe.hasShulkerGrant(), 200);
        check(ctx.computeOnClient(mc -> QolProbe.offerChanges()) >= 1, "renegotiated after OFFER_CHANGED");

        // UPD2: off by default; without a production key the running server says so and asks nothing.
        has(console("unified status"), "Updates: not checked (updates.check is off)", "update check off by default");
        int checkLog = test.process.mark();
        console("unified config set updates.check true");
        check(test.process.since(checkLog).stream().anyMatch(l -> l.contains(
                "Update check: this build cannot verify releases")), "update check: one log line");
        has(console("unified status"), "Updates: this build cannot verify releases", "update check status");
        console("unified config set updates.check false");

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
        ctx.waitFor(mc -> QolProbe.session() != null && !QolProbe.hasCooldownGrant(), 200); // SC9.2: renegotiated
        test.coolingSpawner(36_000);
        ctx.waitTicks(60);
        test.expectLine("State: Cooling down", "provider off");
        check(test.lines().stream().noneMatch(l -> l.startsWith("Cooldown ends")), "provider off: no time "
                + test.lines());
        console("unified config set providers.trial_spawner_cooldown true");
    }

    /**
     * SC7-02-like over the network and SC9.1-06, first process: no operator level, then operator (level 4 from the
     * console's /op): the command tree, the configuration change and an audit line naming the player.
     */
    private void playerPermissions() {
        String name = playerName();
        test.side.command("deop " + name);
        ctx.waitFor(mc -> !TestEra.hasCommand(mc, "unified"), 200);
        ChatCapture.clear();
        send("unified status");
        ctx.waitFor(mc -> !ChatCapture.messages().isEmpty(), 200);
        check(ChatCapture.texts().stream().noneMatch(l -> l.contains("Companion:")), "non-operator: nothing reported");

        test.side.command("op " + name);
        ctx.waitFor(mc -> TestEra.hasCommand(mc, "unified", "config", "set"), 200);
        String burst = config("limits.burst");
        int log = test.process.mark();
        ChatCapture.clear();
        send("unified config set limits.burst 4");
        ctx.waitFor(mc -> ChatCapture.texts().stream().anyMatch(t -> t.startsWith("Config updated")), 200);
        check(config("limits.burst").equals("4"), "level 4 changed the configuration");
        check(audit(log).stream().anyMatch(l -> l.contains("limits.burst " + burst + " -> 4 by " + name)
                && l.endsWith("via command")), "audit names the player: " + audit(log));
        console("unified config set limits.burst " + burst);
        test.side.command("deop " + name);
        ctx.waitFor(mc -> !TestEra.hasCommand(mc, "unified"), 200);
    }

    /** SC9.1-06 and level 3 after the restart: ops.json, written while the server was down, gave level 3. */
    private void levelThree() {
        ctx.waitFor(mc -> TestEra.hasCommand(mc, "unified"), 200);
        check(ctx.computeOnClient(mc -> !TestEra.hasCommand(mc, "unified", "config", "set") && !TestEra.hasCommand(mc, "unified", "reload")),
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
        send("unified config set limits.burst 4");
        ctx.waitTicks(20);
        check(config("limits.burst").equals(STOPPED_BURST), "level 3 cannot change the configuration");
        ctx.takeScreenshot("at3-fabric-admin-chat");
    }

    /** SC3-03 and SC9.1-03 (5) functionally: a flood and very low limits never disconnect; defaults answer again. */
    private void floodAndLimits() {
        long[] before = counters();
        ctx.runOnClient(mc -> {
            Frames.queries(FLOOD, 2_000_001);
            Frames.garbage(50);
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
        ServerSettingsUiScenario.noCompanion(ctx, "fabric"); // SC9.3
        test.side.command("setblock 0 100 2 shulker_box{Items:[{Slot:0b,id:\"minecraft:dirt\",count:16}]}");
        ctx.waitTicks(20);
        check(test.lines().stream().noneMatch(l -> l.startsWith("Contents")), "not opened: no contents");
        openAndCloseTarget(ctx);
        check(test.waitForLine("Contents as last seen", 100), "last seen after opening: " + test.lines());
        ctx.takeScreenshot("at3-fabric-last-seen");
        test.side.command("setblock 0 100 2 air");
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
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof ShulkerBoxScreen, 200);
        ctx.takeScreenshot("at3-shulker-opened");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitFor(mc -> ClientEra.screen(mc) == null, 100);
    }

    /**
     * SA3.3: the packaged Unified Client (the frozen production JAR) carries no Inventory Sort. Nothing registers it,
     * no Settings entry, key mapping, translation or control exists, and a container shows no sort control.
     */
    private void inventorySortAbsent() {
        ctx.runOnClient(mc -> {
            var core = unified.qol.QolUnifiedClient.core();
            check(!core.choices().containsKey("inventory_sort"), "packaged client: Inventory Sort not registered");
            check(core.registry().find("inventory_sort").isEmpty(),
                    "packaged client: no Inventory Sort feature descriptor");
            String key = "qol_unified.feature.inventory_sort.name";
            check(net.minecraft.client.resources.language.I18n.get(key).equals(key),
                    "packaged client: no Inventory Sort translation");
            for (var mapping : mc.options.keyMappings) {
                check(!mapping.getName().toLowerCase(java.util.Locale.ROOT).contains("sort"),
                        "packaged client: no sort key mapping " + mapping.getName());
            }
            try {
                Class.forName("unified.qol.feature.inventorysort.InventorySort");
                throw new AssertionError("packaged client: Inventory Sort class present");
            } catch (ClassNotFoundException expected) {
                // absent, as distributed
            }
        });
        test.side.command("gamemode survival @a");
        test.side.command("setblock 0 100 2 barrel{Items:[{Slot:4b,id:\"minecraft:stone\",count:7}]}");
        ctx.waitTicks(10);
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen, 150);
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc).children().stream().noneMatch(c ->
                c.getClass().getName().contains("inventorysort")
                || c instanceof net.minecraft.client.gui.components.AbstractWidget w
                        && w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().contains("inventory_sort"))), "packaged client: no sort control on a barrel");
        ctx.takeScreenshot("sa33-no-inventory-sort");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(3);
    }

    // ---- helpers ----

    private List<String> console(String command) {
        List<String> lines = test.side.console(command);
        LOGGER.info("[server-runtime] console /{} -> {}", command, lines);
        return lines;
    }

    /** Unified Server audit lines (INFO) the server process logged since {@code mark}. */
    private List<String> audit(int mark) {
        return test.process.rawSince(mark).stream()
                .filter(l -> l.contains("/INFO]") && l.contains("Unified Server configuration revision ")).toList();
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

    /** Polls the server's session count (over the console) until it equals {@code expected}, up to 10 seconds. */
    private boolean sessionsBecome(int expected) {
        for (int i = 0; i < 20; i++) {
            if (test.side.sessions() == expected) {
                return true;
            }
            ctx.waitTicks(10);
        }
        return test.side.sessions() == expected;
    }

    private long queries() {
        return test.side.queries();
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

    private void send(String command) {
        ctx.runOnClient(mc -> mc.getConnection().sendCommand(command));
    }

    private static boolean bold(List<Component> messages, String text) {
        return messages.stream().anyMatch(c -> c.getString().equals(text) && c.getStyle().isBold());
    }

    private static void has(List<String> lines, String expected, String where) {
        check(lines.contains(expected), where + ": \"" + expected + "\" in " + lines);
    }

    /** The dedicated server's configuration file in the fixture (its game directory). */
    static Path configFile() {
        return Path.of(System.getProperty("unified_server.test.fabric.dir")).resolve("config")
                .resolve("unified-server.json");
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
