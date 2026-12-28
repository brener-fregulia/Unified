package unified.server.gametest;

import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.ServerboundPacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.negotiation.Extensions;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolLimits;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.message.Status;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.ValidationStep;
import unified.server.common.CompanionServer;
import unified.server.common.CompanionHost;
import unified.server.common.PacketOrder;
import unified.server.gametest.mixin.TrialSpawnerCooldownSetter;

/**
 * Unified Server Fabric on a real headless dedicated server (no client classes loaded). Frames go through the same
 * {@link CompanionServer#receive} the network receiver calls, with fake players; the Fabric network path itself is
 * covered by the client runtime tests (tests/server-runtime). Each test uses its own companion instance so that the
 * shared per-tick budgets of tests running in the same tick do not interfere.
 */
public class CompanionServerGameTest {
    static final Logger LOGGER = LoggerFactory.getLogger("unified_server_gametest");
    static final BlockPos SPAWNER = new BlockPos(1, 1, 1);

    /**
     * Default limits on a clock that only the test advances: processing then costs no measured time, so functional
     * checks never depend on machine speed or a cold JIT (which can spend milliseconds on the first frames, all of
     * which count against the time budget). The real budget with the system clock has its own test.
     */
    static CompanionServer companion(GameTestHelper h) {
        return companion(h, new ManualClock());
    }

    /** Like {@link #companion(GameTestHelper)}, with a clock the test advances (buckets and quiet windows). */
    static CompanionServer companion(GameTestHelper h, ManualClock clock) {
        return new CompanionServer(h.getLevel().getServer(), new CompanionConfig(true, true, false, 4, 8, 64, 5_000,
                false, false, false, false, false),
                LOGGER, clock);
    }

    static FakePlayer player(GameTestHelper h, String name, BlockPos absolute, double distance) {
        UUID id = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
        FakePlayer player = FakePlayer.get(h.getLevel(), new GameProfile(id, name));
        player.setPos(absolute.getX() + 0.5 + distance, absolute.getY(), absolute.getZ() + 0.5);
        return player;
    }

    static List<Message> send(CompanionServer companion, FakePlayer player, Message message) {
        return sendRaw(companion, player, Codec.encode(message, Direction.SERVERBOUND));
    }

    static List<Message> sendRaw(CompanionServer companion, FakePlayer player, byte[] frame) {
        List<Message> replies = new ArrayList<>();
        companion.receive(player, frame, bytes -> replies.add(Codec.decode(bytes, Direction.CLIENTBOUND)));
        return replies;
    }

    static Message.Welcome hello(GameTestHelper h, CompanionServer companion, FakePlayer player) {
        List<Message> replies = send(companion, player, new Message.Hello(1, 1));
        assertTrue(h, replies.size() == 1 && replies.getFirst() instanceof Message.Welcome, "WELCOME " + replies);
        return (Message.Welcome) replies.getFirst();
    }

    static Message.Query query(int id, ServerLevel level, BlockPos pos, String dimension, String block,
            Revision known) {
        return new Message.Query(id, NamespacedId.parse(dimension),
                new Target.Block(pos.getX(), pos.getY(), pos.getZ(), NamespacedId.parse(block)),
                List.of(new CapabilityQuery(0, known)));
    }

    static Message.Query query(int id, ServerLevel level, BlockPos pos) {
        return query(id, level, pos, level.dimension().identifier().toString(), "minecraft:trial_spawner",
                Revision.NONE);
    }

    static Answer answer(GameTestHelper h, List<Message> replies) {
        assertTrue(h, replies.size() == 1 && replies.getFirst() instanceof Message.Result, "RESULT " + replies);
        return ((Message.Result) replies.getFirst()).answers().getFirst();
    }

    /** Places a trial spawner in cooldown ending {@code ticks} from now. */
    static BlockPos coolingSpawner(GameTestHelper h, boolean ominous, long ticks) {
        h.setBlock(SPAWNER, Blocks.TRIAL_SPAWNER.defaultBlockState()
                .setValue(TrialSpawnerBlock.STATE, TrialSpawnerState.COOLDOWN)
                .setValue(TrialSpawnerBlock.OMINOUS, ominous));
        TrialSpawnerBlockEntity spawner = Checks.blockEntity(h, SPAWNER, TrialSpawnerBlockEntity.class);
        ((TrialSpawnerCooldownSetter) unified.server.common.era.EraSaves.trialState(spawner.getTrialSpawner()))
                .unifiedServerTest$setCooldownEndsAt(h.getLevel().getGameTime() + ticks);
        return h.absolutePos(SPAWNER);
    }

