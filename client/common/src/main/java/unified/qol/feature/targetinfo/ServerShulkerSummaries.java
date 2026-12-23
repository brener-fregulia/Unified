package unified.qol.feature.targetinfo;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.message.Answer;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;
import unified.qol.core.companion.CompanionClient;

/**
 * Authoritative placed Shulker Box summaries (SC8, target-info-v1.md §23) from the integrated server's host or a
 * server companion. Asked only while the player looks at a Shulker Box and the session granted
 * {@code unified:shulker_summary}; revalidated with the cached revision every {@link #TTL_NANOS} while targeted, so an
 * unchanged box costs a NOT_MODIFIED and a changed one is sent in full at once. Answers are cached per target identity
 * (session, dimension, position, block and generation, as {@link ServerCooldowns}).
 *
 * <p>Precedence over the last-seen snapshot ({@link ShulkerSnapshots}): an authoritative summary always wins; a
 * {@code DENIED} answer hides the snapshot too, for that position and block until the session ends, so a cache never
 * shows what the server withheld. Client thread only.
 */
final class ServerShulkerSummaries implements CompanionClient.Listener {
    static final ServerShulkerSummaries INSTANCE = new ServerShulkerSummaries();

    static final int MAX_ENTRIES = 256;
    /** How long a summary is trusted before it is revalidated (with its revision) while still targeted. */
    static final long TTL_NANOS = 1_000_000_000L;
    /** How long a summary keeps being shown while its revalidation is in flight. */
    static final long GRACE_NANOS = 2_000_000_000L;
    /** Wait before asking again after an unavailable answer or a timeout. */
    static final long RETRY_NANOS = 5_000_000_000L;

    /** What Target Info may show for a targeted box. */
    enum Kind {
        /** No session, no grant, or no answer yet: the last-seen snapshot may be shown. */
        NONE,
        /** The server's current summary. */
        AUTHORITATIVE,
        /** The server withheld the contents: show nothing about them, not even the snapshot. */
        DENIED
    }

    record Lookup(Kind kind, ShulkerBoxSummary summary) {
        static final Lookup NONE = new Lookup(Kind.NONE, null);
        static final Lookup DENIED = new Lookup(Kind.DENIED, null);
    }

    private record Entry(ShulkerBoxSummary data, Revision revision, long receivedAt) {
    }

    /** A denial's scope: the session, the dimension, the position and the block (its colour included). */
    private record Place(long session, String dimension, BlockPos pos, BlockState state) {
    }

    private final Map<TargetKey, Entry> answers = lru();
    private final Map<TargetKey, Long> retryAt = lru();
    private final Map<TargetKey, Place> places = lru();
    private final Set<Place> denied = new HashSet<>();
    private TargetKey inFlight;
    private long inFlightAt;

    private long generation;
    private long lastSession;
    private String lastDimension;
    private BlockPos lastPos;
    private BlockState lastState;
    private long lastResolution = Long.MIN_VALUE;

    private ServerShulkerSummaries() {
    }

    private static <V> Map<TargetKey, V> lru() {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<TargetKey, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    }

    /** What may be shown for the targeted box; may send one query. */
    Lookup lookup(Level level, BlockPos pos, BlockState state, long resolution) {
        Optional<ClientSession> session = CompanionClient.session();
        if (session.isEmpty() || !session.get().supports(ShulkerBoxSummary.ID)) {
            return Lookup.NONE;
        }
        long id = session.get().sessionId();
        Place place = new Place(id, level.dimension().identifier().toString(), pos.immutable(), state);
        if (denied.contains(place)) {
            return Lookup.DENIED;
        }
        TargetKey key = key(id, level, pos, state, resolution);
        places.put(key, place);
        CompanionClient.observe(key);
        long now = System.nanoTime();
        Entry entry = answers.get(key);
        if ((entry == null || now - entry.receivedAt() >= TTL_NANOS) && !waiting(key, now)) {
            // First query without a revision; later ones send the cached one (NOT_MODIFIED when unchanged).
            Revision known = entry == null ? Revision.NONE : entry.revision();
            if (CompanionClient.query(key, ShulkerBoxSummary.ID, known)) {
                inFlight = key;
                inFlightAt = now;
            }
        }
        if (entry == null || now - entry.receivedAt() >= TTL_NANOS + GRACE_NANOS) {
            return Lookup.NONE;
        }
        return new Lookup(Kind.AUTHORITATIVE, entry.data());
    }

    private boolean waiting(TargetKey key, long now) {
        if (key.equals(inFlight) && now - inFlightAt < 1_000_000_000L * 2) {
            return true;
        }
        Long retry = retryAt.get(key);
        return retry != null && now < retry;
    }

    /** As {@link ServerCooldowns}: a new generation whenever the target changes or was not resolved last time. */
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
                    answers.put(key, new Entry(ShulkerBoxSummary.decode(answer.data()), answer.revision(), now));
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
            case DENIED -> {
                answers.remove(key);
                retryAt.put(key, Long.MAX_VALUE);
                Place place = places.get(key);
                if (place != null) {
                    denied.add(place);
                }
            }
            case UNSUPPORTED -> {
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
        places.clear();
        denied.clear();
        inFlight = null;
        lastPos = null;
        lastState = null;
    }

    int cachedEntries() {
        return answers.size();
    }
}
