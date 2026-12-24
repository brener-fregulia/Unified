package unified.serversettings;

import unified.client.ClientComponent;
import unified.client.ClientPlatform;
import unified.settings.api.UnifiedSettingsProvider;

/**
 * The Unified Server Settings module as a Unified Client component (SC9.3), registered after QoL and Optimizations.
 * Starting it does nothing: the companion link belongs to QoL's companion client, and the module touches it only when
 * the player opens its pages (no startup cost, no traffic until then).
 */
public final class UnifiedServerSettingsComponent implements ClientComponent {
    @Override
    public String id() {
        return ServerSettingsWorkspace.MODULE_ID;
    }

    @Override
    public void start(ClientPlatform platform) {
    }

    @Override
    public UnifiedSettingsProvider createSettingsProvider() {
        return new ServerSettingsProvider();
    }
}
