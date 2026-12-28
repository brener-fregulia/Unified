package unified.client.forge;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketListener;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import unified.server.common.PacketOrder;

/** Before Forge 59 a mod registers on its own buses: asked for only while Forge constructs it. */
final class ForgeBuses {
    private ForgeBuses() {
    }

    /** One event of the mod's own bus. */
    record ModEvents<T extends Event>(IEventBus bus, Class<T> type) {
        void addListener(Consumer<T> listener) {
            bus.addListener(EventPriority.NORMAL, false, type, listener);
        }
    }

    private static <T extends Event> ModEvents<T> mod(Class<T> type) {
        return new ModEvents<>(FMLJavaModLoadingContext.get().getModEventBus(), type);
    }

    static ModEvents<RegisterClientTooltipComponentFactoriesEvent> tooltips() {
        return mod(RegisterClientTooltipComponentFactoriesEvent.class);
    }

    static ModEvents<RegisterClientReloadListenersEvent> reloads() {
        return mod(RegisterClientReloadListenersEvent.class);
    }

    static ModEvents<RegisterKeyMappingsEvent> keys() {
        return mod(RegisterKeyMappingsEvent.class);
    }

    static MinecraftServer server(TickEvent.ServerTickEvent.Post event) {
        return event.getServer();
    }

    /** On the client's main thread, after every packet it has received so far. */
    static void clientInOrder(PacketListener listener, Runnable work) {
        PacketOrder.run(Minecraft.getInstance(), listener, work);
    }
}
