package unified.server.common.era;

import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.Packet;

/** Minecraft's packet queue, whose signature differs between releases (26.4). */
public final class EraPackets {
    private EraPackets() {
    }

    public static void schedule(PacketProcessor packets, PacketListener listener, Packet<PacketListener> packet) {
        packets.scheduleIfPossible(handler(listener), packet);
    }

    /**
     * Since 26.4 a queued packet's listener also takes its errors, as every listener of a game connection does. The
     * packets scheduled here handle their own.
     */
    @SuppressWarnings("unchecked")
    private static <T extends PacketListener & PacketProcessor.Handler> T handler(PacketListener listener) {
        return (T) listener;
    }
}
