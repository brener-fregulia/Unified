package unified.serversettings;

import net.minecraft.client.gui.screens.Screen;
import unified.settings.api.ModuleOrder;
import unified.settings.api.SettingsWorkspace;
import unified.settings.api.UnifiedSettingsProvider;

/** The Unified Server module's entry in Unified Settings (SC9.3, administration specification §7.1). */
public final class ServerSettingsProvider implements UnifiedSettingsProvider {
    @Override
    public String getModuleId() {
        return ServerSettingsWorkspace.MODULE_ID;
    }

    @Override
    public String getNameKey() {
        return "unified_client.server.module";
    }

    @Override
    public int getOrder() {
        return ModuleOrder.SERVER;
    }

    /** None: the pages live in the shared workspace. */
    @Override
    public Screen openSettings(Screen parent) {
        return null;
    }

    @Override
    public SettingsWorkspace workspace() {
        return new ServerSettingsWorkspace();
    }
}
