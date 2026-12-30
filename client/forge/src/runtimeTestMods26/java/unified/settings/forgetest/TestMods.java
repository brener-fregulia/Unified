package unified.settings.forgetest;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.registries.RegisterEvent;

/** Forge's mod list: static methods since 26.1. */
public final class TestMods {
    private TestMods() {
    }

    static Optional<? extends ModContainer> mod(String id) {
        return ModList.getModContainerById(id);
    }

    public static boolean isLoaded(String id) {
        return ModList.isLoaded(id);
    }

    static List<IModInfo> all() {
        return ModList.getMods();
    }

    public static EventBus<RegisterKeyMappingsEvent> keys() {
        return RegisterKeyMappingsEvent.BUS;
    }

    public static EventBus<RegisterEvent> registries() {
        // Asked while the game-test mod is constructed. Its container: since Forge 67 no context answers without one.
        return RegisterEvent.getBus(mod("unified_forge_gametest").orElseThrow().getModBusGroup());
    }

    public static EventBus<BuildCreativeModeTabContentsEvent> creativeTabs() {
        return BuildCreativeModeTabContentsEvent.BUS;
    }

    /** The key press as Forge tells its listeners of it after the screen. */
    static void pressed(Screen screen, KeyEvent key) {
        ScreenEvent.KeyPressed.Post.BUS.post(new ScreenEvent.KeyPressed.Post(screen, key));
    }
}
