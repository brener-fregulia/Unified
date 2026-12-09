package unified.settings.registry;

import org.jspecify.annotations.Nullable;
import unified.settings.api.UnifiedSettingsProvider;

/** One installed module: its provider, or why it could not be created. */
public record ModuleEntry(String modId, @Nullable UnifiedSettingsProvider provider, @Nullable Throwable failure) {

    /** Whether the provider was created and answered. */
    public boolean available() {
        return provider != null;
    }
}
