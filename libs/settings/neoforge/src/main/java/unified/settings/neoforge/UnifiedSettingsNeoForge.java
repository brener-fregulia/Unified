package unified.settings.neoforge;

import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import unified.settings.ui.SettingsEntry;

/**
 * Unified Settings (Library) entry point for NeoForge: the counterpart of Fabric's {@code UnifiedSettingsClient},
 * wiring the shared {@link SettingsEntry} behavior to NeoForge events. Client only ({@code dist = CLIENT}), so a
 * dedicated server never loads it or any client class.
 *
 * <p>NeoForge constructs mods on parallel worker threads (MDA1b §20.4): the constructor only adds listeners. The key
 * mapping is created when NeoForge fires {@link RegisterKeyMappingsEvent}; ticks, screens and keys arrive on the
 * client thread. Providers and preferences are read lazily when first needed, as on Fabric.
 */
@Mod(value = SettingsEntry.MOD_ID, dist = Dist.CLIENT)
public final class UnifiedSettingsNeoForge {
    private static volatile KeyMapping key;

    public UnifiedSettingsNeoForge(IEventBus modBus) {
        modBus.addListener(UnifiedSettingsNeoForge::registerKeys);
        NeoForge.EVENT_BUS.addListener(UnifiedSettingsNeoForge::tick);
        NeoForge.EVENT_BUS.addListener(UnifiedSettingsNeoForge::screenInit);
        NeoForge.EVENT_BUS.addListener(UnifiedSettingsNeoForge::keyPressed);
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
        Button button = SettingsEntry.optionsButton(screen, screen.width, screen.height, widgets,
                Minecraft.getInstance().font);
        if (button != null) {
            event.addListener(button);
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
