package unified.client.neoforge;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * What a development test mod adds to a component ({@link unified.client.LoaderHooks#additions}), registered from its
 * constructor: NeoForge has no counterpart of Fabric's named entry points. Empty in a player's game.
 */
public final class DevelopmentAdditions {
    private static final Map<String, List<Object>> ADDED = new ConcurrentHashMap<>();

    private DevelopmentAdditions() {
    }

    public static void add(String name, Object addition) {
        ADDED.computeIfAbsent(name, n -> new CopyOnWriteArrayList<>()).add(addition);
    }

    static <T> List<T> get(String name, Class<T> type) {
        return ADDED.getOrDefault(name, List.of()).stream().map(type::cast).toList();
    }
}
