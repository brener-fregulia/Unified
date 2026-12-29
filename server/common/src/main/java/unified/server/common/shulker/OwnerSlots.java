package unified.server.common.shulker;

import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Tells a player what one slot of their own inventory holds, whatever menu is open. */
final class OwnerSlots {
    private OwnerSlots() {
    }

    static void send(ServerPlayer player, int slot) {
        player.connection.send(new ClientboundSetPlayerInventoryPacket(slot, player.getInventory().getItem(slot).copy()));
    }

    /** After a broadcast that told the owner of a new cursor: vanilla's cursor packet does not count as a menu state. */
    static void cursorChanged(AbstractContainerMenu menu) {
    }
}