    @GameTest
    public void companionStartsOnTheDedicatedServer(GameTestHelper h) {
        CompanionServer running = CompanionHost.current();
        assertTrue(h, running != null, "the registered companion runs on this dedicated server");
        assertValueEqual(h, List.of(TrialSpawnerCooldown.GRANT, unified.protocol.capability.EntityOwner.GRANT,
                unified.protocol.capability.BlockProgress.GRANT, unified.protocol.capability.EntityTimers.GRANT, Extensions.OFFER_CHANGED, Extensions.SCHEMAS, Extensions.ADMIN), running.offer().enabled(), "advertised capabilities (SC9.2 extensions last)");
        h.succeed();
    }

    /** FORGE-003: a companion frame is handled after a packet that arrived before it, and never while that one waits. */
    @GameTest
    public void companionFramesKeepTheOrderOfPackets(GameTestHelper h) {
        var server = h.getLevel().getServer();
        List<String> order = new ArrayList<>();
        var listener = new OpenListener();
        CompletableFuture.runAsync(() -> { // as the network thread does
            PacketOrder.onServer(server, listener, () -> order.add("click"));
            PacketOrder.onServer(server, listener, () -> order.add("frame"));
            PacketOrder.onServer(server, listener, () -> {
                throw new IllegalStateException("expected by this test"); // logged; the queue goes on
            });
            PacketOrder.onServer(server, listener, () -> order.add("later"));
        }).join();
        assertValueEqual(h, List.of(), order, "nothing runs outside the packet queue");
        h.runAfterDelay(2, () -> {
            EraFixtures.drain(server);
            assertValueEqual(h, List.of("click", "frame", "later"), order, "the connection's order");
            h.succeed();
        });
    }

    /** A connection that accepts messages, without a network. */
    private static final class OpenListener implements ServerboundPacketListener {
        @Override
        public ConnectionProtocol protocol() {
            return ConnectionProtocol.PLAY;
        }

        @Override
        public void onDisconnect(DisconnectionDetails details) {
        }

        @Override
        public boolean isAcceptingMessages() {
            return true;
        }
    }

    @GameTest
    public void stateExistsOnlyForNegotiatedPlayers(GameTestHelper h) {
        CompanionServer companion = companion(h);
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer vanilla = player(h, "vanilla", pos, 2);
        assertValueEqual(h, List.of(), send(companion, vanilla, query(1, h.getLevel(), pos)),
                "a query without a session gets no reply");
        assertValueEqual(h, List.of(), sendRaw(companion, vanilla, new byte[] {0x55, 1, 2}),
                "garbage without a session gets no reply");
        assertValueEqual(h, 0, companion.sessionCount(), "no state for a player who never negotiated");

        FakePlayer old = player(h, "old-protocol", pos, 2);
        assertValueEqual(h, List.of(new Message.VersionMismatch(1, 1)), send(companion, old, new Message.Hello(2, 3)),
                "unsupported version");
        assertValueEqual(h, 0, companion.sessionCount(), "a mismatch creates no session");

        FakePlayer unified = player(h, "unified", pos, 2);
        Message.Welcome welcome = hello(h, companion, unified);
        assertValueEqual(h, List.of(TrialSpawnerCooldown.GRANT, Extensions.OFFER_CHANGED, Extensions.SCHEMAS),
                welcome.grants(), "grants");
        assertValueEqual(h, new ServerLimits(4, 8, 8), welcome.limits(), "limits");
        assertValueEqual(h, List.of(), send(companion, unified, new Message.Hello(1, 1)),
                "a second HELLO within a second is ignored");
        assertValueEqual(h, 1, companion.sessionCount(), "one session");
        assertValueEqual(h, List.of(), send(companion, unified, new Message.Bye()), "BYE has no reply");
        assertValueEqual(h, 0, companion.sessionCount(), "BYE ends the session");
        assertValueEqual(h, List.of(), send(companion, unified, new Message.Hello(1, 1)),
                "BYE does not reset the one-HELLO-per-second throttle");

        companion.disconnect(unified.getUUID()); // a new connection may negotiate at once
        hello(h, companion, unified);
        companion.disconnect(unified.getUUID());
        assertValueEqual(h, 0, companion.sessionCount(), "disconnect ends the session");
        assertValueEqual(h, 1, companion.helloEntries(), "only the old-protocol player's throttle entry is left");
        companion.disconnect(old.getUUID());
        assertValueEqual(h, 0, companion.helloEntries(), "and it goes with the connection");
        h.succeed();
    }

    @GameTest
    public void disabledProviderIsNotAdvertised(GameTestHelper h) {
        CompanionServer companion = new CompanionServer(h.getLevel().getServer(),
                new CompanionConfig(true, false, false, 4, 8, 64, 500, false, false, false, false, false), LOGGER,
                        new ManualClock());
        FakePlayer player = player(h, "disabled-provider", h.absolutePos(SPAWNER), 2);
        assertValueEqual(h, List.of(Extensions.OFFER_CHANGED, Extensions.SCHEMAS), hello(h, companion, player).grants(),
                "no provider advertised");
        Answer answer = answer(h, send(companion, player, query(1, h.getLevel(), coolingSpawner(h, false, 100))));
        assertValueEqual(h, Status.UNSUPPORTED, answer.status(), "an unadvertised capability is unsupported");
        h.succeed();
    }

