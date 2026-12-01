package unified.settings.api

import java.util.concurrent.CopyOnWriteArrayList
import org.slf4j.LoggerFactory
import unified.settings.config.WorkspacePreferences

/**
 * The global "Enable experimental features" preference (library 1.3.0, contract 1.2;
 * docs/architecture/unified-settings-integration.md §23). Owned by the library and stored once, in
 * `config/unified_settings/config.json` as `experimental_features_enabled` (default `false`). Modules never store a
 * copy: each one reads [enabled] before starting an experimental feature and registers a [addListener] to start or stop
 * them when the player changes it on Home.
 *
 * It is an eligibility gate, not a bulk switch: it never changes any feature's own ON/OFF choice. A module that does
 * not classify a feature as experimental is not affected by it.
 */
object ExperimentalFeatures {
    private val listeners = CopyOnWriteArrayList<Runnable>()
    private val logger = LoggerFactory.getLogger("unified_settings")

    /** Whether experimental features may run. Loads the preferences file on first use; false when it is unreadable. */
    @JvmStatic
    fun enabled(): Boolean = WorkspacePreferences.shared().experimentalFeaturesEnabled

    /**
     * Stores [value] and then tells every listener, on the calling (client) thread. Nothing changes and no listener
     * runs when the write fails.
     *
     * @throws java.io.IOException when the file cannot be written (including a file from a newer schema)
     */
    @JvmStatic
    @Throws(java.io.IOException::class)
    fun setEnabled(value: Boolean) {
        if (value == enabled()) return
        WorkspacePreferences.shared().setExperimentalFeaturesEnabled(value)
        for (listener in listeners) {
            try {
                listener.run()
            } catch (e: Exception) {
                logger.error("Unified Settings: an experimental-features listener failed", e)
            }
        }
    }

    /** Runs [listener] on the client thread after every change of [enabled]. */
    @JvmStatic
    fun addListener(listener: Runnable) {
        listeners += listener
    }
}
