package unified.server.gametest;

import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;
import static unified.server.gametest.CompanionServerGameTest.LOGGER;
import static unified.server.gametest.CompanionServerGameTest.answer;
import static unified.server.gametest.CompanionServerGameTest.hello;
import static unified.server.gametest.CompanionServerGameTest.player;
import static unified.server.gametest.CompanionServerGameTest.send;

import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.BlockProgress;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Message;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.server.common.CompanionServer;

/**
 * {@code unified:block_progress} (TI-B1) on a real dedicated game-test server through the shared core, with the
 * world ticking: furnace cycles, interruption and exhausted fuel, brewing, bee occupancy, comparator output and
 * lectern pages; revisions, invalid targets and the live provider switch. Nothing is changed by a query.
 */
public class BlockProgressGameTest {
    static final BlockPos AT = new BlockPos(1, 1, 1);
    /** With only block progress on, its grant is index 0. */
    static final int PROGRESS = 0;

    record Rig(CompanionServer companion, FakePlayer player, ManualClock clock) {
    }

    static Rig rig(GameTestHelper h, String name) {
        ManualClock clock = new ManualClock();
        CompanionServer c = new CompanionServer(h.getLevel().getServer(),
                new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, false, false, true, false), LOGGER,
                        clock);
        FakePlayer p = player(h, name, h.absolutePos(AT), 2);
        hello(h, c, p);
        return new Rig(c, p, clock);
    }

    static int ids;

    static Answer ask(GameTestHelper h, Rig r, String type, Revision known) {
        r.clock().advanceMillis(1_000); // stay within the per-player rate
        BlockPos pos = h.absolutePos(AT);
        return answer(h, send(r.companion(), r.player(), new Message.Query(++ids & 0xFFFF,
                NamespacedId.parse(h.getLevel().dimension().identifier().toString()),
                new Target.Block(pos.getX(), pos.getY(), pos.getZ(), NamespacedId.parse(type)),
                List.of(new CapabilityQuery(PROGRESS, known)))));
    }

    static Answer ask(GameTestHelper h, Rig r, Revision known) {
        String type = BuiltInRegistries.BLOCK.getKey(h.getBlockState(AT).getBlock()).toString();
        return ask(h, r, type, known);
    }

    static BlockProgress data(GameTestHelper h, Answer a) {
        assertValueEqual(h, Status.OK, a.status(), "answered");
        return BlockProgress.decode(a.data());
    }

    @GameTest(maxTicks = 400)
    public void furnaceCyclesAndInterruption(GameTestHelper h) {
        Rig r = rig(h, "progress-furnace");
        h.setBlock(AT, Blocks.FURNACE);
        AbstractFurnaceBlockEntity furnace = h.getBlockEntity(AT, AbstractFurnaceBlockEntity.class);
        BlockProgress.Furnace idle = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
        assertTrue(h, !idle.lit() && !idle.cooking(), "inactive furnace: neither lit nor cooking");
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 2));
        furnace.setItem(1, new ItemStack(Items.COAL));
        Answer[] first = new Answer[1];
        h.runAfterDelay(20, () -> {
            first[0] = ask(h, r, Revision.NONE);
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, first[0]);
            assertTrue(h, f.lit() && f.cooking(), "lit and cooking: " + f);
            assertValueEqual(h, 200, f.cookTotal(), "cook total of a furnace");
            assertValueEqual(h, 1600, f.fuelTotal(), "coal burns 1600 ticks");
            assertTrue(h, f.cook().remainingTicks() > 150 && f.cook().remainingTicks() < 200, "remaining " + f);
        });
        h.runAfterDelay(40, () -> assertValueEqual(h, Status.NOT_MODIFIED,
                ask(h, r, first[0].revision()).status(), "same process 20 ticks later: NOT_MODIFIED"));
        h.runAfterDelay(240, () -> {
            assertValueEqual(h, 1, furnace.getItem(2).getCount(), "first item smelted");
            Answer next = ask(h, r, first[0].revision());
            assertValueEqual(h, Status.OK, next.status(), "the next item is a new process");
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, next);
            assertTrue(h, f.cooking() && f.cook().remainingTicks() > 150, "second cycle restarted: " + f);
            furnace.setItem(0, ItemStack.EMPTY);
        });
        h.runAfterDelay(245, () -> {
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
            assertTrue(h, f.lit() && !f.cooking(), "interrupted: still burning, no longer cooking: " + f);
            h.succeed();
        });
    }

    @GameTest(maxTicks = 200)
    public void furnaceRunsOutOfFuel(GameTestHelper h) {
        Rig r = rig(h, "progress-fuel");
        h.setBlock(AT, Blocks.SMOKER);
        AbstractFurnaceBlockEntity smoker = h.getBlockEntity(AT, AbstractFurnaceBlockEntity.class);
        smoker.setItem(0, new ItemStack(Items.BEEF, 4));
        smoker.setItem(1, new ItemStack(Items.STICK)); // 50 ticks of fuel in a smoker; it needs 100 per item
        h.runAfterDelay(10, () -> {
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
            assertValueEqual(h, 100, f.cookTotal(), "smoker cook total");
            assertValueEqual(h, 50, f.fuelTotal(), "a stick burns 50 ticks in a smoker (twice the speed)");
        });
        h.runAfterDelay(150, () -> {
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
            assertTrue(h, !f.lit() && !f.cooking(), "fuel exhausted: unlit and not cooking: " + f);
            h.succeed();
        });
    }

    /** TI-E1 stage 1: a furnace that burns but cannot cook is sent paused, by vanilla's own condition. */
    @GameTest(maxTicks = 100)
    public void stalledCookingIsPaused(GameTestHelper h) {
        Rig r = rig(h, "progress-stalled");
        h.setBlock(AT, Blocks.FURNACE);
        AbstractFurnaceBlockEntity furnace = h.getBlockEntity(AT, AbstractFurnaceBlockEntity.class);
        furnace.setItem(0, new ItemStack(Items.RAW_IRON, 8));
        furnace.setItem(1, new ItemStack(Items.COAL));
        h.runAfterDelay(20, () -> {
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
            assertTrue(h, f.cooking() && !f.cook().frozen(), "cooking normally: " + f);
            furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 64)); // the result slot is full
            // Before the furnace ticks again its progress is still there: sent paused, never counting.
            f = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
            assertTrue(h, f.cooking() && f.cook().frozen() && !f.fuel().frozen(), "full result: cook paused " + f);
        });
        Answer[] stalled = new Answer[1];
        h.runAfterDelay(30, () -> {
            // Vanilla then resets a lit furnace's progress when it cannot smelt: no cooking row, fuel still burns.
            stalled[0] = ask(h, r, Revision.NONE);
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, stalled[0]);
            assertTrue(h, !f.cooking() && f.lit() && !f.fuel().frozen(), "stalled: no cook progress " + f);
        });
        h.runAfterDelay(50, () -> {
            assertValueEqual(h, Status.NOT_MODIFIED, ask(h, r, stalled[0].revision()).status(),
                    "still stalled 20 ticks later: NOT_MODIFIED");
            furnace.setItem(2, new ItemStack(Items.GOLD_INGOT)); // a different item: vanilla cannot stack the result
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
            assertTrue(h, !f.cooking(), "mismatched result: no cook progress " + f);
            furnace.setItem(2, ItemStack.EMPTY);
        });
        h.runAfterDelay(60, () -> {
            BlockProgress.Furnace f = (BlockProgress.Furnace) data(h, ask(h, r, Revision.NONE));
            assertTrue(h, f.cooking() && !f.cook().frozen(), "unblocked: counting again " + f);
            h.succeed();
        });
    }

    @GameTest(maxTicks = 100)
    public void brewingCountsDownAndReportsFuel(GameTestHelper h) {
        Rig r = rig(h, "progress-brewing");
        h.setBlock(AT, Blocks.BREWING_STAND);
        BrewingStandBlockEntity stand = h.getBlockEntity(AT, BrewingStandBlockEntity.class);
        BlockProgress.Brewing idle = (BlockProgress.Brewing) data(h, ask(h, r, Revision.NONE));
        assertTrue(h, !idle.brewing() && idle.fuel() == 0, "idle and empty: " + idle);
        stand.setItem(0, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        stand.setItem(3, new ItemStack(Items.NETHER_WART));
        stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
        h.runAfterDelay(20, () -> {
            BlockProgress.Brewing b = (BlockProgress.Brewing) data(h, ask(h, r, Revision.NONE));
            assertTrue(h, b.brewing(), "brewing: " + b);
            assertValueEqual(h, 19, b.fuel(), "one blaze powder use spent");
            assertValueEqual(h, 400, b.brewTotal(), "brew total");
            assertTrue(h, b.brew().remainingTicks() < 400 && b.brew().remainingTicks() > 350, "remaining " + b);
            h.succeed();
        });
    }

    @GameTest
    public void beesComparatorAndLecternPages(GameTestHelper h) {
        Rig r = rig(h, "progress-counters");
        h.setBlock(AT, Blocks.BEEHIVE);
        BeehiveBlockEntity hive = h.getBlockEntity(AT, BeehiveBlockEntity.class);
        Answer empty = ask(h, r, Revision.NONE);
        assertValueEqual(h, new BlockProgress.Hive(0, 3), data(h, empty), "empty hive");
        hive.addOccupant(h.spawn(EraTypes.BEE, AT.above()));
        Answer one = ask(h, r, empty.revision());
        assertValueEqual(h, new BlockProgress.Hive(1, 3), data(h, one), "one bee inside");
        assertValueEqual(h, Status.NOT_MODIFIED, ask(h, r, one.revision()).status(), "unchanged occupancy");

        h.setBlock(AT, Blocks.COMPARATOR);
        ComparatorBlockEntity comparator = h.getBlockEntity(AT, ComparatorBlockEntity.class);
        comparator.setOutputSignal(5);
        Answer five = ask(h, r, Revision.NONE);
        assertValueEqual(h, new BlockProgress.Comparator(5), data(h, five), "output 5");
        comparator.setOutputSignal(12);
        assertValueEqual(h, new BlockProgress.Comparator(12), data(h, ask(h, r, five.revision())), "output changed");

        h.setBlock(AT, Blocks.LECTERN);
        LecternBlockEntity lectern = h.getBlockEntity(AT, LecternBlockEntity.class);
        assertValueEqual(h, new BlockProgress.Lectern(0, 0), data(h, ask(h, r, Revision.NONE)), "no book");
        ItemStack book = new ItemStack(Items.WRITABLE_BOOK);
        book.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(List.of(Filterable.passThrough("a"),
                Filterable.passThrough("secret"), Filterable.passThrough("c"), Filterable.passThrough("d"))));
        lectern.setBook(book);
        Answer page = ask(h, r, Revision.NONE);
        assertValueEqual(h, new BlockProgress.Lectern(0, 4), data(h, page), "page 1 of 4");
        CompoundTag tag = lectern.saveCustomOnly(h.getLevel().registryAccess());
        tag.putInt("Page", 2);
        lectern.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), tag));
        Answer turned = ask(h, r, page.revision());
        assertValueEqual(h, new BlockProgress.Lectern(2, 4), data(h, turned), "page 3 of 4");
        assertTrue(h, !new String(turned.data(), java.nio.charset.StandardCharsets.ISO_8859_1).contains("secret"),
                "no page text");
        h.succeed();
    }

    @GameTest
    public void invalidTargetsAndLiveSwitch(GameTestHelper h) {
        Rig r = rig(h, "progress-invalid");
        h.setBlock(AT, Blocks.STONE);
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, r, Revision.NONE).status(), "stone is not eligible");
        h.setBlock(AT, Blocks.CHEST);
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, r, Revision.NONE).status(), "no container contents");
        h.setBlock(AT, Blocks.FURNACE);
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, r, "minecraft:smoker", Revision.NONE).status(),
                "wrong block type (stale target)");
        assertValueEqual(h, Status.OK, ask(h, r, Revision.NONE).status(), "the real furnace");
        r.companion().reconfigure(new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, false, false,
                false, false));
        assertValueEqual(h, Status.UNSUPPORTED, ask(h, r, Revision.NONE).status(), "turned off live");
        FakePlayer far = player(h, "progress-far", h.absolutePos(AT), 40);
        Rig other = rig(h, "progress-far-session");
        hello(h, other.companion(), far);
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, new Rig(other.companion(), far, other.clock()), Revision.NONE)
                .status(), "out of reach");
        h.succeed();
    }
}
