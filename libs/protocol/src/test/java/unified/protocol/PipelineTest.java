package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.message.ServerLimits;
import unified.protocol.message.Status;
import unified.protocol.server.Extracted;
import unified.protocol.server.QueryPipeline;
import unified.protocol.server.QueryPipeline.Outcome;
import unified.protocol.server.RequestBudget;
import unified.protocol.server.ServerSession;
import unified.protocol.server.TargetChecks;
import unified.protocol.server.TimeBudget;
import unified.protocol.server.ValidationStep;

/** The validation order future adapters inherit; the live-world checks are recording fakes. */
class PipelineTest {
    static final Grant COOLDOWN = VectorsTest.COOLDOWN;
    static final Grant OWNER = VectorsTest.OWNER;
    static final NamespacedId OVERWORLD = NamespacedId.parse("minecraft:overworld");
    static final Target SPAWNER = new Target.Block(0, 64, 0, NamespacedId.parse("minecraft:trial_spawner"));

    final FakeClock clock = new FakeClock();

    /** Passes everything unless told otherwise, and records each call in order. */
    static final class Checks implements TargetChecks {
        final List<ValidationStep> calls = new ArrayList<>();
        boolean dimension = true;
        boolean loaded = true;
        boolean reach = true;
        boolean type = true;
        boolean permitted = true;
        Extracted data = new Extracted(Revision.of(42), new byte[] {1, 2, 3});
        RuntimeException failure;
        Runnable onExtract = () -> { };

        @Override
        public boolean inPlayerDimension(NamespacedId d) {
            calls.add(ValidationStep.DIMENSION);
            return dimension;
        }

        @Override
        public boolean isLoaded(Target t) {
            calls.add(ValidationStep.LOADED);
            return loaded;
        }

        @Override
        public boolean withinReach(Target t) {
            calls.add(ValidationStep.REACH);
            return reach;
        }

        @Override
        public boolean typeMatches(Target t, Grant g) {
            calls.add(ValidationStep.TARGET_TYPE);
            return type;
        }

        @Override
        public boolean permitted(Grant g) {
            calls.add(ValidationStep.PERMISSION);
            return permitted;
        }

        @Override
        public Extracted extract(Target t, Grant g, CapabilityQuery q) {
            calls.add(ValidationStep.EXTRACTION);
            onExtract.run();
            if (failure != null) {
                throw failure;
            }
            return data;
        }
    }

    ServerSession session(Grant... grants) {
        return ServerSession.open(new Message.Welcome(1, 5, List.of(grants), ServerLimits.defaults()), clock);
    }

    static Message.Query query(int id, Revision known) {
        return new Message.Query(id, OVERWORLD, SPAWNER, List.of(new CapabilityQuery(0, known)));
    }

    QueryPipeline pipeline() {
        return QueryPipeline.withDefaults(clock);
    }

    static Answer only(Outcome outcome) {
        return assertInstanceOf(Message.Result.class, outcome.reply()).answers().getFirst();
    }

    @Test
    void stepsRunInTheSpecifiedOrderAndDataIsReturned() {
        Checks checks = new Checks();
        Outcome outcome = pipeline().answer(session(COOLDOWN), query(1, Revision.NONE), 0, checks);
        assertEquals(List.of(ValidationStep.DIMENSION, ValidationStep.LOADED, ValidationStep.REACH,
                ValidationStep.TARGET_TYPE, ValidationStep.PERMISSION, ValidationStep.EXTRACTION), checks.calls);
        assertEquals(ValidationStep.RESPONSE, outcome.step());
        assertEquals(Answer.ok(0, Revision.of(42), new byte[] {1, 2, 3}), only(outcome));
    }

    @Test
    void noSessionMeansNoReplyAndNoChecks() {
        Checks checks = new Checks();
        Outcome outcome = pipeline().answer(null, query(1, Revision.NONE), 0, checks);
        assertEquals(ValidationStep.SESSION, outcome.step());
        assertNull(outcome.reply());
        assertEquals(List.of(), checks.calls);
    }

    @Test
    void closedSessionIsToldToStop() {
        ServerSession session = session(COOLDOWN);
        while (!session.recordMalformed()) {
            // reach the malformed limit
        }
        Outcome outcome = pipeline().answer(session, query(3, Revision.NONE), 0, new Checks());
        assertEquals(new Message.Failure(3, FailureCode.NOT_NEGOTIATED), outcome.reply());
    }

    @Test
    void firstFailingWorldStepStopsEverythingAfterIt() {
        for (ValidationStep failing : List.of(ValidationStep.DIMENSION, ValidationStep.LOADED, ValidationStep.REACH)) {
            Checks checks = new Checks();
            checks.dimension = failing != ValidationStep.DIMENSION;
            checks.loaded = failing != ValidationStep.LOADED;
            checks.reach = failing != ValidationStep.REACH;
            Outcome outcome = pipeline().answer(session(COOLDOWN), query(1, Revision.NONE), 0, checks);
            assertEquals(failing, outcome.step());
            assertEquals(failing, checks.calls.getLast());
            assertEquals(Answer.of(0, Status.UNAVAILABLE), only(outcome));
        }
    }

    @Test
    void ungrantedIndexIsUnsupportedWithoutTouchingTheTarget() {
        Checks checks = new Checks();
        Message.Query query = new Message.Query(1, OVERWORLD, SPAWNER, List.of(new CapabilityQuery(5, Revision.NONE)));
        Outcome outcome = pipeline().answer(session(COOLDOWN), query, 0, checks);
        assertEquals(Answer.of(5, Status.UNSUPPORTED), only(outcome));
        assertEquals(false, checks.calls.contains(ValidationStep.EXTRACTION));
    }

