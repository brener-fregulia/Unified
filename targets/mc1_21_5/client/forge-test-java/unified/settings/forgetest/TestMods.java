package unified.settings.forgetest;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.registries.RegisterEvent;
import unified.client.era.KeyEvent;

/** Forge's mod list: one instance on 1.21.5. A mod's own events are on its own buses. */
public final class TestMods {
    private TestMods() {
    }

    /** One event of the mod's own bus. */
    public record ModEvents<T extends Event>(IEventBus bus, Class<T> type) {
        public void addListener(Consumer<T> listener) {
            bus.addListener(EventPriority.NORMAL, false, type, listener);
        }
    }

    private static <T extends Event> ModEvents<T> own(Class<T> type) {
        return new ModEvents<>(FMLJavaModLoadingContext.get().getModEventBus(), type);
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

    public static ModEvents<RegisterKeyMappingsEvent> keys() {
        return own(RegisterKeyMappingsEvent.class);
    }

    public static ModEvents<RegisterEvent> registries() {
        return own(RegisterEvent.class);
    }

    public static ModEvents<BuildCreativeModeTabContentsEvent> creativeTabs() {
        return own(BuildCreativeModeTabContentsEvent.class);
    }

    /** The key press as Forge tells its listeners of it after the screen. */
    static void pressed(Screen screen, KeyEvent key) {
        MinecraftForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Post(screen, key.key(), key.scancode(), key.modifiers()));
    }
}
