package unified.protocol.server;

import java.util.ArrayList;
import java.util.List;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.Answer;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.message.Message.Busy;
import unified.protocol.message.Message.Failure;
import unified.protocol.message.Message.Query;
import unified.protocol.message.Message.Result;
import unified.protocol.message.Status;

/**
 * Answers one decoded query in the fixed {@link ValidationStep} order (steps 3–10; steps 1–2 are
 * {@link ServerInbound}). Platform-neutral: the adapter supplies the live-world checks and calls this on the server
 * thread. No state besides the shared budgets; no queue, no scheduler: a query is answered in the call or refused.
 */
public final class QueryPipeline {
    /** Hint sent when the global budgets for this tick are spent: one tick at 20 ticks per second. */
    static final int RETRY_NEXT_TICK_MILLIS = 50;

    /** What happened: the step that ended processing ({@link ValidationStep#RESPONSE} when answered) and the reply. */
    public record Outcome(ValidationStep step, Message reply, int providerFailures) {
    }

    private final RequestBudget requests;
    private final TimeBudget time;
    private final MonotonicClock clock;

    public QueryPipeline(RequestBudget requests, TimeBudget time, MonotonicClock clock) {
        this.requests = requests;
        this.time = time;
        this.clock = clock;
    }

    public static QueryPipeline withDefaults(MonotonicClock clock) {
        return new QueryPipeline(new RequestBudget(ProtocolLimits.DEFAULT_REQUESTS_PER_TICK),
                new TimeBudget(ProtocolLimits.DEFAULT_NANOS_PER_TICK), clock);
    }

    /**
     * @param session the player's session, or {@code null} when none was negotiated (nothing is sent back then)
     * @param tick the adapter's current server tick number, for the per-tick budgets
     */
    public Outcome answer(ServerSession session, Query query, long tick, TargetChecks checks) {
        if (session == null) {
            return new Outcome(ValidationStep.SESSION, null, 0);
        }
        if (session.closed()) {
            return new Outcome(ValidationStep.SESSION, new Failure(query.requestId(), FailureCode.NOT_NEGOTIATED), 0);
        }
        if (!session.bucket().tryAcquire()) {
            int retry = Math.min(session.bucket().millisUntilNext(), ProtocolLimits.MAX_RETRY_AFTER_MILLIS);
            return new Outcome(ValidationStep.RATE_LIMIT, new Busy(query.requestId(), retry), 0);
        }
        if (!time.hasRemaining(tick) || !requests.tryAcquire(tick)) {
            return new Outcome(ValidationStep.RATE_LIMIT, new Busy(query.requestId(), RETRY_NEXT_TICK_MILLIS), 0);
        }
        long started = clock.nanos();
        try {
            return checkAndAnswer(query, session, checks, null);
        } finally {
            time.charge(tick, clock.nanos() - started);
        }
    }

    /**
     * Steps 4–10 for a query that {@link Admission} already admitted (session, rate and budgets checked before
     * decoding). The caller charges the time it measured, decoding and reply included, with
     * {@link Admission#charge}.
     */
    public static Outcome answerAdmitted(ServerSession session, Query query, TargetChecks checks) {
        return answerAdmitted(session, query, checks, null);
    }

    /**
     * As {@link #answerAdmitted(ServerSession, Query, TargetChecks)}, answering {@code UNSUPPORTED} for a negotiated
     * grant the server no longer offers (a provider disabled live, SC9.1, Q-SC18).
     *
     * @param offered the grants the server offers now, or {@code null} for every negotiated grant
     */
    public static Outcome answerAdmitted(ServerSession session, Query query, TargetChecks checks,
            List<Grant> offered) {
        if (session == null) {
            return new Outcome(ValidationStep.SESSION, null, 0);
        }
        if (session.closed()) {
            return new Outcome(ValidationStep.SESSION, new Failure(query.requestId(), FailureCode.NOT_NEGOTIATED), 0);
        }
        return checkAndAnswer(query, session, checks, offered);
    }

    private static Outcome checkAndAnswer(Query query, ServerSession session, TargetChecks checks,
            List<Grant> offered) {
        ValidationStep failed = !checks.inPlayerDimension(query.dimension()) ? ValidationStep.DIMENSION
                : !checks.isLoaded(query.target()) ? ValidationStep.LOADED
                : !checks.withinReach(query.target()) ? ValidationStep.REACH
                : null;
        if (failed != null) {
            return new Outcome(failed, allUnavailable(query, session), 0);
        }
        List<Answer> answers = new ArrayList<>(query.items().size());
        int failures = 0;
        for (CapabilityQuery item : query.items()) {
            Grant grant = session.grant(item.grantIndex());
            if (grant == null || unified.protocol.negotiation.Extensions.isExtension(grant.id())
                    || offered != null && offered.stream().noneMatch(g -> g.id().equals(grant.id()))) {
                answers.add(Answer.of(item.grantIndex(), Status.UNSUPPORTED));
            } else if (grant.kind() != query.target().kind() || !checks.typeMatches(query.target(), grant)) {
                answers.add(Answer.of(item.grantIndex(), Status.UNAVAILABLE));
            } else if (!checks.permitted(grant)) {
                answers.add(Answer.of(item.grantIndex(), Status.DENIED));
            } else {
                Extracted data;
                try {
                    data = checks.extract(query.target(), grant, item);
                } catch (RuntimeException e) {
                    data = null;
                    failures++;
                }
                answers.add(answer(item, data));
            }
        }
        return new Outcome(ValidationStep.RESPONSE, new Result(query.requestId(), answers), failures);
    }

    private static Answer answer(CapabilityQuery item, Extracted data) {
        if (data == null || data.data().length > ProtocolLimits.MAX_ANSWER_DATA) {
            return Answer.of(item.grantIndex(), Status.UNAVAILABLE);
        }
        if (data.revision().matches(item.known())) {
            return Answer.of(item.grantIndex(), Status.NOT_MODIFIED);
        }
        return Answer.ok(item.grantIndex(), data.revision(), data.data());
    }

    private static Result allUnavailable(Query query, ServerSession session) {
        List<Answer> answers = new ArrayList<>(query.items().size());
        for (CapabilityQuery item : query.items()) {
            Grant grant = session.grant(item.grantIndex());
            boolean extension = grant != null && unified.protocol.negotiation.Extensions.isExtension(grant.id());
            answers.add(Answer.of(item.grantIndex(), extension ? Status.UNSUPPORTED : Status.UNAVAILABLE));
        }
        return new Result(query.requestId(), answers);
    }
}