    @Test
    void capabilityForAnotherTargetKindIsUnavailable() {
        Checks checks = new Checks();
        Outcome outcome = pipeline().answer(session(OWNER), query(1, Revision.NONE), 0, checks);
        assertEquals(Answer.of(0, Status.UNAVAILABLE), only(outcome));
        assertEquals(false, checks.calls.contains(ValidationStep.TARGET_TYPE));
    }

    @Test
    void replacedTargetIsUnavailable() {
        Checks checks = new Checks();
        checks.type = false;
        assertEquals(Answer.of(0, Status.UNAVAILABLE),
                only(pipeline().answer(session(COOLDOWN), query(1, Revision.NONE), 0, checks)));
        assertEquals(false, checks.calls.contains(ValidationStep.EXTRACTION));
    }

    @Test
    void matchingRevisionNeverBypassesPermission() {
        Checks checks = new Checks();
        checks.permitted = false;
        Outcome outcome = pipeline().answer(session(COOLDOWN), query(1, Revision.of(42)), 0, checks);
        assertEquals(Answer.of(0, Status.DENIED), only(outcome));
        assertEquals(false, checks.calls.contains(ValidationStep.EXTRACTION));
    }

    @Test
    void matchingRevisionAfterAuthorizationIsNotModified() {
        Checks checks = new Checks();
        assertEquals(Answer.of(0, Status.NOT_MODIFIED),
                only(pipeline().answer(session(COOLDOWN), query(1, Revision.of(42)), 0, checks)));
        assertEquals(ValidationStep.PERMISSION, checks.calls.get(4), "permission was checked first");
    }

    @Test
    void providerWithoutRevisionAlwaysSendsData() {
        Checks checks = new Checks();
        checks.data = new Extracted(Revision.NONE, new byte[] {9});
        assertEquals(Answer.ok(0, Revision.NONE, new byte[] {9}),
                only(pipeline().answer(session(COOLDOWN), query(1, Revision.of(42)), 0, checks)));
    }

    @Test
    void changedRevisionSendsData() {
        Checks checks = new Checks();
        assertEquals(Status.OK, only(pipeline().answer(session(COOLDOWN), query(1, Revision.of(41)), 0, checks))
                .status());
    }

    @Test
    void providerFailureOrOversizedDataBecomesUnavailable() {
        Checks failing = new Checks();
        failing.failure = new IllegalStateException("provider bug");
        Outcome outcome = pipeline().answer(session(COOLDOWN), query(1, Revision.NONE), 0, failing);
        assertEquals(Answer.of(0, Status.UNAVAILABLE), only(outcome));
        assertEquals(1, outcome.providerFailures());

        Checks huge = new Checks();
        huge.data = new Extracted(Revision.NONE, new byte[ProtocolLimits.MAX_ANSWER_DATA + 1]);
        assertEquals(Answer.of(0, Status.UNAVAILABLE),
                only(pipeline().answer(session(COOLDOWN), query(1, Revision.NONE), 0, huge)));

        Checks empty = new Checks();
        empty.data = null;
        assertEquals(Answer.of(0, Status.UNAVAILABLE),
                only(pipeline().answer(session(COOLDOWN), query(1, Revision.NONE), 0, empty)));
    }

    @Test
    void perPlayerRateLimitAnswersBusyBeforeAnyWorldCheck() {
        ServerSession session = session(COOLDOWN);
        QueryPipeline pipeline = pipeline();
        for (int i = 1; i <= ProtocolLimits.DEFAULT_BURST; i++) {
            assertEquals(ValidationStep.RESPONSE, pipeline.answer(session, query(i, Revision.NONE), 0, new Checks())
                    .step());
        }
        Checks checks = new Checks();
        Outcome outcome = pipeline.answer(session, query(99, Revision.NONE), 0, checks);
        assertEquals(ValidationStep.RATE_LIMIT, outcome.step());
        assertEquals(new Message.Busy(99, 250), outcome.reply());
        assertEquals(List.of(), checks.calls);
    }

    @Test
    void globalRequestBudgetIsSharedByAllPlayers() {
        QueryPipeline pipeline = new QueryPipeline(new RequestBudget(2), new TimeBudget(1_000_000_000L), clock);
        assertEquals(ValidationStep.RESPONSE, pipeline.answer(session(COOLDOWN), query(1, Revision.NONE), 7,
                new Checks()).step());
        assertEquals(ValidationStep.RESPONSE, pipeline.answer(session(COOLDOWN), query(1, Revision.NONE), 7,
                new Checks()).step());
        Outcome third = pipeline.answer(session(COOLDOWN), query(1, Revision.NONE), 7, new Checks());
        assertEquals(new Message.Busy(1, 50), third.reply());
        assertEquals(ValidationStep.RESPONSE, pipeline.answer(session(COOLDOWN), query(1, Revision.NONE), 8,
                new Checks()).step());
    }

    @Test
    void timeBudgetRefusesFurtherQueriesInTheSameTick() {
        QueryPipeline pipeline = QueryPipeline.withDefaults(clock);
        Checks slow = new Checks();
        slow.onExtract = () -> clock.advanceMillis(1); // 1 ms > 0.5 ms budget
        assertEquals(ValidationStep.RESPONSE, pipeline.answer(session(COOLDOWN), query(1, Revision.NONE), 3, slow)
                .step());
        Outcome refused = pipeline.answer(session(COOLDOWN), query(2, Revision.NONE), 3, new Checks());
        assertEquals(new Message.Busy(2, 50), refused.reply());
        assertEquals(ValidationStep.RESPONSE, pipeline.answer(session(COOLDOWN), query(3, Revision.NONE), 4,
                new Checks()).step());
    }
}
