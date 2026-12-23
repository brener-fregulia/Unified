package unified.qol.feature.targetinfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import unified.protocol.ProtocolException;
import unified.protocol.Revision;
import unified.protocol.capability.EntityTimers;
import unified.protocol.message.Answer;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;
import unified.protocol.time.TimedSnapshot;
import unified.qol.core.companion.CompanionClient;

/**
 * Server-side timers of a targeted mob (TI-E1, target-info-v1.md §27), from {@code unified:entity_timers}. Asked only
 * for an eligible mob while the overlay shows it, with entity details and the timers setting on, through the shared
 * {@link EntityQueries} batch (one QUERY with the owner when both ask). Cached per entity UUID for the session (at most
 * {@link #MAX_ENTRIES}); revalidated with the revision after 10 s while a countdown is present, or 30 s for counters
 * only (TI-D2 §6), and re-asked 1 s after a countdown elapses. Client thread only.
 */
final class ServerTimers implements CompanionClient.Listener {
    static final ServerTimers INSTANCE = new ServerTimers();

    static final int MAX_ENTRIES = 256;
    static final long COUNTDOWN_TTL_NANOS = 10_000_000_000L;
    static final long COUNTER_TTL_NANOS = 30_000_000_000L;
    static final long ELAPSED_RETRY_NANOS = 1_000_000_000L;
    static final long RETRY_NANOS = 5_000_000_000L;
    private static final long IN_FLIGHT_NANOS = 2_000_000_000L;

    private record Entry(EntityTimers data, Revision revision, long receivedAt) {
    }

    private final Map<UUID, Entry> answers = lru();
    private final Map<UUID, Long> retryAt = lru();
    private final Map<TargetKey, UUID> mobs = lru();
    private TargetKey inFlight;
    private long inFlightAt;

    private ServerTimers() {
    }

    private static <K, V> Map<K, V> lru() {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    }

    static long ttl(EntityTimers t) {
        boolean countdown = t.growUp() != null || t.breedCooldown() != null || t.inLove() != null
                || t.conversion() != null || t.lay() != null;
        return countdown ? COUNTDOWN_TTL_NANOS : COUNTER_TTL_NANOS;
    }

    static boolean elapsed(EntityTimers t, long gameTime) {
        for (TimedSnapshot s : new TimedSnapshot[] {t.growUp(), t.breedCooldown(), t.inLove(), t.conversion(), t.lay()}) {
            if (s != null) {
                TimedSnapshot.Estimate.Kind kind = s.estimate(gameTime).kind();
                if (kind == TimedSnapshot.Estimate.Kind.ELAPSED || kind == TimedSnapshot.Estimate.Kind.INCONSISTENT) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The server's timers for this mob, if known; may add an item to the entity's batch. */
    Optional<EntityTimers> lookup(Entity mob, long resolution) {
        Optional<ClientSession> session = CompanionClient.session();
        if (session.isEmpty() || !session.get().supports(EntityTimers.ID)) {
            return Optional.empty();
        }
        TargetKey key = EntityQueries.key(session.get().sessionId(), mob, resolution);
        mobs.put(key, mob.getUUID());
        long now = System.nanoTime();
        Entry entry = answers.get(mob.getUUID());
        boolean stale = entry == null || now - entry.receivedAt() >= ttl(entry.data());
        boolean doubtful = entry != null && elapsed(entry.data(), mob.level().getGameTime())
                && now - entry.receivedAt() >= ELAPSED_RETRY_NANOS;
        if ((stale || doubtful) && !waiting(key, mob.getUUID(), now)) {
            Revision known = entry == null || doubtful ? Revision.NONE : entry.revision();
            EntityQueries.request(key, EntityTimers.ID, known, () -> {
                inFlight = key;
                inFlightAt = now;
            });
        }
        return entry == null ? Optional.empty() : Optional.of(entry.data());
    }

    private boolean waiting(TargetKey key, UUID mob, long now) {
        if (key.equals(inFlight) && now - inFlightAt < IN_FLIGHT_NANOS) {
            return true;
        }
        Long retry = retryAt.get(mob);
        return retry != null && now < retry;
    }

    @Override
    public void onAnswer(TargetKey key, RequestTracker.Match.Kind kind, Answer answer) {
        if (key.equals(inFlight)) {
            inFlight = null;
        }
        UUID mob = mobs.get(key);
        if (kind != RequestTracker.Match.Kind.CURRENT || mob == null) {
            return;
        }
        long now = System.nanoTime();
        switch (answer.status()) {
            case OK -> {
                try {
                    answers.put(mob, new Entry(EntityTimers.decode(answer.data()), answer.revision(), now));
                    retryAt.remove(mob);
                } catch (ProtocolException e) {
                    answers.remove(mob);
                    retryAt.put(mob, now + RETRY_NANOS);
                }
            }
            case NOT_MODIFIED -> {
                Entry entry = answers.get(mob);
                if (entry != null) {
                    answers.put(mob, new Entry(entry.data(), entry.revision(), now));
                }
            }
            case UNAVAILABLE -> {
                answers.remove(mob);
                retryAt.put(mob, now + RETRY_NANOS);
            }
            case DENIED, UNSUPPORTED -> {
                answers.remove(mob);
                retryAt.put(mob, Long.MAX_VALUE);
            }
        }
    }

    @Override
    public void onNoAnswer(TargetKey key, long retryAfterMillis) {
        if (key.equals(inFlight)) {
            inFlight = null;
        }
        UUID mob = mobs.get(key);
        if (mob != null) {
            retryAt.put(mob, System.nanoTime() + retryAfterMillis * 1_000_000L);
        }
    }

    @Override
    public void onSessionEnd() {
        answers.clear();
        retryAt.clear();
        mobs.clear();
        inFlight = null;
        EntityQueries.sessionEnded();
    }
}
