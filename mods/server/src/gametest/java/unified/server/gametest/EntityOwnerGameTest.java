package unified.server.gametest;

import static unified.server.gametest.CompanionServerGameTest.LOGGER;
import static unified.server.gametest.CompanionServerGameTest.answer;
import static unified.server.gametest.CompanionServerGameTest.hello;
import static unified.server.gametest.CompanionServerGameTest.player;
import static unified.server.gametest.CompanionServerGameTest.send;

import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.util.ProblemReporter;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.EntityOwner;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Message;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.server.common.CompanionServer;

/**
 * {@code unified:entity_owner} (TI-O1) on a real dedicated game-test server through the shared core: owners of the
 * wolf group and the horse family, names only from the server's local user cache (the game-test server has no real
 * players online, so the online-owner path is covered by the client's integrated-host scene), names withheld by
 * policy, the provider off and turned off live, and every invalid target answered UNAVAILABLE. Nothing is changed.
 */
public class EntityOwnerGameTest {
    static final BlockPos AT = new BlockPos(1, 1, 1);
    /** With only the owner provider on, its grant is index 0. */
    static final int OWNER = 0;

    static CompanionServer companion(GameTestHelper h, boolean provider, boolean names) {
        return new CompanionServer(h.getLevel().getServer(),
                new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, provider, names, false, false), LOGGER,
                new ManualClock());
    }

    static Message.Query query(GameTestHelper h, int id, Entity e, int networkId, UUID uuid, String type,
            Revision known) {
        return new Message.Query(id, NamespacedId.parse(h.getLevel().dimension().identifier().toString()),
                new Target.Entity(networkId, uuid, NamespacedId.parse(type)),
                List.of(new CapabilityQuery(OWNER, known)));
    }

    static Answer ask(GameTestHelper h, CompanionServer c, FakePlayer p, int id, Entity e, Revision known) {
        return answer(h, send(c, p, query(h, id, e, e.getId(), e.getUUID(),
                BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), known)));
    }

    static <T extends net.minecraft.world.entity.Mob> T spawn(GameTestHelper h, EntityType<T> type) {
        T e = h.spawnWithNoFreeWill(type, AT);
        return e;
    }

    static CompoundTag saved(Entity e) {
        TagValueOutput out = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        e.saveWithoutId(out);
        CompoundTag tag = out.buildResult();
        // Position and motion can move by physics; the identity and ownership data must not.
        tag.remove("Pos");
        tag.remove("Motion");
        tag.remove("Rotation");
        tag.remove("FallDistance");
        tag.remove("OnGround");
        tag.remove("fall_distance");
        return tag;
    }

    @GameTest
    public void offeredByDefaultAndOffWhenTheAdministratorSaysSo(GameTestHelper h) {
        FakePlayer a = player(h, "owner-offer-a", h.absolutePos(AT), 2);
        h.assertTrue(hello(h, new CompanionServer(h.getLevel().getServer(), CompanionConfig.defaults(), LOGGER,
                new ManualClock()), a).grants().contains(EntityOwner.GRANT), "on by default");
        FakePlayer b = player(h, "owner-offer-b", h.absolutePos(AT), 2);
        h.assertTrue(!hello(h, companion(h, false, true), b).grants().contains(EntityOwner.GRANT),
                "not offered when off");
        h.succeed();
    }

    @GameTest
    public void wolfOwnersByNameFromTheLocalCacheOnly(GameTestHelper h) {
        CompanionServer c = companion(h, true, true);
        FakePlayer viewer = player(h, "owner-viewer", h.absolutePos(AT), 2);
        hello(h, c, viewer);
        Wolf wolf = spawn(h, net.minecraft.world.entity.EntityTypes.WOLF);

        Answer wild = ask(h, c, viewer, 1, wolf, Revision.NONE);
        h.assertValueEqual(Status.OK, wild.status(), "a wild wolf is answered");
        h.assertValueEqual(EntityOwner.none(), EntityOwner.decode(wild.data()), "no owner");

        UUID cached = UUID.nameUUIDFromBytes("owner-cached".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        h.getLevel().getServer().services().nameToIdCache().add(new NameAndId(cached, "CachedOwner"));
        wolf.setTame(true, false);
        wolf.setOwnerReference(EntityReference.of(cached));
        CompoundTag before = saved(wolf);
        Answer named = ask(h, c, viewer, 2, wolf, Revision.NONE);
        h.assertValueEqual(new EntityOwner(true, cached, "CachedOwner"), EntityOwner.decode(named.data()),
                "offline owner named from the server's user cache");
        Answer same = ask(h, c, viewer, 3, wolf, named.revision());
        h.assertValueEqual(Status.NOT_MODIFIED, same.status(), "unchanged owner: NOT_MODIFIED");

        UUID unknown = UUID.fromString("2b6c4c1e-0000-4000-8000-00000000abcd");
        wolf.setOwnerReference(EntityReference.of(unknown));
        Answer anonymous = ask(h, c, viewer, 4, wolf, named.revision());
        h.assertValueEqual(Status.OK, anonymous.status(), "a changed owner is sent in full");
        h.assertValueEqual(new EntityOwner(true, unknown, null), EntityOwner.decode(anonymous.data()),
                "no cached name: the name is absent, never guessed");
        wolf.setOwnerReference(EntityReference.of(cached));
        h.assertValueEqual(before, saved(wolf), "the wolf is unchanged by the queries");
        h.succeed();
    }

    @GameTest
    public void horseFamilyOwnerAndNamesWithheldByPolicy(GameTestHelper h) {
        FakePlayer owner = player(h, "owner-horse", h.absolutePos(AT), 30);
        h.getLevel().getServer().services().nameToIdCache().add(new NameAndId(owner.getUUID(), "HorseOwner"));
        Horse horse = spawn(h, net.minecraft.world.entity.EntityTypes.HORSE);
        CompanionServer named = companion(h, true, true);
        FakePlayer viewer = player(h, "owner-horse-viewer", h.absolutePos(AT), 2);
        hello(h, named, viewer);
        h.assertValueEqual(EntityOwner.none(), EntityOwner.decode(ask(h, named, viewer, 1, horse, Revision.NONE)
                .data()), "untamed horse: no owner");
        horse.tameWithName(owner);
        h.assertValueEqual(new EntityOwner(true, owner.getUUID(), "HorseOwner"),
                EntityOwner.decode(ask(h, named, viewer, 2, horse, Revision.NONE).data()), "horse owner by name");

        CompanionServer anonymous = companion(h, true, false);
        FakePlayer other = player(h, "owner-horse-anon", h.absolutePos(AT), 2);
        hello(h, anonymous, other);
        h.assertValueEqual(new EntityOwner(true, owner.getUUID(), null),
                EntityOwner.decode(ask(h, anonymous, other, 1, horse, Revision.NONE).data()),
                "entity_owner_names off: owner without a name");
        h.succeed();
    }

    @GameTest
    public void invalidTargetsAreUnavailable(GameTestHelper h) {
        CompanionServer c = companion(h, true, true);
        FakePlayer viewer = player(h, "owner-invalid", h.absolutePos(AT), 2);
        hello(h, c, viewer);
        Wolf wolf = spawn(h, net.minecraft.world.entity.EntityTypes.WOLF);
        wolf.setTame(true, false);
        wolf.setOwnerReference(EntityReference.of(viewer.getUUID()));
        String type = "minecraft:wolf";
        h.assertValueEqual(Status.UNAVAILABLE, answer(h, send(c, viewer, query(h, 1, wolf, wolf.getId(),
                UUID.randomUUID(), type, Revision.NONE))).status(), "UUID of another entity");
        h.assertValueEqual(Status.UNAVAILABLE, answer(h, send(c, viewer, query(h, 2, wolf, wolf.getId() + 100_000,
                wolf.getUUID(), type, Revision.NONE))).status(), "network id of nothing");
        h.assertValueEqual(Status.UNAVAILABLE, answer(h, send(c, viewer, query(h, 3, wolf, wolf.getId(),
                wolf.getUUID(), "minecraft:cat", Revision.NONE))).status(), "wrong type");
        Pig pig = spawn(h, net.minecraft.world.entity.EntityTypes.PIG);
        h.assertValueEqual(Status.UNAVAILABLE, ask(h, c, viewer, 4, pig, Revision.NONE).status(),
                "not an ownable animal");
        h.assertValueEqual(Status.UNAVAILABLE, ask(h, c, viewer, 5, viewer, Revision.NONE).status(),
                "a player is never a target");
        FakePlayer far = player(h, "owner-far", h.absolutePos(AT), 40);
        hello(h, c, far);
        h.assertValueEqual(Status.UNAVAILABLE, ask(h, c, far, 1, wolf, Revision.NONE).status(), "out of reach");
        wolf.discard();
        h.assertValueEqual(Status.UNAVAILABLE, ask(h, c, viewer, 6, wolf, Revision.NONE).status(),
                "removed entity (stale target)");
        h.succeed();
    }

    @GameTest
    public void turnedOffLiveIsUnsupported(GameTestHelper h) {
        CompanionServer c = companion(h, true, true);
        FakePlayer viewer = player(h, "owner-live", h.absolutePos(AT), 2);
        hello(h, c, viewer);
        Wolf wolf = spawn(h, net.minecraft.world.entity.EntityTypes.WOLF);
        h.assertValueEqual(Status.OK, ask(h, c, viewer, 1, wolf, Revision.NONE).status(), "answered while on");
        c.reconfigure(new CompanionConfig(true, false, false, 4, 8, 64, 5_000, false, false, true, false, false));
        h.assertValueEqual(Status.UNSUPPORTED, ask(h, c, viewer, 2, wolf, Revision.NONE).status(),
                "UNSUPPORTED once turned off live");
        h.succeed();
    }
}
