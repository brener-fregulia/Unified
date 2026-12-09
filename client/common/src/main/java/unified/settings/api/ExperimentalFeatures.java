package unified.settings.api;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.settings.config.WorkspacePreferences;

/**
 * The global "Enable experimental features" preference (library 1.3.0, contract 1.2;
 * docs/architecture/unified-settings-integration.md §23). Owned by the library and stored once, in
 * {@code config/unified_settings/config.json} as {@code experimental_features_enabled} (default {@code false}). Modules
 * never store a copy: each one reads {@link #enabled()} before starting an experimental feature and registers a
 * {@linkplain #addListener listener} to start or stop them when the player changes it on Home.
 *
 * <p>It is an eligibility gate, not a bulk switch: it never changes any feature's own ON/OFF choice. A module that does
 * not classify a feature as experimental is not affected by it.
 */
public final class ExperimentalFeatures {
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings");

    private ExperimentalFeatures() {
    }

    /** Whether experimental features may run. Loads the preferences file on first use; false when it is unreadable. */
    public static boolean enabled() {
        return WorkspacePreferences.shared().isExperimentalFeaturesEnabled();
    }

    /**
     * Stores {@code value} and then tells every listener, on the calling (client) thread. Nothing changes and no
     * listener runs when the write fails.
     *
     * @throws IOException when the file cannot be written (including a file from a newer schema)
     */
    public static void setEnabled(boolean value) throws IOException {
        if (value == enabled()) {
            return;
        }
        WorkspacePreferences.shared().setExperimentalFeaturesEnabled(value);
        for (Runnable listener : LISTENERS) {
            try {
                listener.run();
            } catch (Exception e) {
                LOGGER.error("Unified Settings: an experimental-features listener failed", e);
            }
        }
    }

    /** Runs {@code listener} on the client thread after every change of {@link #enabled()}. */
    public static void addListener(Runnable listener) {
        LISTENERS.add(Objects.requireNonNull(listener, "listener"));
    }
}
