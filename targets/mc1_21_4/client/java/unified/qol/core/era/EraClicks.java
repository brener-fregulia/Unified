package unified.qol.core.era;

import java.util.Set;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.ClickType;

/** What a container click packet says (1.21.4). */
public record EraClicks(int container, ClickType input, int slot, Set<Integer> changed) {
    public static EraClicks of(ServerboundContainerClickPacket click) {
        return new EraClicks(click.getContainerId(), click.getClickType(), click.getSlotNum(),
                click.getChangedSlots().keySet());
    }
}
