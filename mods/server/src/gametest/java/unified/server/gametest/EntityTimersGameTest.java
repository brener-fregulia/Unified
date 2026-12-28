package unified.server.gametest;

import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;
import static unified.server.gametest.CompanionServerGameTest.LOGGER;
import static unified.server.gametest.CompanionServerGameTest.answer;
import static unified.server.gametest.CompanionServerGameTest.hello;
import static unified.server.gametest.CompanionServerGameTest.player;
import static unified.server.gametest.CompanionServerGameTest.send;

import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.EntityOwner;
import unified.protocol.capability.EntityTimers;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Message;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.server.common.CompanionServer;

/**
 * {@code unified:entity_timers} (TI-E1) on a real dedicated game-test server through the shared core: growing and
 * age-locked babies, breeding cooldown and love, zombie villager conversion, chicken and armadillo timers, villager
 * restocks, revisions, the owner and timers batched in one QUERY, invalid targets and the live switch.
 */
public class EntityTimersGameTest {
    static final BlockPos AT = new BlockPos(1, 1, 1);

    record Rig(CompanionServer companion, FakePlayer player, ManualClock clock) {
    }

    /** Owner off: timers are grant 0. With {@code owner}: owner 0, timers 1 (the order of the grants). */
    static Rig rig(GameTestHelper h, String name, boolean owner) {
        ManualClock clock = new ManualClock();
        CompanionServer c = new CompanionServer(h.getLevel().getServer(),
                new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, owner, true, false, true), LOGGER,
                clock);
        FakePlayer p = player(h, name, h.absolutePos(AT), 2);
        hello(h, c, p);
        return new Rig(c, p, clock);
    }

    static int ids;

    static Message.Query query(GameTestHelper h, Entity e, String type, List<CapabilityQuery> items) {
        return new Message.Query(++ids & 0xFFFF, NamespacedId.parse(h.getLevel().dimension().identifier().toString()),
                new Target.Entity(e.getId(), e.getUUID(), NamespacedId.parse(type)), items);
    }

    static Answer ask(GameTestHelper h, Rig r, Entity e, Revision known) {
        r.clock().advanceMillis(1_000);
        return answer(h, send(r.companion(), r.player(), query(h, e,
                BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), List.of(new CapabilityQuery(0, known)))));
    }

    static EntityTimers timers(GameTestHelper h, Answer a) {
        assertValueEqual(h, Status.OK, a.status(), "answered");
        return EntityTimers.decode(a.data());
    }

    static void nbt(GameTestHelper h, Entity e, Consumer<CompoundTag> change) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,
                h.getLevel().registryAccess());
        e.saveWithoutId(out);
        CompoundTag tag = out.buildResult();
        change.accept(tag);
        e.load(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), tag));
    }

    static <T extends Mob> T spawn(GameTestHelper h, net.minecraft.world.entity.EntityType<T> type) {
        return h.spawnWithNoFreeWill(type, AT);
    }

    @GameTest(maxTicks = 100)
    public void growingAndAgeLockedBabies(GameTestHelper h) {
        Rig r = rig(h, "timers-baby", false);
        Cow calf = spawn(h, EraTypes.COW);
        calf.setAge(-24000);
        Answer first = ask(h, r, calf, Revision.NONE);
        EntityTimers t = timers(h, first);
        assertTrue(h, t.growUp() != null && t.growUp().remainingTicks() == 24000 && !t.ageLocked(), "growing: " + t);
        h.runAfterDelay(20, () -> {
            assertValueEqual(h, Status.NOT_MODIFIED, ask(h, r, calf, first.revision()).status(),
                    "20 ticks later, same countdown: NOT_MODIFIED");
            nbt(h, calf, tag -> tag.putBoolean("AgeLocked", true));
            EntityTimers locked = timers(h, ask(h, r, calf, EraRules.AGE_LOCK ? first.revision() : Revision.NONE));
            assertTrue(h, locked.ageLocked() == EraRules.AGE_LOCK && (locked.growUp() == null) == EraRules.AGE_LOCK,
                    "age-locked: no growing up, unless this Minecraft has no lock " + locked);
            h.succeed();
        });
    }

    @GameTest
    public void breedingCooldownAndLove(GameTestHelper h) {
        Rig r = rig(h, "timers-breed", false);
        Cow cow = spawn(h, EraTypes.COW);
        EntityTimers idle = timers(h, ask(h, r, cow, Revision.NONE));
        assertValueEqual(h, EntityTimers.none(), idle, "an idle adult has no timers");
        cow.setInLoveTime(600);
        Answer love = ask(h, r, cow, Revision.NONE);
        assertTrue(h, timers(h, love).inLove().remainingTicks() == 600, "in love");
        cow.setInLoveTime(0); // bred: love ends, the cooldown starts
        cow.setAge(6000);
        Answer bred = ask(h, r, cow, love.revision());
        EntityTimers t = timers(h, bred);
        assertTrue(h, t.inLove() == null && t.breedCooldown().remainingTicks() == 6000, "after breeding: " + t);
        h.succeed();
    }

    @GameTest
    public void conversionEggScuteAndRestocks(GameTestHelper h) {
        Rig r = rig(h, "timers-misc", false);
        var zombie = spawn(h, EraTypes.ZOMBIE_VILLAGER);
        assertValueEqual(h, EntityTimers.none(), timers(h, ask(h, r, zombie, Revision.NONE)), "not converting");
        nbt(h, zombie, tag -> tag.putInt("ConversionTime", 3600));
        EntityTimers converting = timers(h, ask(h, r, zombie, Revision.NONE));
        assertTrue(h, converting.conversion() != null && converting.conversion().remainingTicks() == 3600,
                "converting (upper bound): " + converting);

        Chicken chicken = spawn(h, EraTypes.CHICKEN);
        chicken.eggTime = 500;
        assertTrue(h, timers(h, ask(h, r, chicken, Revision.NONE)).lay().remainingTicks() == 500, "next egg");
        chicken.setChickenJockey(true);
        assertTrue(h, timers(h, ask(h, r, chicken, Revision.NONE)).lay() == null, "a jockey lays no eggs");

        var armadillo = spawn(h, EraTypes.ARMADILLO);
        nbt(h, armadillo, tag -> tag.putInt("scute_time", 7000));
        assertTrue(h, timers(h, ask(h, r, armadillo, Revision.NONE)).lay().remainingTicks() == 7000, "next scute");

        Villager villager = spawn(h, EraTypes.VILLAGER);
        assertValueEqual(h, EntityTimers.NO_RESTOCKS, timers(h, ask(h, r, villager, Revision.NONE)).restocksToday(),
                "no profession: no restocks field");
        villager.setVillagerData(villager.getVillagerData().withProfession(h.getLevel().registryAccess(),
                VillagerProfession.FARMER));
        Answer none = ask(h, r, villager, Revision.NONE);
        assertValueEqual(h, 0, timers(h, none).restocksToday(), "farmer: 0 restocks today");
        villager.restock();
        Answer one = ask(h, r, villager, none.revision());
        assertValueEqual(h, 1, timers(h, one).restocksToday(), "after a restock");
        h.succeed();
    }

    @GameTest
    public void ownerAndTimersInOneQuery(GameTestHelper h) {
        Rig r = rig(h, "timers-batch", true);
        Wolf wolf = spawn(h, EraTypes.WOLF);
        wolf.setTame(true, false);
        wolf.setOwnerReference(EntityReference.of(r.player().getUUID()));
        wolf.setInLoveTime(300);
        r.clock().advanceMillis(1_000);
        List<Message> replies = send(r.companion(), r.player(), query(h, wolf, "minecraft:wolf",
                List.of(new CapabilityQuery(0, Revision.NONE), new CapabilityQuery(1, Revision.NONE))));
        assertTrue(h, replies.size() == 1 && replies.getFirst() instanceof Message.Result, "one RESULT " + replies);
        List<Answer> answers = ((Message.Result) replies.getFirst()).answers();
        assertValueEqual(h, 2, answers.size(), "two answers in one frame");
        assertTrue(h, EntityOwner.decode(answers.get(0).data()).owned(), "owner answer");
        assertTrue(h, EntityTimers.decode(answers.get(1).data()).inLove() != null, "timers answer");
        assertTrue(h, !answers.get(0).revision().equals(answers.get(1).revision()), "independent revisions");
        h.succeed();
    }

    @GameTest
    public void invalidTargetsAndLiveSwitch(GameTestHelper h) {
        Rig r = rig(h, "timers-invalid", false);
        var zombie = spawn(h, EraTypes.ZOMBIE);
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, r, zombie, Revision.NONE).status(), "a zombie has no timers");
        assertValueEqual(h, Status.UNAVAILABLE, ask(h, r, r.player(), Revision.NONE).status(), "never a player");
        Cow cow = spawn(h, EraTypes.COW);
        r.clock().advanceMillis(1_000);
        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(r.companion(), r.player(), query(h, cow,
                "minecraft:pig", List.of(new CapabilityQuery(0, Revision.NONE))))).status(), "wrong type");
        assertValueEqual(h, Status.OK, ask(h, r, cow, Revision.NONE).status(), "the cow");
        r.companion().reconfigure(new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, false, true, false,
                false));
        assertValueEqual(h, Status.UNSUPPORTED, ask(h, r, cow, Revision.NONE).status(), "turned off live");
        h.succeed();
    }
}
