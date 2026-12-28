package unified.server.gametest;

import static unified.server.gametest.Checks.assertTrue;
import static unified.server.gametest.Checks.assertValueEqual;
import static unified.server.gametest.CompanionServerGameTest.answer;
import static unified.server.gametest.CompanionServerGameTest.companion;
import static unified.server.gametest.CompanionServerGameTest.coolingSpawner;
import static unified.server.gametest.CompanionServerGameTest.hello;
import static unified.server.gametest.CompanionServerGameTest.player;
import static unified.server.gametest.CompanionServerGameTest.query;
import static unified.server.gametest.CompanionServerGameTest.send;
import static unified.server.gametest.CompanionServerGameTest.sendRaw;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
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
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.ValidationStep;
import unified.server.common.CompanionServer;

/**
 * SC3 security and lifecycle checks of the Fabric adapter (docs/architecture/unified-server-companion.md §9). Like
 * {@link CompanionServerGameTest}, frames go straight into {@link CompanionServer#receive} from fake players: these
 * tests cover what the companion does with a frame, not Fabric's transport. Fake player names are unique per test
 * because Fabric caches fake players per profile.
 */
public class CompanionSecurityGameTest {
    private static final Message.Failure MALFORMED = new Message.Failure(0, FailureCode.MALFORMED);

    @GameTest
    public void malformedOversizedAndUnexpectedFramesAreBounded(GameTestHelper h) {
        ManualClock clock = new ManualClock();
        CompanionServer companion = companion(h, clock);
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer vanilla = player(h, "sec-vanilla", pos, 2);
        FakePlayer unified = player(h, "sec-unified", pos, 2);
        hello(h, companion, unified);

        byte[] oversized = new byte[ProtocolLimits.MAX_SERVERBOUND_FRAME + 1];
        oversized[0] = 0x10;
        List<byte[]> bad = List.of(new byte[0], new byte[] {0x55}, oversized,
                // Clientbound messages sent serverbound.
                Codec.encode(new Message.Welcome(1, 7, List.of(TrialSpawnerCooldown.GRANT), new ServerLimits(4, 8, 8)),
                        Direction.CLIENTBOUND),
                Codec.encode(new Message.Busy(1, 50), Direction.CLIENTBOUND),
                Codec.encode(new Message.Result(1, List.of(Answer.of(0, Status.UNAVAILABLE))), Direction.CLIENTBOUND));
        for (byte[] frame : bad) {
            assertValueEqual(h, List.of(), sendRaw(companion, vanilla, frame), "no reply without a session");
            assertValueEqual(h, List.of(MALFORMED), sendRaw(companion, unified, frame),
                    "malformed in a session: " + java.util.HexFormat.of().formatHex(frame, 0, Math.min(frame.length,
                            8)));
            clock.advanceMillis(250); // past the quiet window that follows a FAILURE
        }
        assertTrue(h, !companion.hasSession(vanilla.getUUID()), "no state for the vanilla player");
        assertTrue(h, companion.hasSession(unified.getUUID()), "a few malformed frames do not end a session");
        assertValueEqual(h, Status.OK, answer(h, send(companion, unified, query(1, h.getLevel(), pos))).status(),
                "the session keeps working");
        h.succeed();
    }

    @GameTest
    public void unknownGrantIndicesAndForgedRevisionsAreHarmless(GameTestHelper h) {
        CompanionServer companion = companion(h);
        ServerLevel level = h.getLevel();
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer player = player(h, "sec-indices", pos, 2);
        hello(h, companion, player);
        Target.Block target = new Target.Block(pos.getX(), pos.getY(), pos.getZ(),
                NamespacedId.parse("minecraft:trial_spawner"));
        NamespacedId dimension = NamespacedId.parse(level.dimension().identifier().toString());

        List<Message> mixed = send(companion, player, new Message.Query(Integer.MAX_VALUE, dimension, target,
                List.of(new CapabilityQuery(0, Revision.NONE), new CapabilityQuery(5, Revision.NONE),
                        new CapabilityQuery(31, Revision.of(1)))));
        assertTrue(h, mixed.size() == 1 && mixed.getFirst() instanceof Message.Result, "one RESULT " + mixed);
        Message.Result result = (Message.Result) mixed.getFirst();
        assertValueEqual(h, Integer.MAX_VALUE, result.requestId(), "the request id is echoed, not interpreted");
        assertValueEqual(h, List.of(Status.OK, Status.UNSUPPORTED, Status.UNSUPPORTED),
                result.answers().stream().map(Answer::status).toList(), "statuses");

        Revision real = result.answers().getFirst().revision();
        for (Revision forged : List.of(Revision.of(0), Revision.of(real.value() + 1), Revision.of(Long.MIN_VALUE))) {
            Answer answer = answer(h, send(companion, player, query(2, level, pos,
                    dimension.toString(), "minecraft:trial_spawner", forged)));
            assertValueEqual(h, Status.OK, answer.status(), "a revision the server never issued gets data");
        }
        h.succeed();
    }

