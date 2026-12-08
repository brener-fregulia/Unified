package unified.qol.feature.targetinfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;
import unified.protocol.time.TimedSnapshot;
import unified.qol.core.companion.CompanionClient;

/**
 * Exact trial spawner cooldown from an optional Unified Server companion (target-info-v1.md §22). Asked only while the
 * player looks at a trial spawner whose synced state is "cooldown", at most once per target until the answer ages out
 * ({@link #TTL_NANOS}); never every tick, never without a negotiated session. Answers are cached in memory per target
 * identity (session, dimension, position and block, and a target generation that changes whenever the player looks
 * away or the block state changes), so an answer for one target is never shown for another. Without a companion, or
 * when no valid answer exists, nothing is added and Target Info shows TP2's "Cooling down". Client thread only.
 */
final class ServerCooldowns implements CompanionClient.Listener {
    static final ServerCooldowns INSTANCE = new ServerCooldowns();

    static final int MAX_ENTRIES = 256;
    /** How long an answer is trusted before it is revalidated (with its revision) while still targeted. */
    static final long TTL_NANOS = 10_000_000_000L;
    /** How long an answer keeps being shown while its revalidation is in flight. */
    static final long GRACE_NANOS = 2_000_000_000L;
    /** Wait before asking again after an unavailable answer, a timeout, or an elapsed or inconsistent snapshot. */
    static final long RETRY_NANOS = 5_000_000_000L;
    private static final NamespacedId TRIAL_SPAWNER = NamespacedId.of("minecraft", "trial_spawner");

    private record Entry(TrialSpawnerCooldown data, Revision revision, long receivedAt) {
    }

    private final Map<TargetKey, Entry> answers = lru();
    private final Map<TargetKey, Long> retryAt = lru();
    private TargetKey inFlight;
    private long inFlightAt;

    private long generation;
    private long lastSession;
    private String lastDimension;
    private BlockPos lastPos;
    private BlockState lastState;
    private long lastResolution = Long.MIN_VALUE;

    private ServerCooldowns() {
    }

    private static <V> Map<TargetKey, V> lru() {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<TargetKey, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    }

    /**
     * The cooldown line for a targeted trial spawner in the cooldown state, or {@code null} when no valid server
     * answer exists. May send one query.
     */
    DetailLine line(Level level, BlockPos pos, BlockState state, long resolution) {
        Optional<ClientSession> session = CompanionClient.session();
        if (session.isEmpty() || !session.get().supports(TrialSpawnerCooldown.ID)) {
            return null;
        }
        TargetKey key = key(session.get().sessionId(), level, pos, state, resolution);
        CompanionClient.observe(key);
        long now = System.nanoTime();
        Entry entry = answers.get(key);
        TimedSnapshot.Estimate estimate = entry == null || !entry.data().coolingDown() ? null
                : entry.data().snapshot().estimate(level.getGameTime());

        boolean stale = entry == null || now - entry.receivedAt() >= TTL_NANOS;
        boolean doubtful = estimate != null && (estimate.kind() == TimedSnapshot.Estimate.Kind.ELAPSED
                || estimate.kind() == TimedSnapshot.Estimate.Kind.INCONSISTENT)
                && now - entry.receivedAt() >= RETRY_NANOS;
        if ((stale || doubtful) && !waiting(key, now)) {
            Revision known = entry == null || doubtful ? Revision.NONE : entry.revision();
            if (CompanionClient.query(key, TrialSpawnerCooldown.ID, known)) {
                inFlight = key;
                inFlightAt = now;
            }
        }
        if (estimate == null || now - entry.receivedAt() >= TTL_NANOS + GRACE_NANOS) {
            return null;
        }
        float tickRate = level.tickRateManager().tickrate();
        return switch (estimate.kind()) {
            case COUNTING -> TrialChambers.cooldownRemaining(estimate.remainingTicks(), tickRate);
            case FROZEN -> TrialChambers.cooldownFrozen(estimate.remainingTicks(), tickRate);
            case ELAPSED, INCONSISTENT -> null;
        };
    }

    private boolean waiting(TargetKey key, long now) {
        if (key.equals(inFlight) && now - inFlightAt < 1_000_000_000L * 2) {
            return true;
        }
        Long retry = retryAt.get(key);
        return retry != null && now < retry;
    }

    /**
     * The current target's identity. The generation changes when the session, dimension, position or block state
     * changes, or when the previous target resolution did not ask for this line (the player looked elsewhere, the
     * spawner left the cooldown state or was replaced, or the panel was hidden). A change that none of these reveal,
     * such as a replacement during an open screen, is caught by the revision check within {@link #TTL_NANOS}.
     */
    private TargetKey key(long session, Level level, BlockPos pos, BlockState state, long resolution) {
        String dimension = level.dimension().identifier().toString();
        if (session != lastSession || !dimension.equals(lastDimension) || !pos.equals(lastPos) || state != lastState
                || resolution != lastResolution + 1) {
            generation++;
            lastSession = session;
            lastDimension = dimension;
            lastPos = pos.immutable();
            lastState = state;
        }
        lastResolution = resolution;
        return new TargetKey(session, NamespacedId.parse(dimension),
                new Target.Block(pos.getX(), pos.getY(), pos.getZ(), TRIAL_SPAWNER), generation);
    }

    @Override
    public void onAnswer(TargetKey key, RequestTracker.Match.Kind kind, Answer answer) {
        if (key.equals(inFlight)) {
            inFlight = null;
        }
        if (kind != RequestTracker.Match.Kind.CURRENT) {
            return; // a late answer for an earlier target or generation is never shown or kept
        }
        long now = System.nanoTime();
        switch (answer.status()) {
            case OK -> {
                try {
                    answers.put(key, new Entry(TrialSpawnerCooldown.decode(answer.data()), answer.revision(), now));
                    retryAt.remove(key);
                } catch (ProtocolException e) {
                    answers.remove(key);
                    retryAt.put(key, now + RETRY_NANOS);
                }
            }
            case NOT_MODIFIED -> {
                Entry entry = answers.get(key);
                if (entry != null) {
                    answers.put(key, new Entry(entry.data(), entry.revision(), now));
                }
            }
            case UNAVAILABLE -> {
                answers.remove(key);
                retryAt.put(key, now + RETRY_NANOS);
            }
            case DENIED, UNSUPPORTED -> {
                answers.remove(key);
                retryAt.put(key, Long.MAX_VALUE); // not again for this target in this session
            }
        }
    }

    @Override
    public void onNoAnswer(TargetKey key, long retryAfterMillis) {
        if (key.equals(inFlight)) {
            inFlight = null;
        }
        retryAt.put(key, System.nanoTime() + retryAfterMillis * 1_000_000L);
    }

    @Override
    public void onSessionEnd() {
        answers.clear();
        retryAt.clear();
        inFlight = null;
        lastPos = null;
        lastState = null;
    }

    int cachedEntries() {
        return answers.size();
    }
}
