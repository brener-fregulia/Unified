package unified.server.gametest;

import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;
import static unified.server.gametest.CompanionServerGameTest.LOGGER;
import static unified.server.gametest.CompanionServerGameTest.answer;
import static unified.server.gametest.CompanionServerGameTest.hello;
import static unified.server.gametest.CompanionServerGameTest.player;
import static unified.server.gametest.CompanionServerGameTest.send;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import unified.protocol.negotiation.Extensions;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Message;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.server.common.CompanionServer;

/**
 * {@code unified:shulker_summary} (SC8) on a real dedicated game-test server, through the shared core
 * ({@code unified_server_common}): contents, revisions, access, loot and block identity, and that nothing is changed.
 * The file's opt-in governs every player here (a dedicated server has no host).
 */
public class ShulkerSummaryGameTest {
    static final BlockPos BOX = new BlockPos(1, 1, 1);
    /** Trial spawner first, then the Shulker summary: the order of {@code CompanionEndpoint.grants}. */
    static final int SHULKER = 1;
    static final String TYPE = "minecraft:shulker_box";

    static CompanionServer companion(GameTestHelper h, boolean optIn) {
        return new CompanionServer(h.getLevel().getServer(),
                new CompanionConfig(true, true, optIn, 4, 8, 64, 5_000, false, false, false, false, false), LOGGER,
                        new ManualClock());
    }

    static ShulkerBoxBlockEntity box(GameTestHelper h, ItemStack... items) {
        h.setBlock(BOX, Blocks.SHULKER_BOX);
        ShulkerBoxBlockEntity box = Checks.blockEntity(h, BOX, ShulkerBoxBlockEntity.class);
        box.clearContent(); // setBlock keeps the block entity when the box was already there
        for (int i = 0; i < items.length; i++) {
            box.setItem(i, items[i]);
        }
        return box;
    }

    static Message.Query query(GameTestHelper h, int id, String type, Revision known) {
        BlockPos pos = h.absolutePos(BOX);
        return new Message.Query(id, NamespacedId.parse(h.getLevel().dimension().identifier().toString()),
                new Target.Block(pos.getX(), pos.getY(), pos.getZ(), NamespacedId.parse(type)),
                List.of(new CapabilityQuery(SHULKER, known)));
    }

    static Answer ask(GameTestHelper h, CompanionServer companion, FakePlayer player, int id, Revision known) {
        return answer(h, send(companion, player, query(h, id, TYPE, known)));
    }

    /** The summary the shared rules give for the box's slots, read independently of the provider. */
    static ShulkerBoxSummary expected(ShulkerBoxBlockEntity box) {
        List<ShulkerBoxSummary.Slot> slots = new ArrayList<>();
        for (int i = 0; i < box.getContainerSize(); i++) {
            ItemStack stack = box.getItem(i);
            slots.add(stack.isEmpty() ? ShulkerBoxSummary.Slot.EMPTY
                    : new ShulkerBoxSummary.Slot(NamespacedId.parse(BuiltInRegistries.ITEM.getKey(stack.getItem())
                            .toString()), stack.getCount(), stack.getMaxStackSize()));
        }
        return ShulkerBoxSummary.of(slots);
    }

    static CompoundTag saved(GameTestHelper h, ShulkerBoxBlockEntity box) {
        return box.saveWithFullMetadata(h.getLevel().registryAccess());
    }

    @GameTest
    public void offeredOnlyWhenTheAdministratorOptsIn(GameTestHelper h) {
        box(h, new ItemStack(Items.DIRT, 3));
        FakePlayer player = player(h, "shulker-default", h.absolutePos(BOX), 2);
        assertValueEqual(h, List.of(TrialSpawnerCooldown.GRANT, Extensions.OFFER_CHANGED, Extensions.SCHEMAS), hello(h,
                companion(h, false), player).grants(),
                "off by default on a dedicated server");
        FakePlayer other = player(h, "shulker-opt-in", h.absolutePos(BOX), 2);
        assertValueEqual(h, List.of(TrialSpawnerCooldown.GRANT, ShulkerBoxSummary.GRANT, Extensions.OFFER_CHANGED,
                Extensions.SCHEMAS),
                hello(h, companion(h, true), other).grants(), "offered after opting in");
        h.succeed();
    }