    @GameTest
    public void exactCooldownIsReadWithoutChangingTheSpawner(GameTestHelper h) {
        CompanionServer companion = companion(h);
        ServerLevel level = h.getLevel();
        BlockPos pos = coolingSpawner(h, false, 36_000);
        FakePlayer player = player(h, "cooldown", pos, 2);
        hello(h, companion, player);

        TrialSpawnerBlockEntity spawner = Checks.blockEntity(h, SPAWNER, TrialSpawnerBlockEntity.class);
        CompoundTag before = spawner.saveWithoutMetadata(level.registryAccess());
        BlockState stateBefore = level.getBlockState(pos);

        long now = level.getGameTime();
        Answer answer = answer(h, send(companion, player, query(1, level, pos)));
        assertValueEqual(h, Status.OK, answer.status(), "status");
        assertValueEqual(h, TrialSpawnerCooldown.coolingDown(now, now + 36_000, false),
                TrialSpawnerCooldown.decode(answer.data()), "snapshot");
        assertValueEqual(h, TrialSpawnerCooldown.revision(true, now + 36_000, false), answer.revision(), "revision");

        Answer again = answer(h, send(companion, player, query(2, level, pos,
                level.dimension().identifier().toString(), "minecraft:trial_spawner", answer.revision())));
        assertValueEqual(h, Status.NOT_MODIFIED, again.status(), "unchanged cooldown with the known revision");

        assertValueEqual(h, before, spawner.saveWithoutMetadata(level.registryAccess()), "block entity unchanged");
        assertValueEqual(h, stateBefore, level.getBlockState(pos), "block state unchanged");

        BlockPos ominous = coolingSpawner(h, true, 72_000);
        TrialSpawnerCooldown data = TrialSpawnerCooldown.decode(
                answer(h, send(companion, player, query(3, level, ominous))).data());
        assertValueEqual(h, 72_000, data.snapshot().remainingTicks(), "Ominous spawner");
        h.succeed();
    }

    @GameTest
    public void spawnerNotCoolingDownSaysSo(GameTestHelper h) {
        CompanionServer companion = companion(h);
        h.setBlock(SPAWNER, Blocks.TRIAL_SPAWNER.defaultBlockState()
                .setValue(TrialSpawnerBlock.STATE, TrialSpawnerState.WAITING_FOR_PLAYERS));
        BlockPos pos = h.absolutePos(SPAWNER);
        FakePlayer player = player(h, "idle", pos, 2);
        hello(h, companion, player);
        Answer answer = answer(h, send(companion, player, query(1, h.getLevel(), pos)));
        assertValueEqual(h, TrialSpawnerCooldown.notCoolingDown(), TrialSpawnerCooldown.decode(answer.data()), "idle");
        h.succeed();
    }

    @GameTest
    public void frozenTicksAreReported(GameTestHelper h) {
        CompanionServer companion = companion(h);
        BlockPos pos = coolingSpawner(h, false, 600);
        FakePlayer player = player(h, "frozen", pos, 2);
        hello(h, companion, player);
        var ticks = h.getLevel().getServer().tickRateManager();
        ticks.setFrozen(true);
        try {
            Answer answer = answer(h, send(companion, player, query(1, h.getLevel(), pos)));
            assertTrue(h, TrialSpawnerCooldown.decode(answer.data()).snapshot().frozen(), "frozen flag");
        } finally {
            ticks.setFrozen(false);
        }
        h.succeed();
    }

