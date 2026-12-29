package unified.qol.dev;

import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.era.EraClient;
import unified.qol.feature.targetinfo.EntityInfo;
import unified.qol.feature.targetinfo.TargetInfoRenderer;
import unified.qol.feature.targetinfo.TargetInfoSettings;
import unified.qol.feature.targetinfo.TargetView;
import unified.qol.feature.targetinfo.ToolAdvice.Mark;
import unified.client.KnownPlayers;
import unified.server.common.Players;
import unified.test.era.TestEra;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development-only client game test for Target Info, in a disposable singleplayer world inside
 * {@code build/run-gametest-targetinfo}. Blocks are placed in front of the player with commands and read back
 * through the overlay; screenshots are saved for visual review.
 */
final class TargetInfoGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    private static final String ID = "target_info";
    private static final BlockPos TARGET = new BlockPos(0, 100, 2);

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    TargetInfoGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        // The client-only scenes: the integrated server's own companion (SC8) does not answer in this world.
        unified.qol.core.companion.IntegratedHost.suspendForDevelopment(true);
        long queriesBefore = queriesSent();
        long hellosBefore = hellosSent();
        try {
            clientOnly();
        } finally {
            unified.qol.core.companion.IntegratedHost.suspendForDevelopment(false);
        }
        // SC8.1: without a companion every scene above (Shulker Boxes, cooling trial spawners included) is silent.
        check(queriesSent() == queriesBefore, "no QUERY without a companion: " + (queriesSent() - queriesBefore));
        check(hellosSent() == hellosBefore, "no HELLO to a server that never announced the channel");
        // SC8: the same singleplayer, answered by the integrated server's host.
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand(TestEra.gameRule("random_tick_speed", 0));
            server.runCommand("fill -3 99 -3 3 99 5 stone");
            server.runCommand("fill -3 100 -3 3 103 5 air");
            lookAtTarget();
            queryDiscipline();
            authoritativeShulkers();
            serverOwners();
            set(x -> x.with(TargetInfoSettings.SHOW_ENTITY_TIMERS, true));
            serverProgress();
            serverTimers();
        }
    }

    private long queriesSent() {
        return ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.queriesSentForDevelopment());
    }

    private long hellosSent() {
        return ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.hellosSentForDevelopment());
    }

    /** Watches the target for {@code ticks} client ticks and returns the QUERY frames sent meanwhile. */
    private long queriesWhileWatching(int ticks) {
        long before = queriesSent();
        int maxPending = 0;
        for (int i = 0; i < ticks; i++) {
            ctx.waitTicks(1);
            maxPending = Math.max(maxPending, ctx.computeOnClient(
                    mc -> unified.qol.core.companion.CompanionClient.pendingForDevelopment()));
        }
        check(maxPending <= 1, "never more than one request waiting for this one target: " + maxPending);
        return queriesSent() - before;
    }

    /**
     * SC8.1 network efficiency, with the host's session open: Target Info sends a QUERY only for a target that has
     * server data (a Shulker Box, a trial spawner in cooldown), only while it is shown, and within the answer's TTL.
     * HELLO is control traffic and counted apart.
     */
    private void queryDiscipline() {
        check(waitFor(() -> ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.session()
                .map(s -> s.supports(unified.protocol.capability.TrialSpawnerCooldown.ID)
                        && s.supports(unified.protocol.capability.ShulkerBoxSummary.ID)).orElse(false))),
                "the host's session grants both capabilities");
        long hellos = hellosSent();
        // Every count starts before the target appears, so the first resolution's query is never missed.
        for (String block : List.of("stone", "dirt", "grass_block", "oak_log", "chest")) {
            long start = queriesSent();
            place(block);
            queriesWhileWatching(30);
            check(queriesSent() == start, "no QUERY for " + block);
        }
        long start = queriesSent();
        place("minecraft:trial_spawner");
        queriesWhileWatching(30);
        check(queriesSent() == start, "no QUERY for a trial spawner outside its cooldown");
        place("minecraft:air");
        start = queriesSent();
        // A zombie: no owner, no timers (TI-E1 asks only ageable mobs and curing zombie villagers).
        server.runCommand("summon zombie 0.5 100 2.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
        ctx.waitTicks(3);
        check(drawn().name().getString().equals("Zombie"), "the zombie is targeted: " + drawn().name().getString());
        queriesWhileWatching(30);
        check(queriesSent() == start, "no QUERY for an entity no capability covers");
        server.runCommand("kill @e[type=zombie]");
        ctx.waitTicks(2);
        // TP4 (§24): every TP4 row is client-synced. TI-E1 (§27): these ageable mobs are asked once for their timers.
        start = queriesSent();
        for (String entity : List.of("villager", "horse", "llama")) {
            long one = queriesSent();
            String name = entity.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + entity.substring(1);
            server.runCommand("summon " + entity + " 0.5 100 2.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
            boolean rows = waitFor(() -> drawn().name().getString().equals(name) && !drawn().lines().isEmpty());
            log(entity + " (host)", drawn());
            check(rows, entity + " shows TP4 rows");
            queriesWhileWatching(20);
            check(queriesSent() - one <= 1, entity + ": at most one timers query: " + (queriesSent() - one));
            remove(entity);
        }
        start = queriesSent();
        // TI-B1 (§26): a lectern holding a book asks for its page; a jukebox never asks.
        for (String block : List.of("jukebox[has_record=true]")) {
            place(block);
            queriesWhileWatching(20);
        }
        place("minecraft:air");
        check(queriesSent() == start, "no QUERY for TP4 rows: " + (queriesSent() - start));

        // Data targets: one query, then revalidation only after the TTL (Shulker 1 s, cooldown 10 s).
        // Pinned with a frozen tick rate (as in TP2's scene): a setblock cooldown has no end time and would end at once.
        server.runCommand("tick freeze");
        start = queriesSent();
        place("minecraft:trial_spawner[trial_spawner_state=cooldown]");
        queriesWhileWatching(60);
        long cooldown = queriesSent() - start;
        log("cooling spawner (host)", drawn());
        server.runCommand("tick unfreeze");
        check(cooldown >= 1 && cooldown <= 2, "a cooling spawner is asked once per TTL or retry: " + cooldown);
        place("minecraft:air");
        start = queriesSent();
        place("minecraft:shulker_box" + CONTENTS);
        queriesWhileWatching(60);
        long shulker = queriesSent() - start;
        check(shulker >= 2 && shulker <= 5, "a Shulker Box about once a second while targeted: " + shulker);

        // Not shown, not asked: F1, an open screen, Target Info disabled, block details off for the spawner.
        ctx.runOnClient(EraClient::toggleHud);
        check(queriesWhileWatching(40) == 0, "no QUERY while the HUD is hidden");
        ctx.runOnClient(EraClient::toggleHud);
        ctx.setScreen(() -> new InventoryScreen(ctx.computeOnClient(mc -> mc.player)));
        check(queriesWhileWatching(40) == 0, "no QUERY while a screen is open");
        ctx.setScreen(() -> null);
        setEnabled(false);
        check(queriesWhileWatching(40) == 0, "no QUERY while Target Info is disabled");
        setEnabled(true);
        place("minecraft:air");
        server.runCommand("tick freeze");
        set(s -> s.with(unified.qol.feature.targetinfo.TargetInfoSettings.SHOW_BLOCK_DETAILS, false));
        start = queriesSent();
        place("minecraft:trial_spawner[trial_spawner_state=cooldown]");
        queriesWhileWatching(40);
        check(queriesSent() == start, "no cooldown QUERY while block details are hidden");
        set(s -> s.with(unified.qol.feature.targetinfo.TargetInfoSettings.SHOW_BLOCK_DETAILS, true));
        server.runCommand("tick unfreeze");
        place("minecraft:air");
        check(hellosSent() == hellos, "no further HELLO during the session (control traffic)");
        LOGGER.info("Target Info query discipline: cooling spawner {} queries in 3 s, Shulker Box {} in 3 s",
                cooldown, shulker);
    }

    private void clientOnly() {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("time set noon");
                        server.runCommand(TestEra.gameRule("random_tick_speed", 0));
            server.runCommand("fill -3 99 -3 3 99 5 stone");
            server.runCommand("fill -3 100 -3 3 103 5 air");
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            lookAtTarget();
            blocks();
            mining();
            states();
            entities();
            entityDetails();
            ridingFormulas();
            visibility();
            guiScales();
            settings();
            placedShulkers();
            trialChambers();
            vanillaBlocks();
        }
    }

    /**
     * TI-AC-16, with Jade 26.3.5+fabric loaded: Target Info starts disabled by the conflict and the same scenes are
     * captured with Jade drawing alone, for side-by-side review. An explicit enable then wins over the default.
     */
    void compareWithJade() {
        check(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("jade"), "Jade loaded");
        on(core -> {
            check(core.lifecycle().state(ID) == FeatureState.INACTIVE, "conflict default disables");
            check(core.compatibility(ID).defaultSuppressed(), "suppressed by Jade");
        });
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("time set noon");
            server.runCommand(TestEra.gameRule("random_tick_speed", 0));
            server.runCommand("fill -3 99 -3 3 99 5 stone");
            server.runCommand("fill -3 100 -3 3 103 5 air");
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            lookAtTarget();
            for (boolean ours : new boolean[] {false, true}) {
                if (ours) {
                    setEnabled(true); // explicit choice wins; both overlays now draw
                    on(core -> check(core.choices().get(ID).explicitEnabled(), "explicit choice recorded"));
                }
                String tag = ours ? "both-" : "jade-";
                hold(ItemStack.EMPTY);
                place("stone");
                shot(tag + "01-stone-hand");
                hold(new ItemStack(Items.IRON_PICKAXE));
                place("obsidian");
                shot(tag + "06-obsidian-iron");
                hold(ItemStack.EMPTY);
                place("oak_leaves[persistent=true]");
                shot(tag + "08-leaves");
                place("obsidian");
                ctx.getInput().holdKey(o -> o.keyAttack);
                ctx.waitTicks(12);
                shot(tag + "11-mining-obsidian");
                ctx.getInput().releaseKey(o -> o.keyAttack);
                place("beehive[honey_level=3]");
                shot(tag + "12-beehive-3");
                server.runCommand("tp @a 0.5 100 0.5 0 39");
                server.runCommand("setblock 1 100 2 redstone_block");
                place("redstone_wire");
                shot(tag + "13-wire-15");
                server.runCommand("setblock 1 100 2 air");
                lookAtTarget();
                place("air");
                server.runCommand("summon sheep 0.5 100 2.5 {NoAI:1b,Silent:1b,Health:5f}");
                ctx.waitTicks(5);
                shot(tag + "18-sheep");
                server.runCommand("tp @e[type=sheep] 0 -200 0");
        server.runCommand("kill @e[type=sheep]");
                server.runCommand("summon wolf 0.5 100 2.5 {NoAI:1b,Silent:1b}");
                ctx.waitTicks(5);
                server.runOnServer(srv -> {
                    ServerPlayer player = srv.getPlayerList().getPlayers().getFirst();
                    for (Wolf wolf : srv.overworld().getEntitiesOfClass(Wolf.class,
                            player.getBoundingBox().inflate(8))) {
                        wolf.tame(player);
                    }
                });
                ctx.waitTicks(5);
                shot(tag + "20-wolf-owner");
                server.runCommand("tp @e[type=wolf] 0 -200 0");
        server.runCommand("kill @e[type=wolf]");
                ctx.waitTicks(3);
            }
        }
    }

    // ---- Blocks and tools (TI-AC-1 to TI-AC-5) ----

    private void blocks() {
        hold(ItemStack.EMPTY);
        place("stone");
        expect("Stone", "Minecraft", List.of(Items.WOODEN_PICKAXE), Mark.CROSS);
        expectLine("Requires: Wooden Pickaxe");
        shot("01-stone-hand");
        hold(new ItemStack(Items.WOODEN_PICKAXE));
        expect("Stone", "Minecraft", List.of(Items.WOODEN_PICKAXE), Mark.CHECK);
        shot("02-stone-wooden-pickaxe");

        hold(ItemStack.EMPTY);
        place("grass_block");
        expect("Grass Block", "Minecraft", List.of(Items.WOODEN_SHOVEL), Mark.NONE);
        shot("03-grass-hand");
        hold(new ItemStack(Items.IRON_SHOVEL));
        expect("Grass Block", "Minecraft", List.of(Items.WOODEN_SHOVEL), Mark.CHECK);

        hold(ItemStack.EMPTY);
        place("oak_log");
        expect("Oak Log", "Minecraft", List.of(Items.WOODEN_AXE), Mark.NONE);
        shot("04-oak-log");

        place("iron_ore");
        hold(new ItemStack(Items.WOODEN_PICKAXE));
        expect("Iron Ore", "Minecraft", List.of(Items.STONE_PICKAXE), Mark.CROSS);
        expectLine("Requires: Stone Pickaxe");
        shot("05-iron-ore-wooden");
        hold(new ItemStack(Items.STONE_PICKAXE));
        expect("Iron Ore", "Minecraft", List.of(Items.STONE_PICKAXE), Mark.CHECK);

        place("diamond_ore");
        hold(new ItemStack(Items.STONE_PICKAXE));
        expect("Diamond Ore", "Minecraft", List.of(Items.IRON_PICKAXE), Mark.CROSS);

        place("obsidian");
        hold(new ItemStack(Items.IRON_PICKAXE));
        expect("Obsidian", "Minecraft", List.of(Items.DIAMOND_PICKAXE), Mark.CROSS);
        expectLine("Requires: Diamond Pickaxe");
        shot("06-obsidian-iron");
        hold(new ItemStack(Items.DIAMOND_PICKAXE));
        expect("Obsidian", "Minecraft", List.of(Items.DIAMOND_PICKAXE), Mark.CHECK);
        shot("07-obsidian-diamond");
        hold(new ItemStack(Items.NETHERITE_PICKAXE));
        expect("Obsidian", "Minecraft", List.of(Items.DIAMOND_PICKAXE), Mark.CHECK);

        hold(ItemStack.EMPTY);
        place("oak_leaves[persistent=true]");
        TargetView leaves = drawn();
        log("oak leaves", leaves);
        check(toolItems(leaves).contains(Items.WOODEN_HOE) && toolItems(leaves).contains(Items.SHEARS),
                "leaves: hoe and shears side by side");
        check(leaves.mark() == Mark.NONE, "leaves: the hand is not wrong");
        shot("08-leaves");

        place("cobweb");
        TargetView web = drawn();
        log("cobweb", web);
        check(toolItems(web).contains(Items.SHEARS), "cobweb: shears");
        check(toolItems(web).stream().anyMatch(i -> i == Items.WOODEN_SWORD), "cobweb: sword");
        shot("09-cobweb");

        place("torch");
        expect("Torch", "Minecraft", List.of(), Mark.NONE);
        shot("10-torch");
        place("poppy");
        expect("Poppy", "Minecraft", List.of(), Mark.NONE);
    }

    // ---- Mining progress (TI-AC-6) ----

    private void mining() {
        place("obsidian");
        hold(ItemStack.EMPTY); // about 250 s by hand: never finishes during the test
        ctx.getInput().holdKey(o -> o.keyAttack);
        List<Float> seen = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            ctx.waitTick();
            seen.add(ctx.computeOnClient(mc -> TargetInfoRenderer.lastProgress()));
        }
        shot("11-mining-obsidian");
        LOGGER.info("Target Info progress samples: {}", seen);
        check(seen.getLast() > 0.0f && seen.getLast() < 1.0f, "a bar is drawn while breaking");
        check(seen.stream().distinct().count() >= 8, "the bar moves every tick (smooth, not 10 steps)");
        // Target change: the bar disappears at once.
        server.runCommand("setblock 0 100 2 air");
        server.runCommand("setblock 1 100 2 obsidian");
        ctx.waitTicks(2);
        ctx.getInput().releaseKey(o -> o.keyAttack);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastProgress()) < 0, "no bar after stopping");
        server.runCommand("setblock 1 100 2 air");

        // Breaking stone with a pickaxe completes; the time is the game's own.
        place("stone");
        hold(new ItemStack(Items.WOODEN_PICKAXE));
        ctx.getInput().holdKey(o -> o.keyAttack);
        float max = 0.0f;
        for (int i = 0; i < 40 && !ctx.computeOnClient(mc -> mc.level.getBlockState(TARGET).isAir()); i++) {
            ctx.waitTick();
            max = Math.max(max, ctx.computeOnClient(mc -> TargetInfoRenderer.lastProgress()));
        }
        ctx.getInput().releaseKey(o -> o.keyAttack);
        check(ctx.computeOnClient(mc -> mc.level.getBlockState(TARGET).isAir()), "stone breaks normally");
        check(max > 0.5f, "the bar filled while breaking stone: " + max);
        ctx.waitTicks(2);
        // The crosshair now reaches the floor behind: the overlay follows the new target, with no stale bar.
        TargetView after = drawn();
        check(!TARGET.equals(after.pos()) && TargetInfoRenderer.lastProgress() < 0, "follows the new target");

        // A visible bar for the screenshot: dirt by hand takes about 15 ticks.
        place("dirt");
        hold(ItemStack.EMPTY);
        ctx.runOnClient(mc -> ClientEra.toasts(mc).clear());
        ctx.getInput().holdKey(o -> o.keyAttack);
        ctx.waitTicks(12); // after a 5-tick cooldown from the previous break
        float dirt = ctx.computeOnClient(mc -> TargetInfoRenderer.lastProgress());
        ctx.takeScreenshot("targetinfo-11b-mining-dirt");
        ctx.getInput().releaseKey(o -> o.keyAttack);
        check(dirt > 0.2f && dirt < 1.0f, "dirt bar part-way: " + dirt);

        // Creative: no bar.
        server.runCommand("gamemode creative @a");
        place("obsidian");
        ctx.getInput().holdKey(o -> o.keyAttack);
        ctx.waitTicks(1);
        float creative = ctx.computeOnClient(mc -> TargetInfoRenderer.lastProgress());
        ctx.getInput().releaseKey(o -> o.keyAttack);
        check(creative < 0, "no bar in Creative");
        server.runCommand("gamemode survival @a");
    }

    // ---- Block states (TI-AC-7 to TI-AC-9) ----

    private void states() {
        hold(ItemStack.EMPTY);
        for (int honey = 0; honey <= 5; honey++) {
            place("beehive[honey_level=" + honey + "]");
            expectLine("Honey: " + honey + "/5");
        }
        check(drawn().lines().stream().noneMatch(l -> l.getString().contains("Bee")), "no bee count");
        shot("12-beehive-5");
        place("bee_nest[honey_level=2]");
        expectLine("Honey: 2/5");

        // Thin blocks: aim at the bottom centre of the block (pitch 39) so the ray meets them.
        server.runCommand("tp @a 0.5 100 0.5 0 39");
        server.runCommand("setblock 1 100 2 redstone_block");
        place("redstone_wire");
        expectLine("Power: " + stateValue("power"));
        expectLine("Power: 15");
        shot("13-wire-15");
        server.runCommand("setblock 1 100 2 air");
        ctx.waitTicks(3);
        expectLine("Power: 0");

        place("lever[face=floor,powered=true]");
        expectLine("Lever: On");
        shot("14-lever-on");
        place("lever[face=floor,powered=false]");
        expectLine("Lever: Off");
        place("stone_button[face=floor]");
        expectLine("Button: Released");
        place("repeater[delay=3]");
        expectLine("Delay: 3 ticks");
        expectLine("Unpowered");
        shot("15-repeater");
        place("comparator[mode=subtract]");
        expectLine("Mode: Subtract");
        place("comparator[mode=compare]");
        expectLine("Mode: Compare");
        lookAtTarget();
        place("redstone_lamp");
        expectLine("Lamp: Off");
        server.runCommand("setblock 1 100 2 redstone_block"); // the neighbor update lights it
        ctx.waitTicks(3);
        expectLine("Lamp: On");
        shot("16-lamp-on");
        server.runCommand("setblock 1 100 2 air");

        server.runCommand("tp @a 0.5 100 0.5 0 39");
        server.runCommand("setblock 0 99 2 farmland");
        place("wheat[age=0]");
        expectLine("Growth: 0%");
        place("wheat[age=4]");
        expectLine("Growth: 57%");
        shot("17-wheat-57");
        place("wheat[age=7]");
        expectLine("Mature");
        server.runCommand("setblock 0 99 2 soul_sand");
        place("nether_wart[age=3]");
        expectLine("Mature");
        server.runCommand("setblock 0 99 2 stone");
        place("air");
        lookAtTarget();
    }

    // ---- Entities (TI-AC-10) ----

    private void entities() {
        // The TP1-era rows are checked alone; TP4 rows (horse speed, armor...) have their own scene (§24).
        set(s -> s.with(TargetInfoSettings.SHOW_ENTITY_DETAILS, false));
        server.runCommand("summon sheep 0.5 100 2.5 {NoAI:1b,Silent:1b,Health:5f}");
        ctx.waitTicks(5);
        TargetView sheep = drawn();
        log("sheep", sheep);
        check(sheep.name().getString().equals("Sheep"), "sheep name");
        check(sheep.health() != null && sheep.health().hearts() && sheep.health().halves() == 5
                && sheep.health().maxHalves() == 8, "sheep hearts 5/8");
        check(sheep.source() != null && sheep.source().getString().equals("Minecraft"), "sheep source");
        shot("18-sheep");
        server.runCommand("tp @e[type=sheep] 0 -200 0");
        server.runCommand("kill @e[type=sheep]");

        server.runCommand("summon wolf 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        check(drawn().name().getString().equals("Wolf") && drawn().lines().isEmpty(), "untamed wolf: no owner line");
        shot("19-wolf-untamed");
        server.runOnServer(s -> {
            ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
            for (Wolf wolf : s.overworld().getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(8))) {
                wolf.tame(player);
            }
        });
        ctx.waitTicks(5);
        String player = ctx.computeOnClient(mc -> mc.player.getName().getString());
        expectLine("Owner: " + player);
        shot("20-wolf-owner");
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            for (Wolf wolf : s.overworld().getEntitiesOfClass(Wolf.class, p.getBoundingBox().inflate(8))) {
                EraFixture.owner(wolf, UUID.fromString("2b6c4c1e-0000-4000-8000-00000000abcd"));
            }
        });
        ctx.waitTicks(5);
        // TP1 (§19): an owner UUID no local source knows is not a person; the line says the name is unavailable.
        expectLine("Tamed (owner name unavailable)");
        check(drawn().lines().size() == 1, "one owner row");
        check(drawn().lines().stream().noneMatch(l -> l.getString().contains("2b6c4c1e")), "UUID never shown");
        shot("21-wolf-unknown-owner");
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            for (Wolf wolf : s.overworld().getEntitiesOfClass(Wolf.class, p.getBoundingBox().inflate(8))) {
                EraFixture.owner(wolf, null);
            }
        });
        ctx.waitTicks(5);
        expectLine("Tamed");
        shot("21b-wolf-tame-no-owner");
        server.runCommand("tp @e[type=wolf] 0 -200 0");
        server.runCommand("kill @e[type=wolf]");

        nameFallback(player);
        tameFamily("horse", player);
        tameFamily("llama", player);
        // Camels need no taming (Camel.isTamed() is always true), so no ownership row, before or after taming.
        server.runCommand("summon camel 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        check(drawn().lines().isEmpty(), "camel: no line " + drawn().lines());
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            for (AbstractHorse camel : s.overworld().getEntitiesOfClass(AbstractHorse.class,
                    p.getBoundingBox().inflate(8))) {
                camel.tameWithName(p);
            }
        });
        ctx.waitTicks(5);
        check(drawn().name().getString().equals("Camel") && drawn().lines().isEmpty(),
                "camel tamed: still no line " + drawn().lines());
        shot("21-camel");
        server.runCommand("tp @e[type=camel] 0 -200 0");
        server.runCommand("kill @e[type=camel]");
        // Minecraft has it since 1.21.11.
        if (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.keySet().stream()
                .anyMatch(id -> id.getPath().equals("nautilus"))) {
            nautilus(player);
        }

        server.runCommand("summon iron_golem 0.5 100 2.5 {NoAI:1b,Silent:1b,Health:83f}");
        ctx.waitTicks(5);
        TargetView golem = drawn();
        check(golem.health() != null && !golem.health().hearts(), "golem: numeric health above 10 hearts");
        expectHealth("Health: 83 / 100");
        shot("22-iron-golem");
        server.runCommand("tp @e[type=iron_golem] 0 -200 0");
        server.runCommand("kill @e[type=iron_golem]");
        ctx.waitTicks(3);
        set(s -> s.with(TargetInfoSettings.SHOW_ENTITY_DETAILS, true));
    }

    // ---- TP4: client-synced entity details (§24) ----

    private void entityDetails() {
        hold(ItemStack.EMPTY);
        lookAtTarget();
        server.runCommand("summon villager 0.5 100 2.5 {NoAI:1b,Silent:1b,VillagerData:{type:\"minecraft:plains\","
                + "profession:\"minecraft:farmer\",level:2}}");
        ctx.waitTicks(5);
        expectLine("Profession: Farmer");
        expectLine("Level: Apprentice (2/5)");
        shot("50-villager");
        server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),
                "data merge entity @e[type=villager,limit=1] {VillagerData:{type:\"minecraft:plains\","
                        + "profession:\"minecraft:nitwit\",level:1}}"));
        ctx.waitTicks(5);
        expectLine("Profession: Nitwit");
        check(drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Level:")), "nitwit: no level");
        server.runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),
                "data merge entity @e[type=villager,limit=1] {VillagerData:{type:\"minecraft:plains\","
                        + "profession:\"minecraft:none\",level:1}}"));
        ctx.waitTicks(5);
        expectLine("Profession: None");
        check(drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Level:")), "nitwit: no level");
        remove("villager");

        server.runCommand("difficulty easy");
        server.runCommand("summon zombie_villager 0.5 100 2.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,"
                + "ConversionTime:6000,VillagerData:{type:\"minecraft:plains\",profession:\"minecraft:librarian\","
                + "level:3}," + unified.test.era.EraData.helmet("{id:\"minecraft:diamond_helmet\",count:1}") + "}");
        ctx.waitTicks(5);
        expectLine("Profession: Librarian");
        expectLine("Converting to a villager");
        // Zombie base armor 2 plus a diamond helmet (3 armor, 2 toughness), from the synced attributes.
        expectLine("Armor: 5");
        expectLine("Armor Toughness: 2");
        check(drawn().lines().stream().noneMatch(l -> l.getString().matches(".*[0-9]+ ?s.*|.*ticks.*")),
                "no conversion time");
        shot("51-zombie-villager-converting");
        remove("zombie_villager");
        server.runCommand("summon zombie 0.5 100 2.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,IsBaby:1b}");
        ctx.waitTicks(5);
        expectLine("Baby");
        expectLine("Armor: 2");
        remove("zombie");
        server.runCommand("difficulty peaceful");

        server.runCommand("summon sheep 0.5 100 2.5 {NoAI:1b,Silent:1b,Age:-24000}");
        ctx.waitTicks(5);
        expectLine("Baby");
        check(drawn().lines().size() == 1, "baby sheep: one row " + drawn().lines());
        remove("sheep");
        server.runCommand("summon sheep 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        check(drawn().lines().isEmpty(), "adult sheep: no row " + drawn().lines());
        remove("sheep");

        server.runCommand("summon horse 0.5 100 2.5 {NoAI:1b,Silent:1b,attributes:["
                + "{id:\"" + unified.test.era.EraData.attribute("movement_speed") + "\",base:0.3},{id:\""
                + unified.test.era.EraData.attribute("jump_strength") + "\",base:0.9}]}");
        ctx.waitTicks(5);
        expectLine(String.format(java.util.Locale.ROOT, "Speed: %s blocks/s", rounded(EntityInfo.horseSpeed(0.3))));
        expectLine(String.format(java.util.Locale.ROOT, "Jump: %s blocks", rounded(EntityInfo.jumpHeight(0.9, 0.08))));
        shot("52-horse");
        remove("horse");
        server.runCommand("summon llama 0.5 100 2.5 {NoAI:1b,Silent:1b,Strength:4}");
        ctx.waitTicks(5);
        expectLine("Strength: 4/5");
        check(drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Speed")), "llama: no speed");
        shot("53-llama");
        remove("llama");
        server.runCommand("summon camel 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        check(drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Speed")
                || l.getString().startsWith("Jump")), "camel: no formula claimed");
        remove("camel");

        // The setting hides every TP4 row and nothing else.
        server.runCommand("summon villager 0.5 100 2.5 {NoAI:1b,Silent:1b,VillagerData:{type:\"minecraft:plains\","
                + "profession:\"minecraft:farmer\",level:2}}");
        ctx.waitTicks(5);
        set(s -> s.with(TargetInfoSettings.SHOW_ENTITY_DETAILS, false));
        check(drawn().lines().isEmpty() && drawn().health() != null, "show_entity_details off: no rows, health kept");
        set(s -> s.with(TargetInfoSettings.SHOW_ENTITY_DETAILS, true));
        expectLine("Profession: Farmer");
        remove("villager");

        // Portuguese.
        language("pt_br");
        server.runCommand("summon llama 0.5 100 2.5 {NoAI:1b,Silent:1b,Strength:2,Age:-24000}");
        ctx.waitTicks(5);
        expectLine("Força: 2/5");
        expectLine("Filhote");
        shot("54-llama-pt-br");
        remove("llama");
        language("en_us");
    }

    /**
     * The speed and jump formulas against real movement: the local player rides a horse with known attributes on flat
     * stone, holds forward, then charges a full jump. The client simulates a ridden horse, so its own positions are
     * what the player sees.
     */
    private void ridingFormulas() {
        double speed = 0.25;
        double jump = 0.8;
        server.runCommand("fill -2 99 0 2 99 100 stone");
        server.runCommand("fill -2 100 0 2 106 100 air");
        server.runCommand("summon horse 0.5 100 3.5 {Tame:1b,Silent:1b,Rotation:[0f,0f],"
                + unified.test.era.EraData.saddle("{id:\"minecraft:saddle\",count:1}") + ",attributes:["
                + "{id:\"" + unified.test.era.EraData.attribute("movement_speed") + "\",base:" + speed + "},{id:\""
                + unified.test.era.EraData.attribute("jump_strength") + "\",base:"
                + jump + "}]}");
        server.runCommand("tp @a 0.5 100 3.5 0 0");
        ctx.waitTicks(5);
        server.runCommand("ride @p mount @e[type=horse,limit=1]");
        check(waitFor(() -> ctx.computeOnClient(mc -> mc.player.getVehicle() != null)), "riding the horse");
        ctx.runOnClient(mc -> mc.player.setYRot(0.0f));
        ctx.waitTicks(10);
        ctx.getInput().holdKey(o -> o.keyUp);
        ctx.waitTicks(25);
        double z0 = ctx.computeOnClient(mc -> mc.player.getVehicle().getZ());
        ctx.waitTicks(20);
        double z1 = ctx.computeOnClient(mc -> mc.player.getVehicle().getZ());
        ctx.getInput().releaseKey(o -> o.keyUp);
        double measured = (z1 - z0) / 20.0 * 20.0;
        double expected = EntityInfo.horseSpeed(speed);
        LOGGER.info("Target Info TP4: ridden speed measured {} blocks/s, formula {}", measured, expected);
        check(Math.abs(measured - expected) <= expected * 0.03, "speed " + measured + " vs " + expected);
        ctx.waitTicks(30);
        double ground = ctx.computeOnClient(mc -> mc.player.getVehicle().getY());
        ctx.getInput().holdKey(o -> o.keyJump);
        ctx.waitTicks(10);
        ctx.getInput().releaseKey(o -> o.keyJump);
        double peak = ground;
        for (int i = 0; i < 40; i++) {
            ctx.waitTicks(1);
            peak = Math.max(peak, ctx.computeOnClient(mc -> mc.player.getVehicle().getY()));
        }
        double height = peak - ground;
        double expectedHeight = EntityInfo.jumpHeight(jump, 0.08);
        LOGGER.info("Target Info TP4: ridden jump measured {} blocks, formula {}", height, expectedHeight);
        check(Math.abs(height - expectedHeight) <= 0.05, "jump " + height + " vs " + expectedHeight);
        server.runCommand("ride @p dismount");
        remove("horse");
        server.runCommand("fill -2 99 6 2 99 100 air");
        lookAtTarget();
    }

    private static String rounded(double value) {
        float r = Math.round((float) value * 10.0f) / 10.0f;
        return r == Math.rint(r) ? Integer.toString((int) r) : String.format(java.util.Locale.ROOT, "%.1f", r);
    }

    private void remove(String type) {
        server.runCommand("tp @e[type=" + type + "] 0 -200 0");
        server.runCommand("kill @e[type=" + type + "]");
        ctx.waitTicks(3);
    }

    private void language(String code) {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    private void nautilus(String player) {
        server.runCommand("summon nautilus 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        check(drawn().lines().isEmpty(), "untamed nautilus: no line");
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            for (TamableAnimal animal : s.overworld().getEntitiesOfClass(TamableAnimal.class,
                    p.getBoundingBox().inflate(8))) {
                animal.tame(p);
            }
        });
        ctx.waitTicks(5);
        expectLine("Owner: " + player);
        shot("21c-nautilus-owner");
        server.runCommand("tp @e[type=nautilus] 0 -200 0");
        server.runCommand("kill @e[type=nautilus]");
    }

    /**
     * Horse family (§19): the tame flag is synced, the owner is not. Even with the local player as owner on the
     * integrated server, the client shows "Tamed" and never a name; untamed shows nothing.
     */
    /** BUG-TI-02 / BUG-TI-02.1: titles in en_us and pt_br, switched without restarting. */
    private void nameFallback(String player) {
        for (String language : new String[] {"en_us", "pt_br", "en_us"}) {
            setLanguage(language);
            for (String type : new String[] {"wolf", "cat", "horse", "skeleton_horse", "pig", "cow", "sheep"}) {
                nameFallback(type, language);
            }
        }
        resourcePackNames();
    }

    // ---- BUG-TI-02.2: blank names from real resource packs (§29.3) ----

    /** Highest of the three: blanks the horse family and wolves in pt_br and en_us, as the PO's GUI pack does. */
    private static final String BLANK_PACK = "unified_ti_blank";
    /** Below the blank pack: meaningful pt_br names for mule and cat, and an en_us cat. */
    private static final String NAMES_PACK = "unified_ti_names";
    /** Defines the language {@code qa_ti}, whose only entry is a blank horse: English is the only text left. */
    private static final String LANGUAGE_PACK = "unified_ti_language";
    private static final String TEST_LANGUAGE = "qa_ti";
    private static final String[] PACK_TYPES = {"horse", "skeleton_horse", "donkey", "mule", "wolf", "cat"};

    /**
     * BUG-TI-02.2 regression: a resource pack that blanks entity names in pt_br and en_us (U+2000 and ""), as
     * Recolourful Containers 3.1.4 does on the PO's instance. Target Info shows the highest-priority readable text of
     * the active language, never English or an identifier while such text exists; vanilla keeps the pack's text
     * everywhere else. Expected texts come from the vanilla pack's own files and the test packs' files, read
     * directly, not from the merged language or Unified code.
     */
    private void resourcePackNames() {
        writeNamePacks();
        try {
            setLanguage("pt_br");
            enableNamePack(NAMES_PACK, true);
            enableNamePack(BLANK_PACK, true);
            enableNamePack(LANGUAGE_PACK, true);
            check(effective("entity.minecraft.mule").isBlank(), "blank pack above the names pack: "
                    + ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds()));
            // Outside Target Info vanilla keeps the pack's text: the game's language is not changed.
            for (String type : new String[] {"horse", "skeleton_horse", "donkey", "mule", "wolf"}) {
                String key = "entity.minecraft." + type;
                check(effective(key).isBlank(), "vanilla language keeps the blank " + key + ": \"" + effective(key)
                        + "\"");
            }
            check(ctx.computeOnClient(mc -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(
                    net.minecraft.resources.Identifier.withDefaultNamespace("horse")).orElseThrow().getDescription().getString())
                    .equals("\u2000"), "vanilla horse description keeps the pack's U+2000");

            int builds = recoveryBuilds();
            Map<String, String> ptBr = new java.util.LinkedHashMap<>();
            ptBr.put("horse", vanilla("horse", "pt_br"));
            ptBr.put("skeleton_horse", vanilla("skeleton_horse", "pt_br"));
            ptBr.put("donkey", vanilla("donkey", "pt_br"));
            ptBr.put("mule", packText(NAMES_PACK, "pt_br", "mule"));
            ptBr.put("wolf", vanilla("wolf", "pt_br"));
            ptBr.put("cat", packText(NAMES_PACK, "pt_br", "cat"));
            packTitles("pt_br", ptBr, true);
            check(recoveryBuilds() == builds + 1, "one language read for every title and frame: "
                    + (recoveryBuilds() - builds));
            check(!ptBr.get("horse").equals(vanilla("horse", "en_us")), "the pt_br horse is not the English one");

            // A resource reload (F3+T) with the same packs: the cache is read again once and gives the same titles.
            builds = recoveryBuilds();
            reloadResources();
            packTitles("pt_br reloaded", ptBr, false);
            check(recoveryBuilds() == builds + 1, "reload invalidates the cache once: " + (recoveryBuilds() - builds));

            // Language switch without restart: en_us is blanked too, so vanilla en_us under it; the pack's en_us cat.
            setLanguage("en_us");
            Map<String, String> enUs = new java.util.LinkedHashMap<>();
            for (String type : PACK_TYPES) {
                enUs.put(type, type.equals("cat") ? packText(NAMES_PACK, "en_us", "cat") : vanilla(type, "en_us"));
            }
            packTitles("en_us", enUs, true);

            // A language with no readable horse at all: the en_us text, never the identifier.
            setLanguage(TEST_LANGUAGE);
            check(ctx.computeOnClient(mc -> mc.getLanguageManager().getSelected()).equals(TEST_LANGUAGE),
                    "test language selected");
            check(effective("entity.minecraft.horse").isEmpty(), "qa_ti horse is blank");
            expectTitle("horse", vanilla("horse", "en_us"), TEST_LANGUAGE);
            shot("21e-pack-horse-" + TEST_LANGUAGE);
            remove("horse");

            // The blank pack removed: the names pack's own text (a meaningful override) and vanilla again.
            setLanguage("pt_br");
            enableNamePack(BLANK_PACK, false);
            builds = recoveryBuilds();
            expectTitle("mule", packText(NAMES_PACK, "pt_br", "mule"), "pt_br override");
            remove("mule");
            expectTitle("cat", packText(NAMES_PACK, "pt_br", "cat"), "pt_br override");
            remove("cat");
            expectTitle("horse", vanilla("horse", "pt_br"), "pt_br vanilla");
            shot("21e-pack-horse-pt_br-unblanked");
            remove("horse");
            check(recoveryBuilds() == builds, "no blank title, no language read");
        } finally {
            for (String pack : new String[] {BLANK_PACK, NAMES_PACK, LANGUAGE_PACK}) {
                if (ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds()
                        .contains("file/" + pack))) {
                    enableNamePack(pack, false);
                }
            }
            setLanguage("en_us");
        }
    }

    /** Each pack-test type unnamed, named, identifier-named and unnamed again, with screenshots of the horses. */
    private void packTitles(String tag, Map<String, String> expected, boolean shots) {
        expected.forEach((type, text) -> {
            expectTitle(type, text, tag);
            if (shots && (type.equals("horse") || type.equals("skeleton_horse"))) {
                shot("21e-pack-" + type + "-" + tag.replace(' ', '-'));
            }
            for (String name : new String[] {"Grumm", type}) {
                server.runCommand("data merge entity @e[type=" + type + ",limit=1] {CustomName:\"" + name + "\"}");
                ctx.waitTicks(5);
                check(drawn().name().getString().equals(name), tag + " " + type + ": custom name " + name + " -> \""
                        + drawn().name().getString() + "\"");
            }
            removeName(type);
            ctx.waitTicks(5);
            check(drawn().name().getString().equals(text), tag + " " + type + ": removed name -> \""
                    + drawn().name().getString() + "\"");
            remove(type);
        });
    }

    private void expectTitle(String type, String expected, String tag) {
        server.runCommand("summon " + type + " 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        String shown = drawn().name().getString();
        LOGGER.info("Target Info BUG-TI-02.2 [{}] {}: shown \"{}\", expected \"{}\"", tag, type, shown, expected);
        check(shown.equals(expected), tag + " " + type + ": \"" + shown + "\", expected \"" + expected + "\" "
                + describe(type));
    }

    private int recoveryBuilds() {
        return ctx.computeOnClient(mc -> unified.qol.core.text.TranslationRecovery.builds());
    }

    private String effective(String key) {
        return ctx.computeOnClient(mc -> net.minecraft.locale.Language.getInstance().getOrDefault(key));
    }

    private void reloadResources() {
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    private java.nio.file.Path packDir(String pack) {
        return ctx.computeOnClient(mc -> mc.getResourcePackDirectory().resolve(pack));
    }

    private void writeNamePacks() {
        String version = EraTest.packFormat();
        String blank = "{\"entity.minecraft.horse\": \"\\u2000\", \"entity.minecraft.skeleton_horse\": \"\\u2000\", "
                + "\"entity.minecraft.donkey\": \"\\u2000\", \"entity.minecraft.zombie_horse\": \"\\u2000\", "
                + "\"entity.minecraft.mule\": \"\", \"entity.minecraft.wolf\": \"\"}";
        writePack(BLANK_PACK, version, "", Map.of("pt_br", blank, "en_us", blank));
        writePack(NAMES_PACK, version, "", Map.of(
                "pt_br", "{\"entity.minecraft.mule\": \"Mula do Pacote\", \"entity.minecraft.cat\": \"Gata do Pacote\"}",
                "en_us", "{\"entity.minecraft.cat\": \"Pack Cat\"}"));
        writePack(LANGUAGE_PACK, version, ", \"language\": {\"" + TEST_LANGUAGE + "\": {\"name\": \"QA Target Info\", "
                + "\"region\": \"Test\", \"bidirectional\": false}}",
                Map.of(TEST_LANGUAGE, "{\"entity.minecraft.horse\": \"\"}"));
    }

    private void writePack(String pack, String version, String extra, Map<String, String> languages) {
        java.nio.file.Path dir = packDir(pack);
        try {
            java.nio.file.Files.createDirectories(dir.resolve("assets/minecraft/lang"));
            java.nio.file.Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\": {\"description\": \"Unified "
                    + "Target Info test\", " + version + "}"
                    + extra + "}", java.nio.charset.StandardCharsets.UTF_8);
            for (var language : languages.entrySet()) {
                java.nio.file.Files.writeString(dir.resolve("assets/minecraft/lang/" + language.getKey() + ".json"),
                        language.getValue(), java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (java.io.IOException e) {
            throw new AssertionError("test pack " + pack, e);
        }
    }

    private void enableNamePack(String pack, boolean enabled) {
        String id = "file/" + pack;
        ctx.runOnClient(mc -> {
            var packs = mc.getResourcePackRepository();
            packs.reload();
            check(packs.isAvailable(id), "test pack available: " + packs.getAvailableIds());
            if (enabled) {
                packs.addPack(id);
            } else {
                packs.removePack(id);
            }
        });
        reloadResources();
        check(ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().contains(id)) == enabled,
                pack + " selected " + enabled);
    }

    /** A test pack's own text for an entity type, read from the file the test wrote. */
    private String packText(String pack, String language, String type) {
        try {
            String json = java.nio.file.Files.readString(packDir(pack).resolve("assets/minecraft/lang/" + language
                    + ".json"), java.nio.charset.StandardCharsets.UTF_8);
            return com.google.gson.JsonParser.parseString(json).getAsJsonObject().get("entity.minecraft." + type)
                    .getAsString();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    private void setLanguage(String code) {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    /**
     * The vanilla text of the entity type, read straight from the vanilla pack's own language file: independent of
     * resource packs above it, of the merged game language and of Unified code.
     */
    private String vanilla(String type, String language) {
        return ctx.computeOnClient(mc -> {
            var id = net.minecraft.resources.Identifier.fromNamespaceAndPath("minecraft", "lang/" + language + ".json");
            try (var in = TestEra.vanillaResource(mc, id);
                    var reader = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)) {
                return com.google.gson.JsonParser.parseReader(reader).getAsJsonObject()
                        .get("entity.minecraft." + type).getAsString();
            } catch (java.io.IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    private String describe(String type) {
        return ctx.computeOnClient(mc -> mc.level.getEntities((net.minecraft.world.entity.Entity) null,
                mc.player.getBoundingBox().inflate(8), e -> !(e instanceof net.minecraft.world.entity.player.Player)
                        && !(e instanceof net.minecraft.world.entity.item.ItemEntity))
                .stream().map(e -> e.getType().getDescription() + "|" + e.getType().getDescription().getString()
                        + "|custom=" + e.getCustomName() + "|name=" + e.getName().getString()).toList().toString());
    }

    /** Directly: before 1.21.4 vanilla ignores that saved data no longer has a name. */
    private void removeName(String type) {
        server.runOnServer(s -> s.overworld().getAllEntities().forEach(e -> {
            if (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(type)) {
                e.setCustomName(null);
            }
        }));
    }

    private void nameFallback(String type, String language) {
        String expected = vanilla(type, language);
        String tag = type + " [" + language + "]";
        server.runCommand("summon " + type + " 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        check(drawn().name().getString().equals(expected), tag + ": unnamed -> \"" + drawn().name().getString()
                + "\", expected \"" + expected + "\" " + describe(type));
        for (String blank : new String[] {"", "   "}) {
            server.runCommand("data merge entity @e[type=" + type + ",limit=1] {CustomName:\"" + blank + "\"}");
            ctx.waitTicks(5);
            check(drawn().name().getString().equals(expected), tag + ": blank custom name -> "
                    + drawn().name().getString());
        }
        server.runCommand("data merge entity @e[type=" + type + ",limit=1] {CustomName:\"Grumm\"}");
        ctx.waitTicks(5);
        check(drawn().name().getString().equals("Grumm"), tag + ": custom name wins");
        server.runCommand("data merge entity @e[type=" + type + ",limit=1] {CustomName:\"" + type + "\"}");
        ctx.waitTicks(5);
        check(drawn().name().getString().equals(type), tag + ": identifier-like custom name is kept");
        removeName(type);
        ctx.waitTicks(5);
        check(drawn().name().getString().equals(expected), tag + ": removed name -> type name");
        if (type.equals("wolf") || type.equals("skeleton_horse")) {
            shot("21c-" + type + "-" + language);
        }
        server.runCommand("tp @e[type=" + type + "] 0 -200 0");
        server.runCommand("kill @e[type=" + type + "]");
    }

    private void tameFamily(String type, String player) {
        server.runCommand("summon " + type + " 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        check(drawn().lines().isEmpty(), "untamed " + type + ": no line " + drawn().lines());
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            for (AbstractHorse horse : s.overworld().getEntitiesOfClass(AbstractHorse.class,
                    p.getBoundingBox().inflate(8))) {
                horse.tameWithName(p);
            }
        });
        ctx.waitTicks(5);
        expectLine("Tamed");
        check(drawn().lines().stream().noneMatch(l -> l.getString().contains(player)), type + ": owner never guessed");
        shot("21-" + type + "-tamed");
        server.runCommand("tp @e[type=" + type + "] 0 -200 0");
        server.runCommand("kill @e[type=" + type + "]");
    }

    // ---- Suppression and boss bars (TI-AC-11, TI-AC-12) ----

    private void visibility() {
        place("stone");
        check(drawn() != null, "stone shown");
        server.runCommand("tp @a 0.5 100 0.5 0 -80");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn()) == null, "sky: nothing");
        lookAtTarget();
        ctx.runOnClient(EraClient::toggleHud);
        ctx.waitTicks(8); // past lastDrawn()'s quarter-second staleness window
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn()) == null, "F1: nothing");
        ctx.runOnClient(EraClient::toggleHud);
        ctx.setScreen(() -> new InventoryScreen(ctx.computeOnClient(mc -> mc.player)));
        ctx.waitTicks(8); // past lastDrawn()'s quarter-second staleness window
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn()) == null, "screen open: nothing");
        ctx.setScreen(() -> null);
        ctx.waitTicks(3);
        check(drawn() != null, "shown again");

        int before = bounds()[1];
        server.runCommand("bossbar add qol_unified_dev:a \"Test boss A\"");
        server.runCommand("bossbar set qol_unified_dev:a players @a");
        server.runCommand("bossbar add qol_unified_dev:b \"Test boss B\"");
        server.runCommand("bossbar set qol_unified_dev:b players @a");
        ctx.waitTicks(3);
        int after = bounds()[1];
        check(after >= 12 + 19 + 5, "below two boss bars: y " + after + " (was " + before + ")");
        shot("23-boss-bars");
        server.runCommand("bossbar remove qol_unified_dev:a");
        server.runCommand("bossbar remove qol_unified_dev:b");
        ctx.waitTicks(3);
        check(bounds()[1] == before, "back to the top");
    }

    private void guiScales() {
        place("obsidian");
        hold(new ItemStack(Items.IRON_PICKAXE));
        // Large enough that every GUI scale 1–4 is available.
        ctx.getInput().resizeWindow(1920, 1080);
        for (int scale = 1; scale <= 4; scale++) {
            int s = scale;
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(s);
                mc.resizeGui();
            });
            ctx.waitTicks(3);
            int[] b = bounds();
            int width = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
            check(Math.abs(2 * b[0] + b[2] - width) <= 1, "centered at scale " + s);
            check(b[0] >= 0 && b[0] + b[2] <= width && b[1] >= 0, "inside the screen at scale " + s);
            check(ctx.computeOnClient(mc -> mc.getWindow().getGuiScale()) == s, "scale " + s + " applied");
            shot("24-gui-scale-" + s);
        }
        ctx.getInput().resizeWindow(854, 480);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
    }

    // ---- LIVE settings (TI-AC-14) ----

    private void settings() {
        place("obsidian");
        hold(new ItemStack(Items.IRON_PICKAXE));
        set(s -> s.with("show_tools", false));
        check(drawn().tools().isEmpty() && drawn().mark() == Mark.NONE, "show_tools off");
        set(s -> s.with("show_tools", true).with("show_source", false));
        check(drawn().source() == null && !drawn().tools().isEmpty(), "show_source off");
        set(s -> s.with("show_source", true).with("show_blocks", false));
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn()) == null, "show_blocks off");
        set(s -> s.with("show_blocks", true));
        place("beehive[honey_level=4]");
        set(s -> s.with("show_block_details", false));
        check(drawn().lines().isEmpty(), "show_block_details off");
        set(s -> s.with("show_block_details", true));
        place("air");

        server.runCommand("summon wolf 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        ctx.waitTicks(5);
        server.runOnServer(s -> {
            ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
            for (Wolf wolf : s.overworld().getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(8))) {
                wolf.tame(player);
            }
        });
        ctx.waitTicks(5);
        set(s -> s.with("show_health", false));
        check(drawn().health() == null, "show_health off");
        set(s -> s.with("show_owner", false));
        check(drawn().lines().isEmpty(), "show_owner off");
        set(s -> s.with("show_health", true).with("show_owner", true).with("show_entities", false));
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn()) == null, "show_entities off");
        set(s -> s.with("show_entities", true));
        check(drawn() != null, "entities back");
        server.runCommand("tp @e[type=wolf] 0 -200 0");
        server.runCommand("kill @e[type=wolf]");
        ctx.waitTicks(3);

        place("stone");
        setEnabled(false);
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn()) == null, "disabled: nothing");
        shot("25-disabled");
        setEnabled(true);
        check(drawn() != null, "enabled again");
    }

    // ---- Helpers ----

    // ---- Placed shulker boxes (target-info-v1.md §17) ----

    private static final String SP = "shulker_preview";
    private static final String CONTENTS = "{Items:[{Slot:0b,id:\"minecraft:dirt\",count:1},"
            + "{Slot:1b,id:\"minecraft:stone\",count:64},{Slot:2b,id:\"minecraft:stone\",count:64},"
            + "{Slot:5b,id:\"minecraft:oak_log\",count:3}]}";

    // ---- Vanilla blocks (TP3, §21) ----

    /** Block-state and synced block-entity rows; neighbor updates come from the real server. */
    private void vanillaBlocks() {
        hold(ItemStack.EMPTY);
        lookAtTarget();
        server.runCommand("tick freeze");
        place("note_block[note=12,instrument=basedrum]");
        expectLine("Note: F♯ (12)");
        expectLine("Instrument: Bass Drum");
        // Until 1.21.3 setblock gives a note block the instrument of the block below, whatever the command says.
        server.runCommand("setblock 0 99 2 dirt");
        place("note_block[note=0,instrument=harp]");
        expectLine("Note: F♯ (0)");
        expectLine("Instrument: Harp");
        place("note_block[note=24,instrument=harp]");
        expectLine("Note: F♯ (24)");
        shot("40-note-block");
        server.runCommand("setblock 0 101 2 zombie_head");
        ctx.waitTicks(3);
        expectLine("Instrument: Zombie Head");
        check(drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Note:")), "head sound: no note row");
        server.runCommand("setblock 0 101 2 air");
        server.runCommand("setblock 0 99 2 stone");

        place("composter[level=0]");
        expectLine("Compost: 0/7");
        place("composter[level=4]");
        expectLine("Compost: 4/7");
        place("composter[level=8]");
        expectLine("Ready to collect");
        check(drawn().lines().stream().noneMatch(l -> l.getString().matches(".*[0-9].*")), "ready: no number or time");
        shot("41-composter-ready");

        place("cauldron");
        expectLine("Empty");
        place("water_cauldron[level=2]");
        expectLine("Level: 2/3");
        place("powder_snow_cauldron[level=3]");
        expectLine("Level: 3/3");
        place("lava_cauldron");
        expectLine("Full");
        shot("42-cauldron");

        place("tnt");
        check(drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Unstable")), "stable TNT: no row");
        place("tnt[unstable=true]");
        expectLine("Unstable: ignites when broken");
        check(drawn().lines().stream().noneMatch(l -> l.getString().matches(".*[0-9].*")), "TNT: no fuse");
        shot("43-tnt-unstable");

        server.runCommand("setblock 0 100 2 air");
        place("spawner{SpawnData:{entity:{id:\"minecraft:skeleton\"}}}");
        expectLine("Mob: Skeleton");
        shot("44-spawner-skeleton");
        // Let the removal reach the client first: vanilla's BaseSpawner.load keeps the previous mob when an update
        // has no SpawnData, so a spawner replaced by an empty one in the same tick would keep its old name (§21.3).
        server.runCommand("setblock 0 100 2 air");
        ctx.waitTicks(3);
        place("spawner");
        expectLine("Mob: unknown");
        server.runCommand("tick unfreeze");

        server.runCommand("setblock 0 100 2 air");
        place("lectern");
        expectLine("No book");
        place("lectern[has_book=true]");
        expectLine("Has a book");
        place("jukebox");
        expectLine("No music disc");
        place("jukebox[has_record=true]");
        expectLine("Has a music disc");
        shot("46-jukebox");
        server.runCommand("setblock 0 100 2 air");
        place("hopper");
        expectLine("Enabled");
        server.runCommand("setblock 1 100 2 redstone_block");
        ctx.waitTicks(3);
        expectLine("Disabled by redstone");
        check(drawn().lines().stream().noneMatch(l -> l.getString().equals("Locked")), "hopper: never Locked");
        check(drawn().lines().stream().map(Component::getString).distinct().count() == drawn().lines().size(),
                "no duplicate rows");
        shot("45-hopper-disabled");
        server.runCommand("setblock 1 100 2 air");
        server.runCommand("setblock 0 100 2 air");
        ctx.waitTicks(3);
    }

    // ---- Trial Chambers (TP2, §20) ----

    /**
     * Everything is read on the client from what the server synced: block states and block entity updates. Spawner
     * states are pinned with a frozen tick rate; the vault runs normally, so the server itself decides whether this
     * player is listed as a not-yet-rewarded connected player.
     */
    private void trialChambers() {
        hold(ItemStack.EMPTY);
        lookAtTarget();
        server.runCommand("tick freeze");
        String[][] states = {
            {"inactive", "Inactive"}, {"waiting_for_players", "Waiting for players"}, {"active", "Active"},
            {"waiting_for_reward_ejection", "Preparing reward"}, {"ejecting_reward", "Ejecting reward"},
            {"cooldown", "Cooling down"},
        };
        for (String[] state : states) {
            server.runCommand("setblock 0 100 2 air");
            place("trial_spawner[trial_spawner_state=" + state[0] + "]{spawn_data:{entity:{id:\"minecraft:breeze\"}}}");
            LOGGER.info("Target Info TP2: {} server={} client={}", state[0],
                    server.computeOnServer(s -> s.overworld().getBlockState(TARGET).toString()),
                    ctx.computeOnClient(mc -> mc.level.getBlockState(TARGET).toString()));
            waitForLine("State: " + state[1]);
            expectLine("Mob: Breeze");
            check(drawn().lines().stream().noneMatch(l -> l.getString().equals("Ominous")), "normal: no Ominous row");
        }
        shot("30-trial-spawner-cooldown");
        place("trial_spawner[trial_spawner_state=cooldown,ominous=true]{spawn_data:{entity:{id:\"minecraft:husk\"}}}");
        expectLine("State: Cooling down");
        expectLine("Ominous");
        expectLine("Mob: Husk");
        check(drawn().lines().stream().noneMatch(l -> l.getString().matches(".*[0-9].*")), "cooldown: no time or number");
        shot("31-trial-spawner-ominous-cooldown");
        server.runCommand("setblock 0 100 2 air");
        ctx.waitTicks(3); // or the client of 1.21.4 keeps the block entity, and vanilla draws the old mob
        place("trial_spawner[trial_spawner_state=waiting_for_players]");
        waitForLine("State: Waiting for players");
        boolean serverHasMob = server.computeOnServer(s -> s.overworld().getBlockEntity(TARGET)
                instanceof net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity spawner
                && ((unified.qol.mixin.TrialSpawnerStateDataAccessor) unified.server.common.era.EraSaves.trialState(
                        spawner.getTrialSpawner()))
                        .qolUnified$nextSpawnData().flatMap(d -> unified.server.common.era.EraSaves.string(
                                d.entityToSpawn(), "id")).isPresent());
        LOGGER.info("Target Info TP2: fresh spawner, server spawn data id present={} lines={}", serverHasMob,
                drawn().lines().stream().map(Component::getString).toList());
        check(!serverHasMob && drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Mob:")),
                "no spawn data on the server: no Mob row");
        server.runCommand("tick unfreeze");

        place("vault");
        waitForLine("Reward available to you");
        expectLine("State: Active");
        shot("32-vault-available");
        place("vault[ominous=true]");
        waitForLine("Reward available to you");
        expectLine("Ominous");
        shot("33-ominous-vault-available");

        int[] me = net.minecraft.core.UUIDUtil.uuidToIntArray(ctx.computeOnClient(mc -> mc.player.getUUID()));
        place("vault{server_data:{rewarded_players:[[I;" + me[0] + "," + me[1] + "," + me[2] + "," + me[3] + "]]}}");
        ctx.waitTicks(40);
        expectLine("State: Inactive");
        check(drawn().lines().stream().noneMatch(l -> l.getString().startsWith("Reward")),
                "rewarded player: no reward row, and no invented 'claimed' row");
        shot("34-vault-rewarded");
        server.runCommand("setblock 0 100 2 air");
        ctx.waitTicks(3);
    }

    private void waitForLine(String text) {
        for (int i = 0; i < 80; i++) {
            TargetView view = drawn(); // waits one tick
            if (view != null && view.lines().stream().map(Component::getString).anyMatch(text::equals)) {
                return;
            }
        }
        expectLine(text);
    }

    private void placedShulkers() {
        lookAtTarget();
        // Unknown: the server holds the items, the client's block entity never receives them.
        place("minecraft:red_shulker_box" + CONTENTS);
        check(ctx.computeOnClient(mc -> mc.level.getBlockEntity(TARGET)
                instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity box && box.isEmpty()),
                "client block entity has no items (not synced by Minecraft)");
        check(server.computeOnServer(s -> s.overworld().getBlockEntity(TARGET)
                instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity box && !box.isEmpty()),
                "the server has them");
        TargetView unknown = drawn();
        check(unknown.contents().isEmpty() && !hasLastSeenLine(unknown), "never opened: no icon, no guess");
        shot("30-shulker-unknown");

        // Opened and closed: first occupied slot by default (dirt), labelled as last seen.
        openAndClose();
        TargetView first = drawn();
        check(first.contents().is(net.minecraft.world.item.Items.DIRT), "first occupied slot: " + first.contents());
        check(hasLastSeenLine(first), "labelled as last seen");
        shot("31-shulker-first-occupied");

        // The player's Shulker Preview preference: predominant item (stone), and back.
        setShulkerSource("predominant");
        check(drawn().contents().is(net.minecraft.world.item.Items.STONE), "predominant item");
        shot("32-shulker-predominant");
        setShulkerSource("first_occupied");
        check(drawn().contents().is(net.minecraft.world.item.Items.DIRT), "preference change applies");

        // Any block change at the position drops the snapshot, so another box is never shown with old contents.
        place("minecraft:blue_shulker_box" + CONTENTS);
        check(drawn().contents().isEmpty(), "replaced box: unknown again");

        // Empty box: opened, nothing inside, no icon.
        place("minecraft:air");
        place("minecraft:shulker_box");
        openAndClose();
        TargetView empty = drawn();
        check(empty.contents().isEmpty() && !hasLastSeenLine(empty), "empty box: no icon");

        // Every color.
        for (net.minecraft.world.item.DyeColor color : net.minecraft.world.item.DyeColor.values()) {
            place("minecraft:air");
            place("minecraft:" + color.getSerializedName() + "_shulker_box" + CONTENTS);
            openAndClose();
            check(drawn().contents().is(net.minecraft.world.item.Items.DIRT), "color " + color);
        }

        // Target Info off: nothing drawn and nothing recorded.
        place("minecraft:air");
        place("minecraft:purple_shulker_box" + CONTENTS);
        setEnabled(false);
        int before = ctx.computeOnClient(mc -> unified.qol.feature.targetinfo.ShulkerSnapshots.size());
        openAndClose();
        check(ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn()) == null, "off: nothing drawn");
        check(ctx.computeOnClient(mc -> unified.qol.feature.targetinfo.ShulkerSnapshots.size()) == before,
                "off: nothing recorded");
        setEnabled(true);
        check(drawn().contents().isEmpty(), "on again: still unknown, never guessed");
        place("minecraft:air");
    }

    /**
     * SC8 in singleplayer, Unified Client alone: the host answers {@code unified:shulker_summary}, so a box is known
     * without opening it, follows the preference and later changes, and a denial hides the last-seen snapshot.
     */
    private void authoritativeShulkers() {
        check(waitFor(() -> ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.session()
                .map(s -> s.supports(unified.protocol.capability.ShulkerBoxSummary.ID)).orElse(false))),
                "the host's session grants the Shulker summary");
        place("minecraft:red_shulker_box" + CONTENTS);
        check(waitFor(() -> drawn().bars() != null), "authoritative summary without opening the box");
        TargetView live = drawn();
        check(live.contents().is(net.minecraft.world.item.Items.DIRT), "first occupied: " + live.contents());
        check(hasLine(live, unified.qol.feature.targetinfo.TargetInfoTexts.SHULKER_CONTENTS)
                && !hasLastSeenLine(live), "labelled as current, not last seen: " + live.lines());
        shot("33-shulker-authoritative");
        setShulkerSource("predominant");
        check(drawn().contents().is(net.minecraft.world.item.Items.STONE), "predominant item");
        setShulkerSource("first_occupied");

        // A change while targeted reaches the overlay through the revision check (about a second).
        int slotsBefore = drawn().bars().slots();
        server.runCommand("item replace block 0 100 2 container.26 with minecraft:emerald 5");
        check(waitFor(() -> drawn().bars() != null && drawn().bars().slots() > slotsBefore),
                "the overlay follows a change while targeted");

        // Empty box: "Contents: empty", no icon, no bars.
        place("minecraft:air");
        place("minecraft:shulker_box");
        check(waitFor(() -> hasLine(drawn(), unified.qol.feature.targetinfo.TargetInfoTexts.SHULKER_EMPTY)),
                "empty box answered");
        check(drawn().contents().isEmpty() && drawn().bars() == null, "empty: no icon, no bars");

        // Locked after being seen: the server's denial hides the last-seen snapshot too.
        place("minecraft:air");
        place("minecraft:blue_shulker_box" + CONTENTS);
        openAndClose();
        server.runCommand("data merge block 0 100 2 " + unified.test.era.EraData.lock("minecraft:diamond"));
        lookAway();
        lookAtTarget();
        check(waitFor(() -> drawn().contents().isEmpty() && drawn().bars() == null
                && !hasLastSeenLine(drawn())), "denied: nothing about the contents, not even the snapshot");
        shot("34-shulker-denied");
        place("minecraft:air");
    }

    // ---- TI-O1 (§25): owners from the companion, only when local sources cannot name them ----

    private static final UUID OFFLINE_OWNER = UUID.fromString("2b6c4c1e-0000-4000-8000-0000000000c1");
    private static final UUID UNKNOWN_OWNER = UUID.fromString("2b6c4c1e-0000-4000-8000-0000000000c2");

    /** Summons one animal at the target, applies {@code tame} on the server and returns the QUERY frames meanwhile. */
    private long ownedAnimal(String type, java.util.function.BiConsumer<net.minecraft.server.MinecraftServer,
            net.minecraft.world.entity.Entity> tame, String line, int watch) {
        long start = queriesSent();
        server.runCommand("summon " + type + " 0.5 100 2.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            for (net.minecraft.world.entity.Entity e : s.overworld().getEntities((net.minecraft.world.entity.Entity) null,
                    p.getBoundingBox().inflate(8), e -> e instanceof net.minecraft.world.entity.OwnableEntity)) {
                tame.accept(s, e);
            }
        });
        waitForLine(line);
        queriesWhileWatching(watch);
        long sent = queriesSent() - start;
        log(type + " owner (host): " + sent + " queries", drawn());
        check(drawn().lines().stream().noneMatch(l -> l.getString().contains("2b6c4c1e")), "UUID never shown");
        return sent;
    }

    private static void ownedBy(net.minecraft.world.entity.Entity e, UUID owner) {
        if (e instanceof TamableAnimal t) {
            t.setTame(true, false);
            EraFixture.owner(t, owner);
        } else if (e instanceof AbstractHorse h) {
            h.setTamed(true);
            EraFixture.disown(h);
            ownerReference(h, owner);
        }
    }

    /** AbstractHorse has no public owner-reference setter; its owner is set from a loaded player or by NBT. */
    private static void ownerReference(AbstractHorse horse, UUID owner) {
        net.minecraft.nbt.CompoundTag tag = unified.server.common.era.EraSaves.entity(
                (net.minecraft.server.level.ServerLevel) horse.level(), horse);
        EraFixture.saveOwner(tag, owner);
        tag.putBoolean("Tame", true);
        EraTest.load(horse, tag);
    }

    private void serverOwners() {
        check(waitFor(() -> ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.session()
                .map(s -> s.supports(unified.protocol.capability.EntityOwner.ID)).orElse(false))),
                "the host's session grants unified:entity_owner (on by default)");
        String player = ctx.computeOnClient(mc -> mc.player.getName().getString());
        // Timers off for this scene: its counts are owner queries only (serverTimers covers timer traffic, batching).
        set(x -> x.with(TargetInfoSettings.SHOW_ENTITY_TIMERS, false));
        lookAtTarget();
        place("minecraft:air");
        // Local first: a wolf of the local player is named from the client alone; an untamed horse is never asked.
        long sent = ownedAnimal("wolf", (s, e) -> ((Wolf) e).tame(s.getPlayerList().getPlayers().getFirst()),
                "Owner: " + player, 40);
        check(sent == 0, "local owner: zero queries, was " + sent);
        remove("wolf");
        server.runCommand("summon horse 0.5 100 2.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
        ctx.waitTicks(3);
        check(queriesWhileWatching(30) == 0, "untamed horse: zero queries");
        remove("horse");
        // The horse family never syncs an owner: the server names it, once per TTL (60 s) while targeted.
        sent = ownedAnimal("horse", (s, e) -> ((AbstractHorse) e).tameWithName(s.getPlayerList().getPlayers()
                .getFirst()), "Owner: " + player, 60);
        check(sent == 1, "a tamed horse is asked once within the TTL: " + sent);
        shot("40-horse-owner-server");
        remove("horse");
        // An offline owner the server's user cache knows.
        server.runOnServer(s -> Players.remember(s, OFFLINE_OWNER, "CachedOwner"));
        sent = ownedAnimal("donkey", (s, e) -> ownedBy(e, OFFLINE_OWNER), "Owner: CachedOwner", 20);
        check(sent <= 1, "offline cached owner: at most one query: " + sent);
        shot("41-donkey-cached-owner");
        remove("donkey");
        // Nobody knows the owner: the TP1 wording stays.
        sent = ownedAnimal("horse", (s, e) -> ownedBy(e, UNKNOWN_OWNER), "Tamed (owner name unavailable)", 20);
        check(sent == 1, "unknown owner: one query: " + sent);
        remove("horse");
        // Names withheld by the administrator (live): the owner stays anonymous unless the client knows it.
        boolean sharedCache = ctx.computeOnClient(mc -> KnownPlayers.name(mc, OFFLINE_OWNER)) != null;
        unified.server.common.CompanionServer host = unified.qol.core.companion.IntegratedHost.current();
        unified.protocol.server.CompanionConfig d = unified.protocol.server.CompanionConfig.defaults();
        server.runOnServer(s -> host.reconfigure(new unified.protocol.server.CompanionConfig(d.enabled(),
                d.trialSpawnerCooldown(), d.shulkerSummary(), d.requestsPerSecond(), d.burst(), d.requestsPerTick(),
                d.maxTickMicros(), d.logRejections(), true, false)));
        ownedAnimal("mule", (s, e) -> ownedBy(e, OFFLINE_OWNER),
                sharedCache ? "Owner: CachedOwner" : "Tamed (owner name unavailable)", 20);
        shot("42-mule-name-withheld");
        remove("mule");
        // Provider off (live): SC9.2 OFFER_CHANGED renegotiates before the horse appears, so the owner is no longer
        // granted, the horse family is back to "Tamed" and the animal is never asked.
        server.runOnServer(s -> host.reconfigure(new unified.protocol.server.CompanionConfig(d.enabled(),
                d.trialSpawnerCooldown(), d.shulkerSummary(), d.requestsPerSecond(), d.burst(), d.requestsPerTick(),
                d.maxTickMicros(), d.logRejections(), false, true)));
        sent = ownedAnimal("horse", (s, e) -> ((AbstractHorse) e).tameWithName(s.getPlayerList().getPlayers()
                .getFirst()), "Tamed", 60);
        check(sent == 0, "provider off: renegotiated, never asked: " + sent);
        remove("horse");
        server.runOnServer(s -> host.reconfigure(d));
        // show_owner off: no ownership row, no query.
        set(s -> s.with("show_owner", false));
        long start = queriesSent();
        server.runCommand("summon horse 0.5 100 2.5 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
        server.runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
            for (AbstractHorse h : s.overworld().getEntitiesOfClass(AbstractHorse.class, p.getBoundingBox().inflate(8))) {
                h.tameWithName(p);
            }
        });
        queriesWhileWatching(30);
        check(queriesSent() == start, "show_owner off: zero queries");
        set(s -> s.with("show_owner", true));
        remove("horse");
    }

    // ---- TI-B1 (§26): block progress from the companion ----

    private boolean hasLineStarting(String prefix) {
        TargetView v = drawn();
        return v != null && v.lines().stream().map(Component::getString).anyMatch(l -> l.startsWith(prefix));
    }

    private String lineStarting(String prefix) {
        return drawn().lines().stream().map(Component::getString).filter(l -> l.startsWith(prefix)).findFirst()
                .orElse(null);
    }

    /**
     * TI-E1 (§27) on the integrated host: a growing calf counts down locally; the timers setting and entity details
     * gate the query; an age-locked calf shows the lock from synced data; a tamed horse's owner and timers share one
     * QUERY; the provider turned off live removes the rows.
     */
    private void serverTimers() {
        check(waitFor(() -> ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.session()
                .map(s -> s.supports(unified.protocol.capability.EntityTimers.ID)).orElse(false))),
                "the host's session grants unified:entity_timers (on by default)");
        place("minecraft:air");
        lookAtTarget();
        long start = queriesSent();
        server.runCommand("summon cow 0.5 100 2.5 {NoAI:1b,Silent:1b,Age:-24000,Rotation:[180f,0f]}");
        check(waitFor(() -> hasLineStarting("Grows up in ")), "calf countdown: " + drawn().lines());
        String before = lineStarting("Grows up in ");
        queriesWhileWatching(60);
        check(queriesSent() - start <= 1, "calf: one query in 3 s: " + (queriesSent() - start));
        check(!before.equals(lineStarting("Grows up in ")), "counts down locally: " + before);
        log("calf timers (host)", drawn());
        shot("46-calf-timers");
        remove("cow");

        set(s -> s.with(TargetInfoSettings.SHOW_ENTITY_TIMERS, false));
        start = queriesSent();
        server.runCommand("summon cow 0.5 100 2.5 {NoAI:1b,Silent:1b,Age:-24000,Rotation:[180f,0f]}");
        queriesWhileWatching(40);
        check(queriesSent() == start && !hasLineStarting("Grows up in "), "timers setting off: zero queries");
        set(s -> s.with(TargetInfoSettings.SHOW_ENTITY_TIMERS, true).with(TargetInfoSettings.SHOW_ENTITY_DETAILS,
                false));
        remove("cow");
        server.runCommand("summon cow 0.5 100 2.5 {NoAI:1b,Silent:1b,Age:-24000,Rotation:[180f,0f]}");
        queriesWhileWatching(40);
        check(queriesSent() == start && !hasLineStarting("Grows up in "), "entity details off: zero queries");
        set(s -> s.with(TargetInfoSettings.SHOW_ENTITY_DETAILS, true));
        remove("cow");

        server.runCommand("summon cow 0.5 100 2.5 {NoAI:1b,Silent:1b,Age:-24000,AgeLocked:1b,Rotation:[180f,0f]}");
        if (TestEra.AGE_LOCK) {
            check(waitFor(() -> hasLineStarting("Age locked")), "age locked: " + drawn().lines());
            queriesWhileWatching(40);
            check(!hasLineStarting("Grows up in "), "locked: no countdown " + drawn().lines());
        } else {
            // This Minecraft ignores the tag: the calf grows, and nothing may claim a lock.
            check(waitFor(() -> hasLineStarting("Grows up in ")), "no age lock, countdown: " + drawn().lines());
            queriesWhileWatching(40);
            check(!hasLineStarting("Age locked"), "no age lock: " + drawn().lines());
        }
        remove("cow");

        start = queriesSent();
        server.runCommand("summon horse 0.5 100 2.5 {NoAI:1b,Silent:1b,Tame:1b,Age:6000,Rotation:[180f,0f]}");
        check(waitFor(() -> hasLineStarting("Can breed again in ")), "horse cooldown: " + drawn().lines());
        queriesWhileWatching(20);
        check(queriesSent() - start == 1, "owner and timers in one QUERY: " + (queriesSent() - start));
        log("horse owner and timers (host)", drawn());
        remove("horse");

        unified.server.common.CompanionServer host = unified.qol.core.companion.IntegratedHost.current();
        unified.protocol.server.CompanionConfig d = unified.protocol.server.CompanionConfig.defaults();
        server.runOnServer(s -> host.reconfigure(new unified.protocol.server.CompanionConfig(d.enabled(),
                d.trialSpawnerCooldown(), d.shulkerSummary(), d.requestsPerSecond(), d.burst(), d.requestsPerTick(),
                d.maxTickMicros(), d.logRejections(), d.entityOwner(), d.entityOwnerNames(), d.blockProgress(),
                false)));
        // The open session keeps its grants; the server now answers UNSUPPORTED, and no row is shown.
        ctx.waitTicks(5);
        server.runCommand("summon cow 0.5 100 2.5 {NoAI:1b,Silent:1b,Age:-24000,Rotation:[180f,0f]}");
        queriesWhileWatching(40);
        check(!hasLineStarting("Grows up in "), "provider off: no countdown " + drawn().lines());
        remove("cow");
        server.runOnServer(s -> host.reconfigure(d));
    }

    private void serverProgress() {
        check(waitFor(() -> ctx.computeOnClient(mc -> unified.qol.core.companion.CompanionClient.session()
                .map(s -> s.supports(unified.protocol.capability.BlockProgress.ID)).orElse(false))),
                "the host's session grants unified:block_progress (on by default)");
        lookAtTarget();
        // An unlit furnace is never asked about and shows no progress.
        long start = queriesSent();
        place("minecraft:furnace");
        queriesWhileWatching(30);
        check(queriesSent() == start, "unlit furnace: zero queries");
        check(!hasLineStarting("Cooking") && !hasLineStarting("Fuel"), "unlit furnace: no progress rows");
        // Lit and cooking: one query, then local countdown within the 10 s TTL.
        server.runCommand("item replace block 0 100 2 container.0 with raw_iron 2");
        server.runCommand("item replace block 0 100 2 container.1 with coal");
        check(waitFor(() -> hasLineStarting("Cooking: ")), "cooking row: " + drawn().lines());
        check(hasLineStarting("Fuel: "), "fuel row with a percentage (total known): " + drawn().lines());
        start = queriesSent();
        String before = lineStarting("Cooking: ");
        queriesWhileWatching(60);
        check(queriesSent() - start <= 1, "furnace: at most one query in 3 s: " + (queriesSent() - start));
        check(!before.equals(lineStarting("Cooking: ")), "counts down locally: " + before);
        log("furnace (host)", drawn());
        shot("43-furnace-progress");
        // Successive cycles: after the first item, the next starts and is shown again.
        boolean smelted = false;
        for (int i = 0; i < 300 && !smelted; i += 10) {
            ctx.waitTicks(10);
            smelted = server.computeOnServer(sv -> ((net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity)
                    sv.overworld().getBlockEntity(TARGET)).getItem(2).getCount() >= 1);
        }
        check(smelted, "first item smelted");
        for (int i = 0; i < 120 && !(hasLineStarting("Cooking: ") && percentOf("Cooking: ") < 50); i++) {
            ctx.waitTicks(1);
        }
        check(hasLineStarting("Cooking: ") && percentOf("Cooking: ") < 50, "second item shown: " + drawn().lines());
        // Interrupted: the input is removed; within the TTL the cooking row goes away, the fuel row stays.
        server.runCommand("item replace block 0 100 2 container.0 with air");
        boolean gone = false;
        for (int i = 0; i < 300 && !gone; i++) {
            ctx.waitTicks(1);
            gone = !hasLineStarting("Cooking: ") && hasLineStarting("Fuel: ");
        }
        check(gone, "interrupted: cooking row gone within the TTL: " + drawn().lines());
        place("minecraft:air");

        // Brewing stand: progress and fuel uses.
        place("minecraft:brewing_stand");
        server.runCommand("item replace block 0 100 2 container.0 with potion[potion_contents={potion:\"minecraft:water\"}]");
        server.runCommand("item replace block 0 100 2 container.3 with nether_wart");
        server.runCommand("item replace block 0 100 2 container.4 with blaze_powder");
        check(waitFor(() -> hasLineStarting("Brewing: ") && hasLineStarting("Fuel: 19 uses")),
                "brewing rows: " + drawn().lines());
        shot("44-brewing-progress");
        place("minecraft:air");

        // Beehive: occupants next to the client-synced honey row.
        place("minecraft:beehive");
        check(waitFor(() -> hasLineStarting("Bees: 0/3")), "bees: " + drawn().lines());
        place("minecraft:air");

        // Comparator output (Fabric).
        place("minecraft:comparator");
        server.runCommand("tp @a 0.5 100 0.5 0 39"); // a flat block: aim lower, as the redstone scene does
        ctx.waitTicks(3);
        server.runOnServer(s -> ((net.minecraft.world.level.block.entity.ComparatorBlockEntity)
                s.overworld().getBlockEntity(TARGET)).setOutputSignal(9));
        check(waitFor(() -> hasLineStarting("Output: ")), "comparator output: " + drawn().lines());
        place("minecraft:air");
        lookAtTarget();

        // Lectern: the page, never the text.
        place("minecraft:lectern");
        start = queriesSent();
        queriesWhileWatching(30);
        check(queriesSent() == start, "empty lectern: zero queries");
        server.runOnServer(s -> {
            net.minecraft.world.item.ItemStack book = new net.minecraft.world.item.ItemStack(Items.WRITABLE_BOOK);
            book.set(net.minecraft.core.component.DataComponents.WRITABLE_BOOK_CONTENT,
                    new net.minecraft.world.item.component.WritableBookContent(List.of(
                            net.minecraft.server.network.Filterable.passThrough("one"),
                            net.minecraft.server.network.Filterable.passThrough("hidden text"),
                            net.minecraft.server.network.Filterable.passThrough("three"))));
            net.minecraft.world.level.block.LecternBlock.tryPlaceBook(null, s.overworld(), TARGET,
                    s.overworld().getBlockState(TARGET), book);
        });
        check(waitFor(() -> hasLineStarting("Page 1 of 3")), "lectern page: " + drawn().lines());
        check(drawn().lines().stream().noneMatch(l -> l.getString().contains("hidden")), "no book text");
        shot("45-lectern-page");

        // Setting off, then block details off: client rows only, zero queries.
        set(s -> s.with("show_block_progress", false));
        start = queriesSent();
        queriesWhileWatching(40);
        check(queriesSent() == start && !hasLineStarting("Page"), "show_block_progress off: no row, no query");
        set(s -> s.with("show_block_progress", true).with("show_block_details", false));
        start = queriesSent();
        queriesWhileWatching(40);
        check(queriesSent() == start, "block details off: zero queries");
        set(s -> s.with("show_block_details", true));
        // Provider off live: UNSUPPORTED, the client-synced lectern row stays.
        unified.server.common.CompanionServer host = unified.qol.core.companion.IntegratedHost.current();
        unified.protocol.server.CompanionConfig d = unified.protocol.server.CompanionConfig.defaults();
        server.runOnServer(s -> host.reconfigure(new unified.protocol.server.CompanionConfig(d.enabled(),
                d.trialSpawnerCooldown(), d.shulkerSummary(), d.requestsPerSecond(), d.burst(), d.requestsPerTick(),
                d.maxTickMicros(), d.logRejections(), d.entityOwner(), d.entityOwnerNames(), false)));
        lookAway();
        lookAtTarget();
        check(waitFor(() -> !hasLineStarting("Page") && drawn().lines().stream()
                .anyMatch(l -> l.getString().equals("Has a book"))), "provider off: client row only "
                        + drawn().lines());
        start = queriesSent();
        queriesWhileWatching(60);
        check(queriesSent() - start == 0, "provider off: silent after the UNSUPPORTED answer");
        server.runOnServer(s -> host.reconfigure(d));
        place("minecraft:air");
    }

    private int percentOf(String prefix) {
        String line = lineStarting(prefix);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)%").matcher(line == null ? "" : line);
        return m.find() ? Integer.parseInt(m.group(1)) : 100;
    }

    private void lookAway() {
        server.runCommand("tp @a 0.5 100 0.5 180 0");
        ctx.waitTicks(3);
    }

    private boolean waitFor(java.util.function.BooleanSupplier condition) {
        for (int i = 0; i < 100; i++) {
            try {
                if (condition.getAsBoolean()) {
                    return true;
                }
            } catch (NullPointerException nothingDrawnYet) {
                // drawn() is null until the overlay is drawn again
            }
            ctx.waitTicks(1);
        }
        return false;
    }

    private boolean hasLine(TargetView view, String key) {
        return view.lines().stream().anyMatch(l -> l.getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals(key));
    }

    /** Uses the targeted box like a player (the use key), waits for its menu, then closes it. */
    private void openAndClose() {
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitForScreen(net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen.class);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> ClientEra.screen(mc).onClose());
        ctx.waitTicks(3);
    }

    private boolean hasLastSeenLine(TargetView view) {
        return view.lines().stream().anyMatch(l -> l.getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getKey().equals(unified.qol.feature.targetinfo.TargetInfoTexts.SHULKER_LAST_SEEN));
    }

    private void setShulkerSource(String source) {
        on(core -> {
            var choice = core.choices().get(SP);
            core.saveAndApply(Map.of(SP, choice.withSettings(choice.settings().with("slot_icon_source", source))));
        });
        ctx.waitTicks(2);
    }

    private void lookAtTarget() {
        // Eye height 1.62: yaw 0 faces south; pitch 29 aims at the centre of the block two metres ahead.
        server.runCommand("tp @a 0.5 100 0.5 0 29");
        ctx.waitTicks(3);
    }

    private void place(String block) {
        server.runCommand("setblock 0 100 2 " + block);
        ctx.waitTicks(3);
    }

    private void hold(ItemStack stack) {
        String item = stack.isEmpty() ? "air" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        server.runCommand("item replace entity @a weapon.mainhand with " + item);
        ctx.waitTicks(3);
    }

    private TargetView drawn() {
        ctx.waitTicks(1);
        TargetView view = ctx.computeOnClient(mc -> TargetInfoRenderer.lastDrawn());
        if (view == null) {
            LOGGER.error("Target Info: nothing drawn; hit={} frames={} settings={} screen={}",
                    ctx.computeOnClient(mc -> String.valueOf(mc.hitResult == null ? null : mc.hitResult.getType())
                            + " " + mc.hitResult.getLocation()),
                    ctx.computeOnClient(mc -> TargetInfoRenderer.frames()),
                    ctx.computeOnClient(mc -> String.valueOf(
                            unified.qol.feature.targetinfo.TargetInfoFeature.activeSettings())),
                    ctx.computeOnClient(mc -> String.valueOf(ClientEra.screen(mc))));
        }
        check(view != null, "an overlay is drawn");
        return view;
    }

    private int[] bounds() {
        drawn();
        return ctx.computeOnClient(mc -> TargetInfoRenderer.lastBounds());
    }

    private void expect(String name, String source, List<net.minecraft.world.item.Item> tools, Mark mark) {
        TargetView v = drawn();
        log(name, v);
        check(v.name().getString().equals(name), "name " + name + ": " + v.name().getString());
        check(v.source() != null && v.source().getString().equals(source), name + " source");
        check(toolItems(v).equals(tools), name + " tools " + toolItems(v));
        check(v.mark() == mark, name + " mark " + v.mark());
    }

    private void expectLine(String text) {
        TargetView v = drawn();
        check(v.lines().stream().map(Component::getString).anyMatch(text::equals),
                "line \"" + text + "\" in " + v.name().getString() + " "
                        + v.lines().stream().map(Component::getString).toList());
    }

    private void expectHealth(String text) {
        TargetView v = drawn();
        String actual = Component.translatable("qol_unified.target_info.health", v.health().current(),
                v.health().max()).getString();
        check(actual.equals(text), "health " + actual);
    }

    private String stateValue(String property) {
        return ctx.computeOnClient(mc -> {
            BlockState state = mc.level.getBlockState(TARGET);
            return state.getProperties().stream().filter(p -> p.getName().equals(property)).findFirst()
                    .map(p -> String.valueOf(state.getValue(p))).orElse("?");
        });
    }

    private static List<net.minecraft.world.item.Item> toolItems(TargetView v) {
        return v.tools().stream().map(ItemStack::getItem).toList();
    }

    private void log(String what, TargetView v) {
        LOGGER.info("Target Info {}: name={} source={} tools={} mark={} lines={}", what,
                v.name().getString(), v.source() == null ? null : v.source().getString(), toolItems(v), v.mark(),
                v.lines().stream().map(Component::getString).toList());
    }

    private void set(UnaryOperator<SettingsSnapshot> change) {
        on(core -> {
            var choice = core.choices().get(ID);
            core.saveAndApply(Map.of(ID, choice.withSettings(change.apply(choice.settings()))));
        });
        ctx.waitTicks(2);
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        on(core -> check(core.lifecycle().state(ID) == (enabled ? FeatureState.ACTIVE : FeatureState.INACTIVE),
                "state after toggle"));
        ctx.waitTicks(2);
    }

    private void on(Consumer<CoreRuntime> assertion) {
        ctx.runOnClient(mc -> assertion.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        // Advancement and recipe toasts would cover the right of the panel; they are not under test.
        ctx.runOnClient(mc -> ClientEra.toasts(mc).clear());
        ctx.waitTicks(2);
        ctx.takeScreenshot("targetinfo-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }
}
