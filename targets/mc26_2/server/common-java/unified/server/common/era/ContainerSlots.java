package unified.server.common.era;

import net.minecraft.world.item.component.ItemContainerContents;

/** Container item sizes before 26.3 (MV2.3 adapter). */
public final class ContainerSlots {
    private ContainerSlots() {}

    /** How many slots a container item records, empty ones included. */
    public static int count(ItemContainerContents contents) {
        return (int) contents.allItemsCopyStream().count();
    }
}
