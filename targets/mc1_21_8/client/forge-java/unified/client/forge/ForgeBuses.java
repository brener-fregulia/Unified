package unified.client.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketListener;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import unified.server.common.PacketOrder;

/** Before Forge 59 a mod registers on its own buses: asked for only while Forge constructs it. */
final class ForgeBuses {
    private ForgeBuses() {
    }

    private static BusGroup mod() {
        return FMLJavaModLoadingContext.get().getModBusGroup();
    }

    static EventBus<AddGuiOverlayLayersEvent> hud() {
        return AddGuiOverlayLayersEvent.getBus(mod());
    }

    static EventBus<RegisterClientTooltipComponentFactoriesEvent> tooltips() {
        return RegisterClientTooltipComponentFactoriesEvent.getBus(mod());
    }

    static EventBus<RegisterClientReloadListenersEvent> reloads() {
        return RegisterClientReloadListenersEvent.getBus(mod());
    }

    static EventBus<RegisterKeyMappingsEvent> keys() {
        return RegisterKeyMappingsEvent.getBus(mod());
    }

    static MinecraftServer server(TickEvent.ServerTickEvent.Post event) {
        return event.getServer();
    }

    /** On the client's main thread, after every packet it has received so far. */
    static void clientInOrder(PacketListener listener, Runnable work) {
        PacketOrder.run(Minecraft.getInstance(), listener, work);
    }
}
