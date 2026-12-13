package unified.qol.mixin;

import java.util.List;
import net.minecraft.client.gui.ItemSlotMouseAction;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 26.3 container screen access for {@link unified.qol.core.era.SlotLookup} (MV2.2 adapter). No injection. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenEraAccessor {
    @Invoker("getHoveredSlot")
    Slot qolUnified$slotAt(double x, double y);

    @Accessor("itemSlotMouseActions")
    List<ItemSlotMouseAction> qolUnified$itemSlotMouseActions();
}
