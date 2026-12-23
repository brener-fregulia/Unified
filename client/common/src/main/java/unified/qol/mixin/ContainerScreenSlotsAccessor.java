package unified.qol.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Inventory Mouse Tweaks (mouse-tweaks-v1.md §9): access to vanilla's drag-to-spread state, so a Shift + drag
 * collection can end it without a click. The slot under a point and vanilla's own wheel actions (bundles) differ by
 * Minecraft version: {@link unified.qol.core.era.SlotLookup}. No injection.
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenSlotsAccessor {
    /** Ends vanilla's drag-to-spread after a Shift + drag collection the gesture handled; no click is sent. */
    @Accessor("isQuickCrafting")
    void qolUnified$setQuickCrafting(boolean quickCrafting);

    /** Shulker Access (SA2): a vanilla drag-to-spread is in progress, so no request may start now. */
    @Accessor("isQuickCrafting")
    boolean qolUnified$isQuickCrafting();

    /** Inventory Tabs SA3.1: cancels vanilla's double-click collection while a Shulker Box view hides slots. */
    @Accessor("doubleclick")
    void qolUnified$setDoubleclick(boolean doubleclick);

    @Accessor("quickCraftSlots")
    java.util.Set<Slot> qolUnified$quickCraftSlots();
}
