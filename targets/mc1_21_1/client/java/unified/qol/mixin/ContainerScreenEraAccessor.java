package unified.qol.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 1.21.1 container screen access for {@link unified.qol.core.era.SlotLookup}. No injection. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenEraAccessor {
    @Invoker("findSlot")
    Slot qolUnified$slotAt(double x, double y);
}