    @GameTest
    public void summariesFollowTheContentsAndChangeNothing(GameTestHelper h) {
        CompanionServer companion = companion(h, true);
        FakePlayer player = player(h, "shulker-contents", h.absolutePos(BOX), 2);
        hello(h, companion, player);

        box(h);
        Answer a = ask(h, companion, player, 1, Revision.NONE);
        assertValueEqual(h, Status.OK, a.status(), "empty box answered");
        assertValueEqual(h, ShulkerBoxSummary.empty(), ShulkerBoxSummary.decode(a.data()), "empty summary");

        // Partial, first occupied (dirt) differs from the predominant item (stone).
        ShulkerBoxBlockEntity partial = box(h, new ItemStack(Items.DIRT, 16), new ItemStack(Items.STONE, 64),
                new ItemStack(Items.STONE, 64));
        CompoundTag before = saved(h, partial);
        ShulkerBoxSummary s = ShulkerBoxSummary.decode(ask(h, companion, player, 2, Revision.NONE).data());
        assertValueEqual(h, expected(partial), s, "partial summary");
        assertValueEqual(h, NamespacedId.parse("minecraft:dirt"), s.firstItem(), "first occupied");
        assertValueEqual(h, NamespacedId.parse("minecraft:stone"), s.predominantItem(), "predominant");
        assertValueEqual(h, before, saved(h, partial), "contents and data unchanged");
        assertTrue(h, partial.getAnimationStatus() == ShulkerBoxBlockEntity.AnimationStatus.CLOSED,
                "the box was never opened");

        // Every slot occupied with mixed limits (64, 16, 1): not full by capacity.
        ItemStack[] mixed = new ItemStack[27];
        for (int i = 0; i < 25; i++) {
            mixed[i] = new ItemStack(Items.BAMBOO_BLOCK, 64);
        }
        mixed[25] = new ItemStack(Items.OAK_SIGN, 14);
        mixed[26] = new ItemStack(Items.DIAMOND_SWORD);
        ShulkerBoxBlockEntity full = box(h, mixed);
        s = ShulkerBoxSummary.decode(ask(h, companion, player, 3, Revision.NONE).data());
        assertValueEqual(h, expected(full), s, "mixed limits");
        assertValueEqual(h, 27, s.usedSlots(), "every slot used");
        assertTrue(h, !s.full(), "14 of 16 signs: not full");
        full.setItem(25, new ItemStack(Items.OAK_SIGN, 16));
        s = ShulkerBoxSummary.decode(ask(h, companion, player, 4, Revision.NONE).data());
        assertTrue(h, s.full(), "every stack at its own limit: full");
        h.succeed();
    }

    @GameTest
    public void revisionsAvoidRetransmissionAndFollowChanges(GameTestHelper h) {
        CompanionServer companion = companion(h, true);
        FakePlayer player = player(h, "shulker-revision", h.absolutePos(BOX), 2);
        hello(h, companion, player);
        ShulkerBoxBlockEntity box = box(h, new ItemStack(Items.DIRT, 5));
        Answer first = ask(h, companion, player, 1, Revision.NONE);
        assertValueEqual(h, Status.OK, first.status(), "the first query has no revision and gets the summary");
        assertTrue(h, first.revision().present(), "with a revision");
        Answer again = ask(h, companion, player, 2, first.revision());
        assertValueEqual(h, Status.NOT_MODIFIED, again.status(), "unchanged: NOT_MODIFIED");
        box.setItem(1, new ItemStack(Items.STONE, 1));
        Answer changed = ask(h, companion, player, 3, first.revision());
        assertValueEqual(h, Status.OK, changed.status(), "changed: the full summary at once");
        assertTrue(h, !changed.revision().equals(first.revision()), "with a new revision");
        assertValueEqual(h, 2, ShulkerBoxSummary.decode(changed.data()).usedSlots(), "the new contents");
        h.succeed();
    }

    @GameTest
    public void lockedBoxesAreDeniedEvenWithAMatchingRevision(GameTestHelper h) {
        CompanionServer companion = companion(h, true);
        FakePlayer player = player(h, "shulker-locked", h.absolutePos(BOX), 2);
        hello(h, companion, player);
        box(h, new ItemStack(Items.DIRT, 5));
        Answer open = ask(h, companion, player, 1, Revision.NONE);
        BlockPos pos = h.absolutePos(BOX);
        h.getLevel().getServer().getCommands().performPrefixedCommand(
                h.getLevel().getServer().createCommandSourceStack(),
                "data merge block " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
                        + " {lock:{items:\"minecraft:diamond\"}}");
        ShulkerBoxBlockEntity box = Checks.blockEntity(h, BOX, ShulkerBoxBlockEntity.class);
        assertTrue(h, EraFixtures.locked(box), "the box is locked");
        assertValueEqual(h, Status.DENIED, ask(h, companion, player, 2, open.revision()).status(),
                "authorization first: DENIED, never NOT_MODIFIED");
        assertValueEqual(h, Status.DENIED, ask(h, companion, player, 3, Revision.NONE).status(), "and without one");
        h.succeed();
    }

    @GameTest
    public void pendingLootIsNeverGenerated(GameTestHelper h) {
        CompanionServer companion = companion(h, true);
        FakePlayer player = player(h, "shulker-loot", h.absolutePos(BOX), 2);
        hello(h, companion, player);
        ShulkerBoxBlockEntity box = box(h);
        box.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 42L);
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, companion, player, 1, Revision.NONE).status(),
                "a box with pending loot has no summary");
        assertTrue(h, box.getLootTable() != null, "the loot table is still pending (nothing generated)");
        h.succeed();
    }

    @GameTest
    public void replacedOrMisnamedBlocksAreUnavailable(GameTestHelper h) {
        CompanionServer companion = companion(h, true);
        FakePlayer player = player(h, "shulker-replaced", h.absolutePos(BOX), 2);
        hello(h, companion, player);
        box(h, new ItemStack(Items.DIRT, 5));
        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, player,
                query(h, 1, "minecraft:red_shulker_box", Revision.NONE))).status(), "another colour was named");
        h.setBlock(BOX, Blocks.STONE);
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, companion, player, 2, Revision.NONE).status(),
                "replaced by another block");
        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, player,
                query(h, 3, "minecraft:stone", Revision.NONE))).status(), "stone is not a Shulker Box");
        h.succeed();
    }
}