    @GameTest
    public void aReplacedSpawnerNeverInheritsTheOldCooldown(GameTestHelper h) {
        CompanionServer companion = companion(h);
        ServerLevel level = h.getLevel();
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer player = player(h, "sec-replaced", pos, 2);
        hello(h, companion, player);
        Answer first = answer(h, send(companion, player, query(1, level, pos)));

        coolingSpawner(h, false, 600); // a different spawner in the same place and block state
        Answer second = answer(h, send(companion, player, query(2, level, pos,
                level.dimension().identifier().toString(), "minecraft:trial_spawner", first.revision())));
        assertValueEqual(h, Status.OK, second.status(), "the old revision does not match the new spawner");
        assertValueEqual(h, 600, TrialSpawnerCooldown.decode(second.data()).snapshot().remainingTicks(),
                "the new spawner's own cooldown");
        h.succeed();
    }

    @GameTest
    public void positionsOutsideTheWorldNeverLoadChunks(GameTestHelper h) {
        CompanionServer companion = companion(h);
        ServerLevel level = h.getLevel();
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer player = player(h, "sec-bounds", pos, 2);
        hello(h, companion, player);
        int chunksBefore = level.getChunkSource().getLoadedChunksCount();
        List<BlockPos> outside = List.of(new BlockPos(pos.getX(), ProtocolLimits.MAX_Y, pos.getZ()),
                new BlockPos(pos.getX(), ProtocolLimits.MIN_Y, pos.getZ()),
                new BlockPos(ProtocolLimits.MAX_HORIZONTAL_COORDINATE - 1, 64,
                        -ProtocolLimits.MAX_HORIZONTAL_COORDINATE + 1));
        int id = 1;
        for (BlockPos target : outside) {
            assertValueEqual(h, Status.UNAVAILABLE, answer(h, send(companion, player, query(id++, level, target)))
                    .status(), "unavailable at " + target);
            assertValueEqual(h, ValidationStep.LOADED, companion.lastStep(), "stopped before reading at " + target);
        }
        assertValueEqual(h, chunksBefore, level.getChunkSource().getLoadedChunksCount(), "no chunk loaded");
        h.succeed();
    }

    @GameTest
    public void framesFromDisconnectedPlayersAreIgnored(GameTestHelper h) {
        CompanionServer companion = companion(h);
        FakePlayer player = player(h, "sec-gone", h.absolutePos(CompanionServerGameTest.SPAWNER), 2);
        hello(h, companion, player);
        player.disconnect();
        companion.disconnect(player.getUUID());
        assertValueEqual(h, List.of(), send(companion, player, new Message.Hello(1, 1)),
                "a HELLO handled after the disconnect gets no reply");
        assertValueEqual(h, 0, companion.sessionCount(), "and opens no session that nothing would remove");
        h.succeed();
    }

    @GameTest
    public void reconnectStormsLeaveNoState(GameTestHelper h) {
        CompanionServer companion = companion(h);
        BlockPos pos = h.absolutePos(CompanionServerGameTest.SPAWNER);
        List<FakePlayer> players = new ArrayList<>();
        for (int p = 0; p < 50; p++) {
            players.add(player(h, "sec-storm-" + p, pos, 2));
        }
        int welcomes = 0;
        for (int round = 0; round < 20; round++) {
            for (FakePlayer player : players) {
                welcomes += send(companion, player, new Message.Hello(1, 1)).size();
                companion.disconnect(player.getUUID());
            }
        }
        assertValueEqual(h, 1000, welcomes, "every new connection negotiates");
        assertValueEqual(h, 0, companion.sessionCount(), "nothing left after the storm");

        FakePlayer spammer = players.getFirst();
        int replies = 0;
        for (int i = 0; i < 1000; i++) {
            replies += send(companion, spammer, new Message.Hello(1, 1)).size();
        }
        assertValueEqual(h, 1, replies, "repeated HELLOs within one second are answered once");
        assertValueEqual(h, 1, companion.sessionCount(), "one session per player");
        h.succeed();
    }

    @GameTest(maxTicks = 100)
    public void renegotiationReplacesTheSession(GameTestHelper h) {
        CompanionServer companion = companion(h);
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer player = player(h, "sec-renegotiate", pos, 2);
        long first = hello(h, companion, player).sessionId();
        h.runAfterDelay(21, () -> {
            long second = hello(h, companion, player).sessionId();
            assertTrue(h, first != second, "a new session id");
            assertValueEqual(h, 1, companion.sessionCount(), "the old session was replaced, not kept");
            assertValueEqual(h, Status.OK, answer(h, send(companion, player, query(1, h.getLevel(), pos))).status(),
                    "the new session works");
            h.succeed();
        });
    }

