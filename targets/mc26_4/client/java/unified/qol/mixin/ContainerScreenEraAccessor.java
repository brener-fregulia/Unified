package unified.qol.mixin;

import java.util.List;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 26.4 container screen access for {@link unified.qol.core.era.SlotLookup} (MV2.2 adapter). No injection. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenEraAccessor {
    @Accessor("slotGroups")
    List<SlotGroup> qolUnified$groups();

    /** Inventory Tabs SA3.2: rebuilds the slot widgets after a compact layout moved slots. */
    @org.spongepowered.asm.mixin.gen.Invoker("updateSlotWidgets")
    void qolUnified$updateSlotWidgets();
}
