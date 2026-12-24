package unified.qol.feature.targetinfo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.Target;
import unified.protocol.request.TargetKey;
import unified.qol.core.companion.CompanionClient;

/**
 * One target identity and one QUERY frame per targeted entity and resolution (TI-E1): {@link ServerOwners} and
 * {@link ServerTimers} share the key (the request tracker follows one current target) and add their capability items to
 * one batch, which {@link #flush} sends as a single QUERY. Each capability keeps its own cache, revision and TTL; an
 * item is only added when that capability wants to ask. Client thread only.
 */
final class EntityQueries {
    private record Item(NamespacedId capability, Revision known, Runnable onSent) {
    }

    private static long generation;
    private static long lastSession;
    private static int lastNetworkId = -1;
    private static UUID lastUuid;
    private static long lastResolution = Long.MIN_VALUE;
    private static TargetKey current;
    private static final List<Item> batch = new ArrayList<>();

    private EntityQueries() {
    }

    /**
     * The key of this entity for this resolution, the same for every capability asking in it. A new generation when the
     * session or entity changes, or when the previous resolution did not look at it.
     */
    static TargetKey key(long session, Entity entity, long resolution) {
        if (current != null && resolution == lastResolution && session == lastSession
                && entity.getId() == lastNetworkId && entity.getUUID().equals(lastUuid)) {
            return current;
        }
        if (session != lastSession || entity.getId() != lastNetworkId || !entity.getUUID().equals(lastUuid)
                || resolution != lastResolution + 1) {
            generation++;
            lastSession = session;
            lastNetworkId = entity.getId();
            lastUuid = entity.getUUID();
        }
        lastResolution = resolution;
        batch.clear();
        NamespacedId type = NamespacedId.parse(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
        current = new TargetKey(session, NamespacedId.parse(entity.level().dimension().identifier().toString()),
                new Target.Entity(entity.getId(), entity.getUUID(), type), generation);
        CompanionClient.observe(current);
        return current;
    }

    /** Adds one capability item to the current entity's batch; {@code onSent} runs if the frame is sent. */
    static void request(TargetKey key, NamespacedId capability, Revision known, Runnable onSent) {
        if (key.equals(current)) {
            batch.add(new Item(capability, known, onSent));
        }
    }

    /** Sends the batch as one QUERY (nothing when empty). Called once per entity resolution. */
    static void flush() {
        if (batch.isEmpty() || current == null) {
            return;
        }
        List<NamespacedId> ids = batch.stream().map(Item::capability).toList();
        List<Revision> known = batch.stream().map(Item::known).toList();
        if (CompanionClient.query(current, ids, known)) {
            batch.forEach(item -> item.onSent().run());
        }
        batch.clear();
    }

    static void sessionEnded() {
        current = null;
        lastUuid = null;
        lastNetworkId = -1;
        batch.clear();
    }
}
