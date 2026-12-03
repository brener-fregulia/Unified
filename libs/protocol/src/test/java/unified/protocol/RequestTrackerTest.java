package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.RequestTracker.Match.Kind;
import unified.protocol.request.TargetKey;

class RequestTrackerTest {
    static final NamespacedId OVERWORLD = NamespacedId.parse("minecraft:overworld");
    static final NamespacedId NETHER = NamespacedId.parse("minecraft:the_nether");
    static final Target SPAWNER = new Target.Block(1, 2, 3, NamespacedId.parse("minecraft:trial_spawner"));
    static final UUID HORSE_A = new UUID(1, 1);
    static final UUID HORSE_B = new UUID(1, 2);

    final FakeClock clock = new FakeClock();
    final RequestTracker tracker = new RequestTracker(clock);

    static TargetKey key(NamespacedId dimension, Target target, long generation) {
        return new TargetKey(9, dimension, target, generation);
    }

    @Test
    void currentTargetResponseMatches() {
        TargetKey key = key(OVERWORLD, SPAWNER, 1);
        tracker.observe(key);
        int id = tracker.issue(key);
        assertEquals(Kind.CURRENT, tracker.match(id).kind());
        assertEquals(Kind.UNKNOWN, tracker.match(id).kind(), "a duplicate response is not applied twice");
    }

    @Test
    void lateResponseAfterTargetChangeIsStale() {
        TargetKey spawner = key(OVERWORLD, SPAWNER, 1);
        tracker.observe(spawner);
        int old = tracker.issue(spawner);
        TargetKey horse = key(OVERWORLD,
                new Target.Entity(5, HORSE_A, NamespacedId.parse("minecraft:horse")), 2);
        tracker.observe(horse);
        int fresh = tracker.issue(horse);
        assertEquals(Kind.STALE, tracker.match(old).kind());
        assertEquals(Kind.CURRENT, tracker.match(fresh).kind());
    }

    @Test
    void sameCoordinatesAfterABlockReplacementAreStale() {
        tracker.observe(key(OVERWORLD, SPAWNER, 1));
        int before = tracker.issue(key(OVERWORLD, SPAWNER, 1));
        tracker.observe(key(OVERWORLD, SPAWNER, 2)); // client saw the block state change
        assertEquals(Kind.STALE, tracker.match(before).kind());
    }

    @Test
    void reusedEntityNetworkIdWithAnotherUuidIsStale() {
        NamespacedId horse = NamespacedId.parse("minecraft:horse");
        TargetKey first = key(OVERWORLD, new Target.Entity(5, HORSE_A, horse), 1);
        tracker.observe(first);
        int id = tracker.issue(first);
        TargetKey replaced = key(OVERWORLD, new Target.Entity(5, HORSE_B, horse), 1);
        assertNotEquals(first, replaced);
        tracker.observe(replaced);
        assertEquals(Kind.STALE, tracker.match(id).kind());
    }

    @Test
    void sameTargetInAnotherDimensionIsStale() {
        tracker.observe(key(OVERWORLD, SPAWNER, 1));
        int id = tracker.issue(key(OVERWORLD, SPAWNER, 1));
        tracker.observe(key(NETHER, SPAWNER, 1));
        assertEquals(Kind.STALE, tracker.match(id).kind());
    }

    @Test
    void unknownIdsAreIgnored() {
        assertEquals(Kind.UNKNOWN, tracker.match(1).kind());
        assertEquals(Kind.UNKNOWN, tracker.match(0).kind());
        assertEquals(Kind.UNKNOWN, tracker.match(-5).kind());
    }

    @Test
    void multiplePendingRequestsAreBoundedOldestFirst() {
        TargetKey key = key(OVERWORLD, SPAWNER, 1);
        tracker.observe(key);
        int first = tracker.issue(key);
        for (int i = 0; i < ProtocolLimits.MAX_PENDING_REQUESTS; i++) {
            tracker.issue(key);
        }
        assertEquals(ProtocolLimits.MAX_PENDING_REQUESTS, tracker.pendingCount());
        assertEquals(Kind.UNKNOWN, tracker.match(first).kind(), "evicted");
        assertEquals(Kind.CURRENT, tracker.match(first + 1).kind());
    }

    @Test
    void timedOutRequestsExpire() {
        TargetKey key = key(OVERWORLD, SPAWNER, 1);
        tracker.observe(key);
        int id = tracker.issue(key);
        clock.advanceMillis(ProtocolLimits.QUERY_TIMEOUT_MILLIS);
        assertEquals(List.of(key), tracker.expire());
        assertEquals(Kind.UNKNOWN, tracker.match(id).kind());
    }

    @Test
    void clearForgetsEverythingOnDisconnectOrDimensionChange() {
        TargetKey key = key(OVERWORLD, SPAWNER, 1);
        tracker.observe(key);
        int id = tracker.issue(key);
        tracker.clear();
        assertEquals(Kind.UNKNOWN, tracker.match(id).kind());
        assertEquals(null, tracker.current());
    }

    @Test
    void keysRequireASession() {
        assertThrows(ProtocolException.class, () -> new TargetKey(0, OVERWORLD, SPAWNER, 1));
    }
}
