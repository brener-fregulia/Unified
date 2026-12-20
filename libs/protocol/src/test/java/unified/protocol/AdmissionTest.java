package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.server.Admission;
import unified.protocol.server.Admission.Verdict;
import unified.protocol.server.RequestBudget;
import unified.protocol.server.ServerSession;
import unified.protocol.server.TimeBudget;

/** Early admission before decoding (SC3.1, Q-SC13). */
class AdmissionTest {
    private final FakeClock clock = new FakeClock();
    private final TimeBudget time = new TimeBudget(500_000);
    private final Admission admission = new Admission(new RequestBudget(64), time, clock);

    private ServerSession session() {
        return ServerSession.open(new Message.Welcome(1, 5, List.of(), ServerLimits.defaults()), clock);
    }

    private static byte[] query(int requestId) {
        return Codec.encode(new Message.Query(requestId, NamespacedId.parse("minecraft:overworld"),
                new Target.Block(1, 2, 3, NamespacedId.parse("minecraft:trial_spawner")),
                List.of(new CapabilityQuery(0, Revision.NONE))), Direction.SERVERBOUND);
    }

    private static final byte[] HELLO = Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND);
    private static final byte[] BYE = Codec.encode(new Message.Bye(), Direction.SERVERBOUND);

    @Test
    void withoutASessionOnlyHelloIsDecoded() {
        assertEquals(Verdict.DECODE, admission.admit(null, HELLO, 0));
        for (byte[] frame : List.of(query(1), BYE, new byte[0], new byte[] {0x55}, new byte[300])) {
            assertEquals(Verdict.DROP_UNNEGOTIATED, admission.admit(null, frame, 0));
        }
    }

    @Test
    void queriesWithinLimitsAreAdmittedAndOtherTypesDecoded() {
        ServerSession session = session();
        assertEquals(Verdict.QUERY_ADMITTED, admission.admit(session, query(1), 0));
        for (byte[] frame : List.of(HELLO, BYE, new byte[0], new byte[] {0x55}, new byte[300])) {
            assertEquals(Verdict.DECODE, admission.admit(session, frame, 0), "decoded and judged by the codec");
        }
    }

    @Test
    void anEmptyBucketAnswersBusyOnceThenDropsUntilTheHint() {
        ServerSession session = session();
        for (int i = 0; i < ProtocolLimits.DEFAULT_BURST; i++) {
            assertEquals(Verdict.QUERY_ADMITTED, admission.admit(session, query(i + 1), 0));
        }
        assertEquals(Verdict.BUSY_PLAYER, admission.admit(session, query(9), 0));
        assertEquals(250, admission.retryMillis(), "one token at 4 per second");
        for (int i = 0; i < 1000; i++) {
            assertEquals(Verdict.DROP_QUIET, admission.admit(session, query(10 + i), 0), "silent during the window");
        }
        clock.advanceMillis(249);
        assertEquals(Verdict.DROP_QUIET, admission.admit(session, query(2000), 0));
        clock.advanceMillis(1);
        assertEquals(Verdict.QUERY_ADMITTED, admission.admit(session, query(2001), 0), "recovers after the hint");
    }

    @Test
    void spentGlobalBudgetsAnswerBusyForOneTick() {
        ServerSession a = session();
        ServerSession b = session();
        time.charge(7, 500_000);
        assertEquals(Verdict.BUSY_SERVER, admission.admit(a, query(1), 7));
        assertEquals(Admission.RETRY_NEXT_TICK_MILLIS, admission.retryMillis());
        assertEquals(Verdict.DROP_QUIET, admission.admit(a, query(2), 7));
        assertEquals(Verdict.BUSY_SERVER, admission.admit(b, query(1), 7), "each player is told once");
        clock.advanceMillis(50);
        assertEquals(Verdict.QUERY_ADMITTED, admission.admit(a, query(3), 8), "next tick, new budget");
    }

    @Test
    void theRequestCountBudgetIsSharedAndResetsPerTick() {
        Admission small = new Admission(new RequestBudget(2), new TimeBudget(500_000), clock);
        assertEquals(Verdict.QUERY_ADMITTED, small.admit(session(), query(1), 0));
        assertEquals(Verdict.QUERY_ADMITTED, small.admit(session(), query(1), 0));
        assertEquals(Verdict.BUSY_SERVER, small.admit(session(), query(1), 0));
        assertEquals(Verdict.QUERY_ADMITTED, small.admit(session(), query(1), 1));
    }

    /** SA4.1 [Approved 2026-12-20, PO]: Shulker Access frames have their own time budget; the request count stays shared. */
    @Test
    void shulkerAccessFramesUseTheirOwnTimeBudget() {
        TimeBudget general = new TimeBudget(500_000);
        TimeBudget shulker = new TimeBudget(1_500_000);
        Admission split = new Admission(new RequestBudget(64), general, shulker, clock);
        byte[] action = {(byte) unified.protocol.message.MessageType.SA_ACTION.code()};
        byte[] admin = {(byte) unified.protocol.message.MessageType.ADMIN_REQUEST.code()};
        ServerSession a = session();
        ServerSession b = session();

        split.charge(4, 1_400_000, action);
        assertEquals(1_400_000, shulker.spent(4), "a Shulker Access frame is charged to its own budget");
        assertEquals(0, general.spent(4), "and never to the general one");
        assertEquals(Verdict.DECODE, split.admit(a, action, 4), "1.4 ms of 1.5 ms: still admitted");
        assertEquals(Verdict.QUERY_ADMITTED, split.admit(b, query(1), 4), "queries do not see Shulker Access work");

        split.charge(4, 100_000, action);
        assertEquals(Verdict.ADMIN_BUSY, split.admit(a, action, 4), "spent: BUSY before decoding");
        assertEquals(Verdict.QUERY_ADMITTED, split.admit(b, query(2), 4), "queries keep their whole budget");
        assertEquals(Verdict.DECODE, split.admit(b, admin, 4), "so do admin requests");

        split.charge(5, 500_000, query(3));
        assertEquals(Verdict.BUSY_SERVER, split.admit(b, query(3), 5), "the general budget is spent");
        assertEquals(Verdict.DECODE, split.admit(a, action, 5), "Shulker Access is not starved by queries");
        assertEquals(Verdict.ADMIN_BUSY, split.admit(a, admin, 5), "admin requests stay on the general budget");
        assertEquals(Verdict.DECODE, split.admit(a, action, 6), "both reset per tick");
    }

    @Test
    void theRequestCountStaysSharedWithShulkerAccess() {
        Admission small = new Admission(new RequestBudget(2), new TimeBudget(500_000), new TimeBudget(1_500_000),
                clock);
        byte[] spread = {(byte) unified.protocol.message.MessageType.SA_SPREAD.code()};
        assertEquals(Verdict.DECODE, small.admit(session(), spread, 0));
        assertEquals(Verdict.QUERY_ADMITTED, small.admit(session(), query(1), 0));
        assertEquals(Verdict.ADMIN_BUSY, small.admit(session(), spread, 0), "64 per tick, every frame counted");
        assertEquals(Verdict.BUSY_SERVER, small.admit(session(), query(2), 0));
    }

    @Test
    void failuresQuietTheSessionBriefly() {
        ServerSession session = session();
        admission.quietAfterFailure(session);
        assertEquals(Verdict.DROP_QUIET, admission.admit(session, HELLO, 0));
        assertEquals(Verdict.DROP_QUIET, admission.admit(session, new byte[] {0x55}, 0));
        clock.advanceMillis(Admission.QUIET_AFTER_FAILURE_NANOS / 1_000_000);
        assertEquals(Verdict.DECODE, admission.admit(session, new byte[] {0x55}, 0));
        assertFalse(session.quietAt(clock.nanos()));
    }

    @Test
    void chargedWorkCountsAgainstTheTimeBudget() {
        admission.charge(3, 499_999);
        assertTrue(time.hasRemaining(3));
        admission.charge(3, 1);
        assertFalse(time.hasRemaining(3));
    }

    @Test
    void requestIdsArePeekedWithoutDecoding() {
        assertEquals(1, Admission.peekRequestId(query(1)));
        assertEquals(300, Admission.peekRequestId(query(300)));
        assertEquals(Integer.MAX_VALUE, Admission.peekRequestId(query(Integer.MAX_VALUE)));
        assertEquals(-1, Admission.peekRequestId(new byte[] {0x10}), "truncated");
        assertEquals(-1, Admission.peekRequestId(new byte[] {0x10, 0}), "zero is not a request id");
        assertEquals(-1, Admission.peekRequestId(new byte[] {0x10, (byte) 0x80, (byte) 0x80, (byte) 0x80,
                (byte) 0x80, (byte) 0x80}), "too long");
        assertEquals(-1, Admission.peekRequestId(new byte[] {0x10, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF,
                (byte) 0xFF, 0x0F}), "negative");
    }
}
