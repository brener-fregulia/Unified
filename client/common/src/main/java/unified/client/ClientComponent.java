package unified.client;

import org.jspecify.annotations.Nullable;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.transfer.ConfigPart;

/**
 * One part of Unified Client (QoL, Optimizations) as the bootstrap sees it: an id, a start step and its Settings
 * provider. Components are listed explicitly by the loader adapter; there is no discovery.
 */
public interface ClientComponent {
    /**
     * The component id. It is the former mod id ({@code qol_unified}, {@code unified_optimizations}) because Settings
     * stores it as {@code last_module} and logs use it; it is never shown to the player.
     */
    String id();

    /** Starts the component on the client thread: loads its configuration and registers its hooks. Called once. */
    void start(ClientPlatform platform);

    /** The component's configuration file, for import and export; null when it has none. */
    default @Nullable ConfigPart configPart() {
        return null;
    }

    /** The component's Settings provider; created when the workspace first opens, not at startup. */
    UnifiedSettingsProvider createSettingsProvider();

    /** Called once when the client stops, in reverse start order. Nothing to do by default. */
    default void stop() {
    }
}
