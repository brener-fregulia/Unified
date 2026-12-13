package unified.qol.feature.targetinfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.BlockProgress;
import unified.protocol.message.Answer;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;
import unified.protocol.time.TimedSnapshot;
import unified.qol.core.companion.CompanionClient;

/**
 * Block progress from an optional Unified Server companion (TI-B1, target-info-v1.md §26), through
 * {@code unified:block_progress}. Asked only for the targeted eligible block while the overlay shows it, with a granting
 * session, block details and the block-progress setting on; never every frame. Answers are cached per target identity
 * (session, dimension, position, block, and a generation that changes whenever the synced block state changes or the
 * player looks away), revalidated with their revision after a per-kind TTL, and re-asked soon after a countdown
 * elapses (the next item of a cycle). Client thread only.
 */
final class ServerBlockProgress implements CompanionClient.Listener {
    static final ServerBlockProgress INSTANCE = new ServerBlockProgress();

    static final int MAX_ENTRIES = 256;
    /** Countdowns (furnace, brewing): TI-D2 §6. */
    static final long COUNTDOWN_TTL_NANOS = 10_000_000_000L;
    /** Discrete counters: occupants and lectern pages change by player or bee action. */
    static final long COUNTER_TTL_NANOS = 5_000_000_000L;
    /** A comparator's output may change every redstone tick. */
    static final long COMPARATOR_TTL_NANOS = 2_000_000_000L;
    /** Before an answer is first known, what kind the block will be. */
    static final long GRACE_NANOS = 2_000_000_000L;
    static final long RETRY_NANOS = 5_000_000_000L;
    /** After a countdown elapsed: the next item or bottle usually starts at once. */
    static final long ELAPSED_RETRY_NANOS = 1_000_000_000L;
    /**
     * A comparator answered UNAVAILABLE is most likely on a platform that cannot read comparators (Paper, D6), not a
     * transient failure: that one block is not asked again for this long, across looks and generations. Other blocks
     * keep the ordinary 5 s retry. Bounded by {@link #MAX_ENTRIES}; cleared when the session ends.
     */
    static final long COMPARATOR_UNAVAILABLE_NANOS = 60_000_000_000L;
    private static final NamespacedId COMPARATOR = NamespacedId.of("minecraft", "comparator");

    /** A block identity without the generation: what the negative cache remembers. */
    private record Place(long session, NamespacedId dimension, Target target) {
        static Place of(TargetKey key) {
            return new Place(key.sessionId(), key.dimension(), key.target());
        }
    }

    private final Map<Place, Long> unavailableUntil = lru();

    record Reading(BlockProgress data, long gameTime) {
    }

    private record Entry(BlockProgress data, Revision revision, long receivedAt) {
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

    private ServerBlockProgress() {
    }

    private static <K, V> Map<K, V> lru() {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    }

    static long ttl(BlockProgress data) {
        return switch (data) {
            case BlockProgress.Furnace f -> COUNTDOWN_TTL_NANOS;
            case BlockProgress.Brewing b -> COUNTDOWN_TTL_NANOS;
            case BlockProgress.Comparator c -> COMPARATOR_TTL_NANOS;
            case BlockProgress.Hive h -> COUNTER_TTL_NANOS;
            case BlockProgress.Lectern l -> COUNTER_TTL_NANOS;
        };
    }

    /** Whether any countdown of the answer has run out by the client's clock (or the clock looks inconsistent). */
    static boolean elapsed(BlockProgress data, long gameTime) {
        return switch (data) {
            case BlockProgress.Furnace f -> done(f.cook(), gameTime) || done(f.fuel(), gameTime);
            case BlockProgress.Brewing b -> done(b.brew(), gameTime);
            default -> false;
        };
    }

    private static boolean done(TimedSnapshot s, long gameTime) {
        if (s == null) {
            return false;
        }
        TimedSnapshot.Estimate.Kind kind = s.estimate(gameTime).kind();
        return kind == TimedSnapshot.Estimate.Kind.ELAPSED || kind == TimedSnapshot.Estimate.Kind.INCONSISTENT;
    }

    /** The server's reading for the targeted block, or empty; may send one query. */
    Optional<BlockProgress> lookup(Level level, BlockPos pos, BlockState state, long resolution) {
        Optional<ClientSession> session = CompanionClient.session();
        if (session.isEmpty() || !session.get().supports(BlockProgress.ID)) {
            return Optional.empty();
        }
        TargetKey key = key(session.get().sessionId(), level, pos, state, resolution);
        CompanionClient.observe(key);
        long now = System.nanoTime();
        Entry entry = answers.get(key);
        boolean stale = entry == null || now - entry.receivedAt() >= ttl(entry.data());
        boolean doubtful = entry != null && elapsed(entry.data(), level.getGameTime())
                && now - entry.receivedAt() >= ELAPSED_RETRY_NANOS;
        if ((stale || doubtful) && !waiting(key, now)) {
            Revision known = entry == null || doubtful ? Revision.NONE : entry.revision();
            if (CompanionClient.query(key, BlockProgress.ID, known)) {
                inFlight = key;
                inFlightAt = now;
            }
        }
        if (entry == null || now - entry.receivedAt() >= ttl(entry.data()) + GRACE_NANOS) {
            return Optional.empty();
        }
        return Optional.of(entry.data());
    }

    private boolean waiting(TargetKey key, long now) {
        if (key.equals(inFlight) && now - inFlightAt < 2_000_000_000L) {
            return true;
        }
        Long retry = retryAt.get(key);
        if (retry != null && now < retry) {
            return true;
        }
        Long negative = unavailableUntil.get(Place.of(key));
        return negative != null && now < negative;
    }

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
        NamespacedId block = NamespacedId.parse(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        return new TargetKey(session, NamespacedId.parse(dimension),
                new Target.Block(pos.getX(), pos.getY(), pos.getZ(), block), generation);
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
                    answers.put(key, new Entry(BlockProgress.decode(answer.data()), answer.revision(), now));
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
                if (key.target() instanceof Target.Block block && COMPARATOR.equals(block.blockType())) {
                    unavailableUntil.put(Place.of(key), now + COMPARATOR_UNAVAILABLE_NANOS);
                }
            }
            case DENIED, UNSUPPORTED -> {
                answers.remove(key);
                retryAt.put(key, Long.MAX_VALUE);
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
        unavailableUntil.clear();
        inFlight = null;
        lastPos = null;
        lastState = null;
    }

    int cachedEntries() {
        return answers.size();
    }

    /** Development game tests only: blocks currently in the negative cache. */
    public static int negativeEntriesForDevelopment() {
        return INSTANCE.unavailableUntil.size();
    }
}
