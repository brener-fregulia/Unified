package unified.server.common.shulker;

import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Tells a player what one slot of their own inventory holds, whatever menu is open (1.21.1): vanilla's slot packet has a
 * container number for that, and the state id does not count there.
 */
final class OwnerSlots {
    private OwnerSlots() {
    }

    static void send(ServerPlayer player, int slot) {
        player.connection.send(new ClientboundContainerSetSlotPacket(ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0,
                slot, player.getInventory().getItem(slot).copy()));
    }

    /**
     * After a broadcast that told the owner of a new cursor. Vanilla counts its cursor packet as a menu state here, but the
     * client does not take the number over, so its next request would be for an older state and refused as stale. The whole
     * content carries the number, and the client then knows the state it acts on.
     */
    static void cursorChanged(AbstractContainerMenu menu) {
        menu.sendAllDataToRemote();
    }
}
