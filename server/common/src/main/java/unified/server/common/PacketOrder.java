package unified.server.common;

import java.util.concurrent.RejectedExecutionException;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.server.common.era.EraPackets;

/**
 * Runs the work of a received frame on the main thread, in its place among Minecraft's own packets (FORGE-003).
 *
 * <p>Minecraft queues its packets in a {@link PacketProcessor} and handles them once per tick or frame. A task given to
 * the main thread's executor instead, as Forge's {@code enqueueWork} and Fabric API's server receivers do, can run before
 * packets that arrived earlier: a Shulker Access request would then be answered for the menu as it was before the click
 * the player made first. The protocol relies on the connection's order, so the channels of those loaders use this.
 * NeoForge's {@code enqueueWork} uses Minecraft's queue itself.
 */
public final class PacketOrder {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_server");
    private static final PacketType<Work> TYPE = new PacketType<>(PacketFlow.SERVERBOUND,
            Identifier.fromNamespaceAndPath("unified", "ordered_work"));

    private PacketOrder() {
    }

    /** From any thread: {@code work} runs after every packet the server has received so far. */
    public static void onServer(MinecraftServer server, PacketListener listener, Runnable work) {
        run(server.packetProcessor(), listener, work);
    }

    /** From any thread: {@code work} runs after every packet {@code packets} has received so far. */
    public static void run(PacketProcessor packets, PacketListener listener, Runnable work) {
        try {
            EraPackets.schedule(packets, listener, new Work(work));
        } catch (RejectedExecutionException stopping) {
            LOGGER.debug("A companion frame arrived while the game was stopping");
        }
    }

    /** Never sent: only a place in the queue. */
    private record Work(Runnable work) implements Packet<PacketListener> {
        @Override
        public PacketType<Work> type() {
            return TYPE;
        }

        @Override
        public void handle(PacketListener listener) {
            try {
                work.run();
            } catch (RuntimeException failure) {
                LOGGER.warn("A companion frame could not be handled", failure); // never a disconnect
            }
        }
    }
}
