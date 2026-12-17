package unified.qol.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Inventory Tabs SA3.2: where the client draws and hit-tests a slot of the open chest screen. While a Shulker Box view
 * is shown, the hidden parent slots move out of every screen so no geometric hit test (vanilla, another mod) can find
 * them under the box's cells, and a double chest's player slots move up with the compact layout. Only the client's
 * own slot objects of that screen; positions are never sent and are restored when the view ends.
 */
@Mixin(Slot.class)
public interface SlotPositionAccessor {
    @Mutable
    @Accessor("x")
    void qolUnified$setX(int x);

    @Mutable
    @Accessor("y")
    void qolUnified$setY(int y);
}
