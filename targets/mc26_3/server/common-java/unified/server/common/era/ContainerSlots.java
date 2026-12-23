package unified.server.common.era;

import net.minecraft.world.item.component.ItemContainerContents;

/** Container item sizes on 26.3 and 26.4 (MV2.3 adapter). */
public final class ContainerSlots {
    private ContainerSlots() {}

    /** How many slots a container item records, empty ones included. */
    public static int count(ItemContainerContents contents) {
        return contents.size();
    }
}
