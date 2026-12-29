package unified.server.common.shulker;

import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;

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
}
