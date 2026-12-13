package unified.qol.feature.targetinfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.capability.EntityOwner;
import unified.protocol.message.Answer;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;
import unified.qol.core.companion.CompanionClient;

/**
 * Server-side owners of targeted tamed animals (TI-O1, target-info-v1.md §25), from {@code unified:entity_owner}.
 * {@link TargetResolver} asks only for a tamed animal whose owner it could not name locally (the horse family never
 * syncs one), only while the overlay shows it, only when the session granted the capability. Answers are cached per
 * animal UUID for the session (at most {@link #MAX_ENTRIES}) and revalidated with their revision after
 * {@link #TTL_NANOS} while still targeted; an unchanged owner then costs a NOT_MODIFIED. Client thread only.
 */
final class ServerOwners implements CompanionClient.Listener {
    static final ServerOwners INSTANCE = new ServerOwners();

    static final int MAX_ENTRIES = 256;
    /** An owner rarely changes: revalidate after a minute (TI-D2 §6). */
    static final long TTL_NANOS = 60_000_000_000L;
    /** Wait before asking again after an unavailable answer or a timeout. */
    static final long RETRY_NANOS = 5_000_000_000L;
    private static final long IN_FLIGHT_NANOS = 2_000_000_000L;

    private record Entry(EntityOwner data, Revision revision, long receivedAt) {
    }

    private final Map<UUID, Entry> answers = lru();
    private final Map<UUID, Long> retryAt = lru();
    private final Map<TargetKey, UUID> animals = lru();
    private TargetKey inFlight;
    private long inFlightAt;

    private long generation;
    private long lastSession;
    private int lastNetworkId = -1;
    private UUID lastUuid;
    private long lastResolution = Long.MIN_VALUE;

    private ServerOwners() {
    }

    private static <K, V> Map<K, V> lru() {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    }

    /**
     * The server's answer for this animal, if one is known; may send one query. Empty without a granting session, or
     * before the first answer, or after an unavailable, denied or unsupported one.
     */
    Optional<EntityOwner> lookup(Entity animal, long resolution) {
        Optional<ClientSession> session = CompanionClient.session();
        if (session.isEmpty() || !session.get().supports(EntityOwner.ID)) {
            return Optional.empty();
        }
        TargetKey key = key(session.get().sessionId(), animal, resolution);
        animals.put(key, animal.getUUID());
        CompanionClient.observe(key);
        long now = System.nanoTime();
        Entry entry = answers.get(animal.getUUID());
        if ((entry == null || now - entry.receivedAt() >= TTL_NANOS) && !waiting(key, animal.getUUID(), now)) {
            Revision known = entry == null ? Revision.NONE : entry.revision();
            if (CompanionClient.query(key, EntityOwner.ID, known)) {
                inFlight = key;
                inFlightAt = now;
            }
        }
        // An expired entry is still shown while its revalidation runs: an owner does not change silently.
        return entry == null ? Optional.empty() : Optional.of(entry.data());
    }

    private boolean waiting(TargetKey key, UUID animal, long now) {
        if (key.equals(inFlight) && now - inFlightAt < IN_FLIGHT_NANOS) {
            return true;
        }
        Long retry = retryAt.get(animal);
        return retry != null && now < retry;
    }

    /** A new generation whenever the target changes or was not resolved on the previous resolution. */
    private TargetKey key(long session, Entity animal, long resolution) {
        if (session != lastSession || animal.getId() != lastNetworkId || !animal.getUUID().equals(lastUuid)
                || resolution != lastResolution + 1) {
            generation++;
            lastSession = session;
            lastNetworkId = animal.getId();
            lastUuid = animal.getUUID();
        }
        lastResolution = resolution;
        NamespacedId type = NamespacedId.parse(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).toString());
        return new TargetKey(session, NamespacedId.parse(animal.level().dimension().identifier().toString()),
                new Target.Entity(animal.getId(), animal.getUUID(), type), generation);
    }

    @Override
    public void onAnswer(TargetKey key, RequestTracker.Match.Kind kind, Answer answer) {
        if (key.equals(inFlight)) {
            inFlight = null;
        }
        UUID animal = animals.get(key);
        if (kind != RequestTracker.Match.Kind.CURRENT || animal == null) {
            return; // a late answer for an earlier target or generation is never shown or kept
        }
        long now = System.nanoTime();
        switch (answer.status()) {
            case OK -> {
                try {
                    EntityOwner owner = EntityOwner.decode(answer.data());
                    answers.put(animal, new Entry(owner, answer.revision(), now));
                    retryAt.remove(animal);
                    if (owner.owned() && owner.name() != null) {
                        TargetResolver.OWNER_NAMES.learn(owner.owner(), owner.name());
                    }
                } catch (ProtocolException e) {
                    answers.remove(animal);
                    retryAt.put(animal, now + RETRY_NANOS);
                }
            }
            case NOT_MODIFIED -> {
                Entry entry = answers.get(animal);
                if (entry != null) {
                    answers.put(animal, new Entry(entry.data(), entry.revision(), now));
                }
            }
            case UNAVAILABLE -> {
                answers.remove(animal);
                retryAt.put(animal, now + RETRY_NANOS);
            }
            case DENIED, UNSUPPORTED -> {
                answers.remove(animal);
                retryAt.put(animal, Long.MAX_VALUE); // not again for this animal in this session
            }
        }
    }

    @Override
    public void onNoAnswer(TargetKey key, long retryAfterMillis) {
        if (key.equals(inFlight)) {
            inFlight = null;
        }
        UUID animal = animals.get(key);
        if (animal != null) {
            retryAt.put(animal, System.nanoTime() + retryAfterMillis * 1_000_000L);
        }
    }

    @Override
    public void onSessionEnd() {
        answers.clear();
        retryAt.clear();
        animals.clear();
        inFlight = null;
        lastUuid = null;
        lastNetworkId = -1;
    }

    int cachedEntries() {
        return answers.size();
    }
}
