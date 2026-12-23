package unified.client.neoforge;

import java.nio.file.Path;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import unified.client.ClientBootstrap;
import unified.client.ClientPlatform;
import unified.release.Platform;
import unified.settings.ui.SettingsEntry;

/**
 * NeoForge's {@link ClientPlatform} (interim, R1–R3): the configuration directory and mod list from FML, and the
 * Settings entry points wired to NeoForge events, as the MDA1c adapter did.
 *
 * <p>NeoForge constructs mods on parallel worker threads (MDA1b §20.4): {@link #registerSettingsEntry} only adds
 * listeners. The key mapping is created when NeoForge fires {@link RegisterKeyMappingsEvent}; ticks, screens and keys
 * arrive on the client thread.
 */
final class NeoForgeClientPlatform implements ClientPlatform {
    private static volatile KeyMapping key;
    private final IEventBus modBus;

    NeoForgeClientPlatform(IEventBus modBus) {
        this.modBus = modBus;
    }

    @Override
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return !FMLLoader.getCurrent().isProduction();
    }

    @Override
    public Platform releasePlatform() {
        return Platform.NEOFORGE;
    }

    @Override
    public String clientVersion() {
        return ModList.get().getModContainerById(ClientBootstrap.MOD_ID)
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("unknown");
    }

    @Override
    public String minecraftVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    @Override
    public void registerSettingsEntry() {
        modBus.addListener(NeoForgeClientPlatform::registerKeys);
        NeoForge.EVENT_BUS.addListener(NeoForgeClientPlatform::tick);
        NeoForge.EVENT_BUS.addListener(NeoForgeClientPlatform::screenInit);
        NeoForge.EVENT_BUS.addListener(NeoForgeClientPlatform::keyPressed);
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        KeyMapping.Category category = new KeyMapping.Category(SettingsEntry.categoryId());
        event.registerCategory(category);
        KeyMapping open = SettingsEntry.createOpenKey(category);
        event.register(open);
        key = open;
        SettingsEntry.setOpenKey(open);
    }

    private static void tick(ClientTickEvent.Post event) {
        KeyMapping open = key;
        if (open != null) {
            SettingsEntry.onClientTick(Minecraft.getInstance(), open);
        }
    }

    /** Adds the single Options button, replacing an earlier copy after a resize (found by its translation key). */
    private static void screenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!(screen instanceof OptionsScreen)) {
            return;
        }
        for (GuiEventListener listener : List.copyOf(event.getListenersList())) {
            if (SettingsEntry.isOptionsButton(listener)) {
                event.removeListener(listener);
            }
        }
        List<AbstractWidget> widgets = event.getListenersList().stream()
                .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList();
        // NeoForge's event only appends, so Tab reaches the button last here (the interim adapter, not distributed).
        SettingsEntry.OptionsButton placed = SettingsEntry.optionsButton(screen, screen.width, screen.height, widgets,
                Minecraft.getInstance().font);
        if (placed != null) {
            event.addListener(placed.button());
        }
    }

    /** The title screen also opens the workspace with the key, as on Fabric. */
    private static void keyPressed(ScreenEvent.KeyPressed.Post event) {
        KeyMapping open = key;
        if (open != null && event.getScreen() instanceof TitleScreen) {
            SettingsEntry.onTitleScreenKey(Minecraft.getInstance(), event.getScreen(), open,
                    open.matches(event.getKeyEvent()));
        }
    }
}
