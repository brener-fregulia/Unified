package unified.qol.core.era;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.item.ItemStack;
import unified.server.common.shulker.CursorDigest;

/** The client's side of {@link CursorDigest} (1.21.4): hashes under the connection's registries. */
public final class EraDigest {
    private EraDigest() {
    }

    public static int of(ItemStack stack, ClientPacketListener connection) {
        return CursorDigest.of(stack, CursorDigest.with(connection.registryAccess()));
    }
}
