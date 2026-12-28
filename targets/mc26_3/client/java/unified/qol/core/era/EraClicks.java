package unified.qol.core.era;

import java.util.Set;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.ContainerInput;

/** What a container click packet says (version adapter). */
public record EraClicks(int container, ContainerInput input, int slot, Set<Integer> changed) {
    public static EraClicks of(ServerboundContainerClickPacket click) {
        return new EraClicks(click.containerId(), click.containerInput(), click.slotNum(), click.changedSlots().keySet());
    }
}
