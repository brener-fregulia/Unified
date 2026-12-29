package unified.qol.dev;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.feature.containeraccess.ContainerAccessSettings;
import unified.test.era.TestEra;

/**
 * Development-only client game test for Container Access (container-access-v1.md §8). The integrated server records
 * every interaction it receives, so each case proves which block or entity was used and that it was used once.
 */
final class ContainerAccessGameTest {
    private static final String ID = ContainerAccessSettings.ID;
    /** The case under test sits at 0 101 0 on a stone floor whose top is y 100. */
    private static final int Y = 101;

    private final ClientGameTestContext ctx;
    private final List<String> uses = Collections.synchronizedList(new ArrayList<>());
    private TestServerContext server;

    ContainerAccessGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide()) {
                uses.add("block " + hit.getBlockPos().toShortString() + " " + hand);
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide()) {
                uses.add("entity " + hand);
            }
            return InteractionResult.PASS;
        });
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            command("gamemode survival @a");
            command("difficulty peaceful");
            command("time set noon");
            command("fill -8 99 -8 8 99 8 stone");
            signsOnEveryContainer();
            signDirections();
            doubleChest();
            hangingSigns();
            frames();
            sneaking();
            heldItems();
            notAttached();
            occlusionAndReach();
            refused();
            settings();
        }
    }

    // ---- what opens ----

    private void signsOnEveryContainer() {
        for (String container : List.of("chest", "trapped_chest", "barrel", "ender_chest", "shulker_box",
                "red_shulker_box", "copper_chest")) {
            if (!BuiltInRegistries.BLOCK.containsKey(Identifier.withDefaultNamespace(container))) {
                continue; // copper chests came with 1.21.9
            }
            clear();
            command("setblock 0 101 0 " + container + (container.contains("chest") ? "[facing=south]" : ""));
            command("setblock 0 101 1 oak_wall_sign[facing=south]");
            click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
            opened(container + " behind a wall sign", "0, 101, 0");
        }
    }

    private void signDirections() {
        String[] facings = {"north", "south", "west", "east"};
        int[][] steps = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            int dx = steps[i][0];
            int dz = steps[i][1];
            clear();
            command("setblock 0 101 0 barrel");
            command("setblock " + dx + " 101 " + dz + " birch_wall_sign[facing=" + facings[i] + "]");
            click(new Vec3(0.5 + 3 * dx, 100, 0.5 + 3 * dz), new Vec3(0.5 + 0.6 * dx, 101.5, 0.5 + 0.6 * dz));
            opened("sign facing " + facings[i], "0, 101, 0");
        }
    }

    private void doubleChest() {
        clear();
        command("setblock 0 101 0 chest[facing=south,type=right]");
        command("setblock 1 101 0 chest[facing=south,type=left]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        check(rows() == 6, "a double chest opens whole, rows " + rows());
        opened("double chest, sign on one half", "0, 101, 0");
        // From the side the line of sight leaves the sign towards the other half: still the same chest.
        click(new Vec3(-2.0, 100, 2.6), new Vec3(0.95, 101.5, 1.1));
        check(rows() == 6 && uses.size() == 1, "double chest at an angle: " + uses);
        close();
    }

    private void hangingSigns() {
        clear();
        command("setblock 0 102 0 barrel");
        command("setblock 0 101 0 oak_hanging_sign[rotation=0,attached=true]");
        click(new Vec3(0.5, 100, 2.8), new Vec3(0.5, 101.3, 0.5));
        opened("ceiling hanging sign", "0, 102, 0");
        // Nothing may stand between the eyes and the container.
        command("setblock 0 102 1 stone");
        click(new Vec3(0.5, 100, 2.8), new Vec3(0.5, 101.3, 0.5));
        vanillaSign("hanging sign under a covered barrel", "0, 101, 0");
        clear();
        command("setblock 1 101 0 barrel");
        command("setblock 0 101 0 oak_wall_hanging_sign[facing=south]");
        click(new Vec3(0.5, 100, 2.8), new Vec3(0.5, 101.3, 0.5));
        vanillaSign("wall hanging sign: attachment not provable", "0, 101, 0");
    }

    private void frames() {
        String[] names = {"down", "up", "north", "south", "west", "east"};
        int[][] steps = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        for (String type : List.of("item_frame", "glow_item_frame")) {
            for (int i = 0; i < 6; i++) {
                int[] d = steps[i];
                clear();
                int y = i == 0 ? 103 : Y;
                command("setblock 0 " + y + " 0 barrel");
                command("summon " + type + " " + d[0] + " " + (y + d[1]) + " " + d[2] + " {Facing:" + i
                        + "b,Item:{id:\"minecraft:diamond\",count:1}}");
                Vec3 from = d[1] == 0 ? new Vec3(0.5 + 2.5 * d[0], 100, 0.5 + 2.5 * d[2])
                        : d[1] > 0 ? new Vec3(0.5, 102.2, 1.4) : new Vec3(0.5, 100, 1.2);
                if (d[1] > 0) {
                    command("setblock 0 101 1 stone_slab[type=top]");
                    from = new Vec3(0.5, 102, 1.6);
                }
                click(from, new Vec3(0.5 + 0.53 * d[0], y + 0.5 + 0.53 * d[1], 0.5 + 0.53 * d[2]));
                opened(type + " on the " + names[i] + " face", "0, " + y + ", 0");
                check(rotation() == 0, type + ": the item was not turned");
            }
        }
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        command("summon item_frame 0 101 1 {Facing:3b}");
        click(new Vec3(0.5, 100, 3), new Vec3(0.5, 101.5, 1.03));
        opened("an empty frame and empty hands", "0, 101, 0");
    }

    // ---- what stays vanilla ----

    private void sneaking() {
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        ctx.getInput().holdKey(o -> o.keyShift);
        ctx.waitTicks(5);
        clickAt(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1), 1.27);
        ctx.getInput().releaseKey(o -> o.keyShift);
        vanillaSign("sneaking on a sign", "0, 101, 1");
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        frameOnChest("Item:{id:\"minecraft:diamond\",count:1}");
        ctx.getInput().holdKey(o -> o.keyShift);
        ctx.waitTicks(5);
        clickAt(new Vec3(0.5, 100, 3), new Vec3(0.5, 101.5, 1.03), 1.27);
        ctx.getInput().releaseKey(o -> o.keyShift);
        ctx.waitTicks(5);
        check(rotation() == 1 && !containerOpen(), "sneaking turns the framed item: " + rotation());
        // NeoForge's and Forge's test bridges observe one half of the click where Minecraft splits it in two.
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        int seen = loader.isModLoaded("neoforge") || loader.isModLoaded("forge") ? 1 : TestEra.ENTITY_INTERACTIONS;
        check(uses.equals(Collections.nCopies(seen, "entity MAIN_HAND")), "sneaking on a frame: " + uses);
    }

    private void heldItems() {
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        hands("red_dye", null);
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        check(!containerOpen() && uses.getFirst().equals("block 0, 101, 1 MAIN_HAND"), "a dye stays on the sign: " + uses);
        close();
        hands(null, "honeycomb");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        check(!containerOpen(), "honeycomb in the other hand keeps vanilla");
        close();
        // Ordinary items: the container opens and neither hand's item is used.
        hands("stone", "torch");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        opened("blocks in both hands", "0, 101, 0");
        check(count("stone") == 8 && count("torch") == 8, "nothing was placed");
        hands("snowball", "ender_pearl");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        opened("throwable items", "0, 101, 0");
        check(count("snowball") == 8 && count("ender_pearl") == 8, "nothing was thrown");
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        frameOnChest("Item:{id:\"minecraft:diamond\",count:1}");
        hands("snowball", "ender_pearl");
        click(new Vec3(0.5, 100, 3), new Vec3(0.5, 101.5, 1.03));
        opened("a filled frame with throwable items", "0, 101, 0");
        check(count("snowball") == 8 && count("ender_pearl") == 8 && rotation() == 0, "nothing thrown or turned");
        for (boolean main : new boolean[] {true, false}) {
            clear();
            command("setblock 0 101 0 chest[facing=south]");
            frameOnChest("Invisible:0b");
            hands(main ? "stone" : null, main ? null : "stone");
            click(new Vec3(0.5, 100, 3), new Vec3(0.5, 101.5, 1.03));
            check(!containerOpen() && framed("stone") && count("stone") == 7, "an empty frame takes the item in the "
                    + (main ? "main" : "other") + " hand: " + uses);
        }
        hands(null, null);
    }

    private void notAttached() {
        clear();
        command("setblock 0 101 0 stone");
        command("setblock 1 101 0 chest[facing=south]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        vanillaSign("a chest beside the sign's block", "0, 101, 1");
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        command("setblock 0 100 1 stone");
        command("setblock 0 101 1 oak_sign[rotation=0]");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.6, 1.5));
        vanillaSign("a standing sign in front of a chest", "0, 101, 1");
        clear();
        command("setblock 0 101 0 furnace[facing=south]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        vanillaSign("a furnace is not in scope", "0, 101, 1");
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]{is_waxed:1b,front_text:{messages:[{text:\"Buy\","
                + "click_event:{action:\"run_command\",command:\"/seed\"}},\"\",\"\",\"\"]}}");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        check(!containerOpen() && uses.equals(List.of("block 0, 101, 1 MAIN_HAND")), "a command sign: " + uses);
    }

    private void occlusionAndReach() {
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        // The sign's front is 0.875 behind z 2, the chest's front 0.1875 further. Eyes at 4.4 from the sign.
        click(new Vec3(0.5, 99.88, 5.525), new Vec3(0.5, 101.5, 1.125));
        vanillaSign("the sign in reach, the chest not", "0, 101, 1");
        click(new Vec3(0.5, 99.88, 5.2), new Vec3(0.5, 101.5, 1.125));
        opened("both in reach", "0, 101, 0");
    }

    /** The server refuses: one interaction, no menu, no second try. */
    private void refused() {
        clear();
        command("setblock 0 101 0 chest[facing=south]" + unified.test.era.EraData.lock("minecraft:stick"));
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        ctx.waitTicks(20);
        check(!containerOpen() && uses.equals(List.of("block 0, 101, 0 MAIN_HAND")), "a locked chest: " + uses);
    }

    private void settings() {
        clear();
        command("setblock 0 101 0 chest[facing=south]");
        command("setblock 0 101 1 oak_wall_sign[facing=south]");
        set(ContainerAccessSettings.SIGNS, false);
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        vanillaSign("wall signs switched off", "0, 101, 1");
        set(ContainerAccessSettings.SIGNS, true);
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(false))));
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        vanillaSign("feature off", "0, 101, 1");
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(true))));
        click(new Vec3(0.5, 100, 3.5), new Vec3(0.5, 101.5, 1.1));
        opened("LIVE: on again", "0, 101, 0");
    }

    // ---- helpers ----

    private void clear() {
        close();
        command("kill @e[type=item_frame]");
        command("kill @e[type=glow_item_frame]");
        command("fill -3 100 -3 3 104 3 air");
        command("kill @e[type=item]");
        command("clear @a");
        ctx.waitTicks(3);
    }

    private void frameOnChest(String data) {
        command("summon item_frame 0 101 1 {Facing:3b," + data + "}");
        ctx.waitTicks(5);
    }

    private void hands(String main, String off) {
        command("clear @a");
        command("item replace entity @a weapon.mainhand with " + (main == null ? "air" : main + " 8"));
        command("item replace entity @a weapon.offhand with " + (off == null ? "air" : off + " 8"));
        ctx.waitTicks(3);
    }

    private void click(Vec3 feet, Vec3 target) {
        clickAt(feet, target, 1.62);
    }

    private void clickAt(Vec3 feet, Vec3 target, double eyes) {
        close();
        Vec3 d = target.subtract(feet.add(0, eyes, 0));
        double yaw = Math.toDegrees(Math.atan2(-d.x, d.z));
        double pitch = -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        // Held in place without a floor: the cases need free heights.
        command("attribute @p " + unified.test.era.EraData.attribute("gravity") + " base set 0");
        command(String.format(java.util.Locale.ROOT, "tp @a %.4f %.4f %.4f %.4f %.4f", feet.x, feet.y, feet.z, yaw,
                pitch));
        ctx.waitTicks(8);
        uses.clear();
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(8);
    }

    private void opened(String what, String block) {
        check(containerOpen(), what + ": no container opened, uses " + uses);
        check(uses.equals(List.of("block " + block + " MAIN_HAND")), what + ": one normal use expected, got " + uses);
        close();
    }

    private void vanillaSign(String what, String sign) {
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof AbstractSignEditScreen), what
                + ": vanilla's sign editor expected, screen " + ctx.computeOnClient(mc -> String.valueOf(
                        ClientEra.screen(mc))) + ", uses " + uses);
        check(uses.equals(List.of("block " + sign + " MAIN_HAND")), what + ": " + uses);
        close();
    }

    private boolean containerOpen() {
        return ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?>);
    }

    private int rows() {
        return ctx.computeOnClient(mc -> mc.player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu
                ? menu.getRowCount() : -1);
    }

    private void close() {
        ctx.runOnClient(mc -> {
            if (ClientEra.screen(mc) instanceof AbstractContainerScreen<?>) {
                mc.player.closeContainer();
            } else if (ClientEra.screen(mc) != null) {
                ClientEra.screen(mc).onClose();
            }
        });
        ctx.waitTicks(2);
    }

    private int rotation() {
        return server.computeOnServer(s -> s.overworld().getEntitiesOfClass(ItemFrame.class,
                new AABB(-4, 98, -4, 5, 106, 5)).getFirst().getRotation());
    }

    private boolean framed(String item) {
        return server.computeOnServer(s -> s.overworld().getEntitiesOfClass(ItemFrame.class,
                new AABB(-4, 98, -4, 5, 106, 5)).getFirst().getItem().getItem().toString().equals("minecraft:" + item));
    }

    private int count(String item) {
        return server.computeOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            int n = 0;
            for (var stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
                n += stack.getItem().toString().equals("minecraft:" + item) ? stack.getCount() : 0;
            }
            return n;
        });
    }

    private void set(String key, boolean value) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withSettings(
                core.choices().get(ID).settings().with(key, value)))));
    }

    private void command(String command) {
        server.runCommand(command);
    }

    private void on(Consumer<CoreRuntime> assertion) {
        ctx.runOnClient(mc -> assertion.accept(QolUnifiedClient.core()));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Container Access: " + message);
        }
    }
}
