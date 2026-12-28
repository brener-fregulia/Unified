package unified.server.common.era;

import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketProcessor;
import net.minecraft.network.protocol.Packet;

/** Minecraft's packet queue, whose signature differs between releases (version adapter). */
public final class EraPackets {
    private EraPackets() {
    }

    public static void schedule(PacketProcessor packets, PacketListener listener, Packet<PacketListener> packet) {
        packets.scheduleIfPossible(listener, packet);
    }
}
