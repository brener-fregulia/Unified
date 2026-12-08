package unified.optimizations;

import net.minecraft.client.gui.screens.Screen;
import unified.settings.api.ModuleOrder;
import unified.settings.api.SettingsWorkspace;
import unified.settings.api.UnifiedSettingsProvider;

/**
 * Unified: Optimizations' entry in Unified Settings: its features in the shared workspace through
 * {@link OptimizationsWorkspace}. It owns its configuration; Settings never reads or writes it.
 */
public final class OptimizationsSettingsProvider implements UnifiedSettingsProvider {
    @Override
    public String getModuleId() {
        return UnifiedOptimizationsClient.MOD_ID;
    }

    @Override
    public String getNameKey() {
        return "modmenu.nameTranslation.unified_optimizations";
    }

    @Override
    public int getOrder() {
        return ModuleOrder.OPTIMIZATIONS;
    }

    /** None: the features live in the shared workspace. */
    @Override
    public Screen openSettings(Screen parent) {
        return null;
    }

    @Override
    public SettingsWorkspace workspace() {
        return new OptimizationsWorkspace();
    }
}
