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
import unified.server.common.PacketOrder;

/** Where Forge posts what a client mod registers with, and how its tick event names the server (version adapter). */
final class ForgeBuses {
    private ForgeBuses() {
    }

    static EventBus<AddGuiOverlayLayersEvent> hud() {
        return AddGuiOverlayLayersEvent.BUS;
    }

    static EventBus<RegisterClientTooltipComponentFactoriesEvent> tooltips() {
        return RegisterClientTooltipComponentFactoriesEvent.BUS;
    }

    static EventBus<RegisterClientReloadListenersEvent> reloads() {
        return RegisterClientReloadListenersEvent.BUS;
    }

    static EventBus<RegisterKeyMappingsEvent> keys() {
        return RegisterKeyMappingsEvent.BUS;
    }

    static MinecraftServer server(TickEvent.ServerTickEvent.Post event) {
        return event.server();
    }

    /** On the client's main thread, after every packet it has received so far. */
    static void clientInOrder(PacketListener listener, Runnable work) {
        PacketOrder.run(Minecraft.getInstance().packetProcessor(), listener, work);
    }
}
