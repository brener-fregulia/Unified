package unified.qol.feature.targetinfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Owner-name resolution from local sources only (target-info-v1.md §19). Sources are tried in order; the first
 * non-blank answer wins. A name observed live (the local player, a loaded player, the player list) while resolving a
 * targeted animal's owner is remembered in a small session memory, so that owner keeps their name after logging off
 * later in the same connection. Only owners resolved this way are remembered; the player list is never copied. The
 * memory is in RAM only, bounded to {@link #CAPACITY} entries (least recently used dropped first) and cleared on
 * every join and disconnect; nothing is written to disk and nothing is looked up over the network.
 *
 * <p>Client thread only. Pure: the Minecraft side supplies the sources.
 */
final class OwnerNames {
    static final int CAPACITY = 256;

    private final Map<UUID, String> session = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, String> eldest) {
            return size() > CAPACITY;
        }
    };

    /** Remembers a name observed live this session (player list, loaded player). Blank names are ignored. */
    void learn(UUID id, String name) {
        if (id != null && name != null && !name.isBlank()) {
            session.put(id, name);
        }
    }

    /** The name remembered this session, or null. */
    String remembered(UUID id) {
        return session.get(id);
    }

    int size() {
        return session.size();
    }

    /** Forgets everything: a new or closed connection, or the feature turned off. */
    void clear() {
        session.clear();
    }

    /**
     * @param live a source that observes the player right now (local player, loaded entity, player list); a hit
     *     is remembered for the session
     * @param stored a read-only source consulted after the session memory (Minecraft's own local name cache); a hit
     *     is not copied into the session memory
     * @return the name, or null when no local source knows it
     */
    String resolve(UUID id, Function<UUID, String> live, Function<UUID, String> stored) {
        String name = live.apply(id);
        if (name != null && !name.isBlank()) {
            learn(id, name);
            return name;
        }
        name = remembered(id);
        if (name != null) {
            return name;
        }
        name = stored.apply(id);
        return name == null || name.isBlank() ? null : name;
    }
}
