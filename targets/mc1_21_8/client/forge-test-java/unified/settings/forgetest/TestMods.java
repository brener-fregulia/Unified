package unified.settings.forgetest;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.registries.RegisterEvent;
import unified.client.era.KeyEvent;

/** Forge's mod list: one instance on 1.21.8. A mod's own events are on its own buses. */
public final class TestMods {
    private TestMods() {
    }

    static Optional<? extends ModContainer> mod(String id) {
        return ModList.get().getModContainerById(id);
    }

    public static boolean isLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

    static List<IModInfo> all() {
        return ModList.get().getMods();
    }

    public static EventBus<RegisterKeyMappingsEvent> keys() {
        return RegisterKeyMappingsEvent.getBus(FMLJavaModLoadingContext.get().getModBusGroup());
    }

    public static EventBus<RegisterEvent> registries() {
        return RegisterEvent.getBus(FMLJavaModLoadingContext.get().getModBusGroup());
    }

    public static EventBus<BuildCreativeModeTabContentsEvent> creativeTabs() {
        return BuildCreativeModeTabContentsEvent.getBus(FMLJavaModLoadingContext.get().getModBusGroup());
    }

    /** The key press as Forge tells its listeners of it after the screen. */
    static void pressed(Screen screen, KeyEvent key) {
        ScreenEvent.KeyPressed.Post.BUS.post(new ScreenEvent.KeyPressed.Post(screen, key.key(), key.scancode(), key.modifiers()));
    }
}
