package unified.optimizations.core;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The runtime state of the optimizations: whether each is enabled (the player's choice, or its default) and active
 * (enabled and not displaced by a conflicting mod). Reads are lock-free, so Mixins on any thread (e.g. the server
 * pinger threads) can check a feature cheaply. Changes apply live: a feature checks {@link #isActive} each time it
 * acts.
 *
 * <p>{@link #start} runs once on the render thread (client initialization); {@link #setEnabled} runs on the render
 * thread (the settings panel). The maps are the only state read from other threads.
 */
public final class Optimizations {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_optimizations");
    private static final Map<String, Boolean> ENABLED = new ConcurrentHashMap<>();
    private static final Map<String, List<String>> CONFLICTS = new ConcurrentHashMap<>();
    private static OptimizationsConfig config; // null until start

    private Optimizations() {
    }

    /** Loads the configuration and detects conflicting mods; called once from the client component. */
    public static OptimizationsConfig start(Path configFile, Predicate<String> isModLoaded) {
        OptimizationsConfig loaded = new OptimizationsConfig(configFile);
        OptimizationsConfig.LoadStatus status = loaded.load();
        if (status == OptimizationsConfig.LoadStatus.INVALID || status == OptimizationsConfig.LoadStatus.NEWER) {
            LOGGER.warn("Configuration {}: {}; using defaults", configFile, status);
        }
        config = loaded;
        for (OptimizationFeature feature : OptimizationFeatures.ALL) {
            List<String> found = feature.conflicts().stream().filter(isModLoaded).toList();
            CONFLICTS.put(feature.id(), found);
            if (!found.isEmpty()) {
                LOGGER.warn("[{}] inactive: {} installed", feature.id(), String.join(", ", found));
            }
            Boolean choice = loaded.choice(feature.id());
            ENABLED.put(feature.id(), choice != null ? choice : feature.defaultEnabled());
        }
        return loaded;
    }

    public static boolean isEnabled(String featureId) {
        Boolean on = ENABLED.get(featureId);
        return on != null && on;
    }

    /** Enabled and not displaced by a conflicting mod. */
    public static boolean isActive(String featureId) {
        if (!isEnabled(featureId)) {
            return false;
        }
        List<String> found = CONFLICTS.get(featureId);
        return found == null || found.isEmpty();
    }

    /** How many features are active now. */
    public static int activeCount() {
        int count = 0;
        for (OptimizationFeature feature : OptimizationFeatures.ALL) {
            if (isActive(feature.id())) {
                count++;
            }
        }
        return count;
    }

    /** The installed mods that displace {@code featureId}; empty when none. */
    public static List<String> conflictsOf(String featureId) {
        List<String> found = CONFLICTS.get(featureId);
        return found != null ? found : List.of();
    }

    /**
     * Saves the player's choice, then applies it. If the save fails nothing changes, and the error is returned for
     * the settings panel to show.
     *
     * @return null when saved and applied, else the error
     */
    public static IOException setEnabled(String featureId, boolean on) {
        OptimizationsConfig current = config;
        if (current == null) {
            return new IOException("not started");
        }
        try {
            current.save(featureId, on);
            ENABLED.put(featureId, on);
            LOGGER.info("[{}] {}", featureId, on ? "enabled" : "disabled");
            return null;
        } catch (IOException e) {
            LOGGER.error("[{}] could not save the configuration", featureId, e);
            return e;
        } catch (RuntimeException e) {
            LOGGER.error("[{}] could not save the configuration", featureId, e);
            return new IOException(e);
        }
    }

    /** For unit tests: no conflicting mod installed. */
    public static OptimizationsConfig startForTest(Path configFile) {
        return startForTest(configFile, Set.of());
    }

    /** For unit tests. */
    public static OptimizationsConfig startForTest(Path configFile, Set<String> installed) {
        return start(configFile, installed::contains);
    }
}
