package unified.client.fabric;

import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import unified.client.ClientBootstrap;
import unified.client.ClientPlatform;
import unified.release.Platform;
import unified.settings.ui.SettingsEntry;

/**
 * Fabric's {@link ClientPlatform}: Fabric Loader's configuration directory and mod list, and the Settings entry points
 * wired to Fabric API events (the former {@code unified_settings} Fabric entry point, unchanged in behavior).
 */
final class FabricClientPlatform implements ClientPlatform {
    private final FabricLoader loader = FabricLoader.getInstance();

    @Override
    public Path configDir() {
        return loader.getConfigDir();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return loader.isModLoaded(modId);
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return loader.isDevelopmentEnvironment();
    }

    @Override
    public Platform releasePlatform() {
        return Platform.FABRIC;
    }

    @Override
    public String clientVersion() {
        return loader.getModContainer(ClientBootstrap.MOD_ID)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    @Override
    public String minecraftVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    @Override
    public void registerSettingsEntry() {
        KeyMapping.Category category = KeyMapping.Category.register(SettingsEntry.categoryId());
        KeyMapping key = KeyMappingHelper.registerKeyMapping(SettingsEntry.createOpenKey(category));
        SettingsEntry.setOpenKey(key);
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> SettingsEntry.onClientTick(minecraft, key));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof OptionsScreen) {
                addOptionsButton(screen, width, height);
            }
            if (screen instanceof TitleScreen) {
                ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) ->
                        SettingsEntry.onTitleScreenKey(Screens.getMinecraft(s), s, key, key.matches(event)));
            }
        });
    }

    /**
     * Adds the single "Unified Settings…" button where it overlaps nothing, at its Tab position; replaces it after a
     * resize (Fabric API fires AFTER_INIT after a resize too; found by key).
     */
    private static void addOptionsButton(Screen screen, int width, int height) {
        List<AbstractWidget> widgets = Screens.getWidgets(screen);
        widgets.removeIf(SettingsEntry::isOptionsButton);
        SettingsEntry.OptionsButton placed = SettingsEntry.optionsButton(screen, width, height, widgets,
                Screens.getFont(screen));
        if (placed != null) {
            widgets.add(placed.index(), placed.button());
        }
    }
}
