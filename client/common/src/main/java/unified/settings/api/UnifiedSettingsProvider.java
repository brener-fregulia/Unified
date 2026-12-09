package unified.settings.api;

import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * What one Unified Client component (QoL, Optimizations) contributes to the Settings system
 * (docs/architecture/unified-settings-integration.md §6, §19). The client bootstrap registers each component's provider
 * explicitly (R1); there is no loader discovery and no separately versioned contract any more. Members with defaults
 * keep their defaults, so a component implements only what it uses.
 */
public interface UnifiedSettingsProvider {
    /** The component id, e.g. {@code qol_unified} (the former mod id, still stored by Settings as {@code last_module}). */
    String getModuleId();

    /** Translation key of the module's display name, owned by the module, e.g. "Unified: QoL". */
    String getNameKey();

    /** Position among modules; see {@link ModuleOrder}. Lower comes first. */
    int getOrder();

    /** Top-level navigation the module offers, for the shared screen. Empty when it has nothing to configure. */
    default List<SettingsCategory> categories() {
        return List.of();
    }

    /**
     * The module's own settings screen, opened over {@code parent}; null when it has nothing to configure yet. Since
     * 1.1 the shared workspace uses {@link #workspace()} instead; this stays for 1.0 providers and is no longer called
     * for a module that offers a workspace.
     */
    @Nullable Screen openSettings(@Nullable Screen parent);

    /**
     * Since 1.1: the module's part of a new shared workspace session, or null when it has no configurable features
     * (it is then listed with "no configurable features yet"). Called once per opened workspace screen.
     */
    default @Nullable SettingsWorkspace workspace() {
        return null;
    }

    /** Optional abilities for later contract versions, e.g. {@link Capabilities#SEARCH}. Unknown names are ignored. */
    default Set<String> capabilities() {
        return Set.of();
    }
}