    @GameTest
    public void untrustedTargetsAreRefusedWithoutLoadingChunks(GameTestHelper h) {
        CompanionServer companion = companion(h);
        ServerLevel level = h.getLevel();
        BlockPos pos = coolingSpawner(h, false, 1200);
        String overworld = level.dimension().identifier().toString();

        FakePlayer far = player(h, "far", pos, 30);
        hello(h, companion, far);
        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, far, query(1, level, pos))).status(), "far");
        assertValueEqual(h, ValidationStep.REACH, companion.lastStep(), "stopped at reach");

        FakePlayer near = player(h, "near", pos, 2);
        hello(h, companion, near);
        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, near, query(2, level, pos,
                "minecraft:the_nether", "minecraft:trial_spawner", Revision.NONE))).status(), "other dimension");
        assertValueEqual(h, ValidationStep.DIMENSION, companion.lastStep(), "stopped at dimension");

        BlockPos unloaded = pos.offset(160_000, 0, 160_000);
        assertTrue(h, level.getChunkSource().getChunkNow(unloaded.getX() >> 4, unloaded.getZ() >> 4) == null,
                "test chunk starts unloaded");
        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, near, query(3, level, unloaded))).status(),
                "unloaded");
        assertValueEqual(h, ValidationStep.LOADED, companion.lastStep(), "stopped at loaded");
        assertTrue(h, level.getChunkSource().getChunkNow(unloaded.getX() >> 4, unloaded.getZ() >> 4) == null,
                "the query did not load the chunk");

        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, near, query(4, level, pos, overworld,
                "minecraft:stone", Revision.NONE))).status(), "client claims another block");
        h.setBlock(SPAWNER, Blocks.STONE);
        assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, near, query(5, level, pos))).status(),
                "replaced block");
        h.succeed();
    }

    @GameTest
    public void abusiveClientsAreLimitedWithoutAffectingOthers(GameTestHelper h) {
        ManualClock clock = new ManualClock();
        CompanionServer companion = companion(h, clock);
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer noisy = player(h, "noisy", pos, 2);
        FakePlayer calm = player(h, "calm", pos, 2);
        hello(h, companion, noisy);
        hello(h, companion, calm);

        List<Message> replies = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            replies.addAll(send(companion, noisy, query(i, h.getLevel(), pos)));
        }
        assertValueEqual(h, ProtocolLimits.DEFAULT_BURST + 1, replies.size(),
                "burst answered, then one BUSY, then silence");
        assertTrue(h, replies.stream().limit(ProtocolLimits.DEFAULT_BURST).allMatch(m -> m instanceof Message.Result),
                "burst of eight answered: " + replies);
        assertValueEqual(h, new Message.Busy(ProtocolLimits.DEFAULT_BURST + 1, 250), replies.getLast(),
                "one BUSY with the bucket's hint");
        assertValueEqual(h, 91L, companion.stats().dropped(), "the rest dropped unread");

        clock.advanceMillis(250);
        assertTrue(h, answer(h, send(companion, noisy, query(200, h.getLevel(), pos))).status() == Status.OK,
                "answered again once the hint has passed");

        for (int i = 1; i < ProtocolLimits.MAX_MALFORMED_FRAMES; i++) {
            assertValueEqual(h, List.of(new Message.Failure(0, FailureCode.MALFORMED)),
                    sendRaw(companion, noisy, new byte[] {0x55, 0}), "malformed " + i);
            assertValueEqual(h, List.of(), sendRaw(companion, noisy, new byte[] {0x55, 0}),
                    "a second malformed frame in the quiet window gets no reply");
            clock.advanceMillis(250);
        }
        assertValueEqual(h, List.of(new Message.Failure(0, FailureCode.NOT_NEGOTIATED)),
                sendRaw(companion, noisy, new byte[] {0x55, 0}), "session closed");
        assertTrue(h, !companion.hasSession(noisy.getUUID()), "noisy session dropped");
        assertTrue(h, companion.hasSession(calm.getUUID()), "other players keep their session");
        assertTrue(h, answer(h, send(companion, calm, query(1, h.getLevel(), pos))).status() == Status.OK,
                "other players are still answered");
        h.succeed();
    }

    /**
     * Not a benchmark: one development measurement of the server-thread time of answered queries in one tick, and a
     * check that the global per-tick budget refuses the rest.
     */
    @GameTest
    public void globalBudgetAndIndicativeCost(GameTestHelper h) {
        CompanionServer companion = new CompanionServer(h.getLevel().getServer(), CompanionConfig.defaults(), LOGGER);
        BlockPos pos = coolingSpawner(h, false, 1200);
        int busy = 0;
        int answered = 0;
        int silent = 0;
        for (int p = 0; p < 12; p++) {
            FakePlayer player = player(h, "load-" + p, pos, 2);
            hello(h, companion, player);
            for (int i = 1; i <= ProtocolLimits.DEFAULT_BURST; i++) {
                List<Message> replies = send(companion, player, query(i, h.getLevel(), pos));
                if (replies.isEmpty()) {
                    silent++;
                } else if (replies.getFirst() instanceof Message.Busy) {
                    busy++;
                } else {
                    answered++;
                }
            }
        }
        CompanionEndpoint.Stats stats = companion.stats();
        LOGGER.info("Indicative cost: {} answered, {} busy, {} dropped in one tick; {} ns processed per answered query",
                answered, busy, silent, stats.processedNanos() / Math.max(1, answered));
        assertTrue(h, answered <= ProtocolLimits.DEFAULT_REQUESTS_PER_TICK, "at most 64 answered in one tick");
        assertTrue(h, busy <= 12, "at most one BUSY per player while its session is quiet: " + busy);
        assertValueEqual(h, 96, answered + busy + silent, "every query answered, refused or dropped");
        h.succeed();
    }
}