    /**
     * Deterministic fuzzing: random frames, and valid frames with random byte changes, from a negotiated and a
     * non-negotiated player. Every reply must decode and fit the clientbound limit, and state stays bounded.
     */
    @GameTest
    public void randomTrafficKeepsStateAndRepliesBounded(GameTestHelper h) {
        ManualClock clock = new ManualClock();
        CompanionServer companion = companion(h, clock);
        ServerLevel level = h.getLevel();
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer vanilla = player(h, "sec-fuzz-vanilla", pos, 2);
        FakePlayer unified = player(h, "sec-fuzz-unified", pos, 2);
        hello(h, companion, unified);
        List<byte[]> seeds = List.of(Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND),
                Codec.encode(query(1, level, pos), Direction.SERVERBOUND),
                Codec.encode(new Message.Bye(), Direction.SERVERBOUND));
        SplittableRandom random = new SplittableRandom(0x5C3L);
        int frames = 20_000;
        int[] replies = {0};
        int[] largest = {0};
        for (int i = 0; i < frames; i++) {
            byte[] frame;
            if (random.nextBoolean()) {
                frame = new byte[random.nextInt(ProtocolLimits.MAX_SERVERBOUND_FRAME + 2)];
                random.nextBytes(frame);
            } else {
                byte[] seed = seeds.get(random.nextInt(seeds.size()));
                frame = seed.clone();
                for (int flips = 1 + random.nextInt(3); flips > 0; flips--) {
                    frame[random.nextInt(frame.length)] = (byte) random.nextInt(256);
                }
            }
            FakePlayer from = random.nextBoolean() ? vanilla : unified;
            clock.advanceMillis(300); // past any quiet window: every admitted frame is really decoded
            if (!companion.hasSession(unified.getUUID())) { // closed after malformed frames: reconnect
                companion.disconnect(unified.getUUID());
                hello(h, companion, unified);
            }
            companion.receive(from, frame, bytes -> {
                Codec.decode(bytes, Direction.CLIENTBOUND); // throws if the server sent something invalid
                replies[0]++;
                largest[0] = Math.max(largest[0], bytes.length);
            });
        }
        assertTrue(h, companion.sessionCount() <= 2, "sessions bounded by players: " + companion.sessionCount());
        assertTrue(h, replies[0] <= frames, "at most one reply per frame: " + replies[0]);
        assertTrue(h, largest[0] <= ProtocolLimits.MAX_CLIENTBOUND_FRAME, "replies within limits: " + largest[0]);
        CompanionServerGameTest.LOGGER.info("Fuzz: {} frames, {} replies, largest {} bytes, stats {}", frames,
                replies[0], largest[0], companion.stats());
        h.succeed();
    }

    /**
     * Q-SC13: a flood costs one reply per quiet window, not one per frame, and frames that can be refused from their
     * first byte are never decoded.
     */
    @GameTest
    public void floodsGetBoundedRepliesAndNoDecoding(GameTestHelper h) {
        ManualClock clock = new ManualClock();
        CompanionServer companion = companion(h, clock);
        ServerLevel level = h.getLevel();
        BlockPos pos = coolingSpawner(h, false, 1200);
        FakePlayer flooder = player(h, "sec-flood", pos, 2);
        FakePlayer vanilla = player(h, "sec-flood-vanilla", pos, 2);
        hello(h, companion, flooder);
        byte[] valid = Codec.encode(query(1, level, pos), Direction.SERVERBOUND);
        byte[] junk = new byte[] {0x55, 1, 2, 3};
        int[] replies = {0};
        for (int i = 0; i < 10_000; i++) {
            companion.receive(flooder, i % 2 == 0 ? valid : junk, bytes -> replies[0]++);
            companion.receive(vanilla, junk, bytes -> replies[0]++);
            companion.receive(vanilla, valid, bytes -> replies[0]++);
        }
        CompanionEndpoint.Stats stats = companion.stats();
        assertTrue(h, replies[0] <= ProtocolLimits.DEFAULT_BURST + 2,
                "30,000 frames, a handful of replies: " + replies[0] + " " + stats);
        assertTrue(h, stats.queries() + stats.malformed() <= ProtocolLimits.DEFAULT_BURST + 2,
                "almost nothing decoded: " + stats);
        assertValueEqual(h, 20_000L, stats.ignored(), "every vanilla frame dropped from its first byte");
        assertTrue(h, !companion.hasSession(vanilla.getUUID()), "no state for the vanilla player");
        assertTrue(h, companion.hasSession(flooder.getUUID()), "the flood does not close the session by itself");

        clock.advanceMillis(1_000);
        Answer after = answer(h, send(companion, flooder, query(2, level, pos)));
        assertValueEqual(h, Status.OK, after.status(), "answered normally once the flood stops");
        h.succeed();
    }
}
