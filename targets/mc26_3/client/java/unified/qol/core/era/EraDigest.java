package unified.qol.core.era;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.item.ItemStack;
import unified.server.common.shulker.CursorDigest;

/** The client's side of {@link CursorDigest} (version adapter): the connection's own component hashes. */
public final class EraDigest {
    private EraDigest() {
    }

    public static int of(ItemStack stack, ClientPacketListener connection) {
        return CursorDigest.of(stack, connection.decoratedHashOpsGenenerator());
    }
}
