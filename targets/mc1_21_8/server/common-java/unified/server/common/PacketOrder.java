package unified.server.common;

import net.minecraft.network.PacketListener;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.thread.BlockableEventLoop;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs the work of a received frame on the main thread, in its place among Minecraft's own packets (FORGE-003). Before
 * 1.21.9 Minecraft hands its packets to the main thread's executor too, so its order is the connection's order.
 */
public final class PacketOrder {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_server");

    private PacketOrder() {
    }

    /** From any thread: {@code work} runs after every packet the server has received so far. */
    public static void onServer(MinecraftServer server, PacketListener listener, Runnable work) {
        run(server, listener, work);
    }

    /** From any thread: {@code work} runs after every packet {@code game} has received so far. */
    public static void run(BlockableEventLoop<?> game, PacketListener listener, Runnable work) {
        Runnable guarded = () -> {
            try {
                if (listener.isAcceptingMessages()) { // as vanilla asks before it handles one of its own
                    work.run();
                }
            } catch (RuntimeException failure) {
                LOGGER.warn("A companion frame could not be handled", failure); // never a disconnect
            }
        };
        if (game.isSameThread()) {
            guarded.run(); // the loader already gave this frame its place
        } else {
            game.execute(guarded);
        }
    }
}
