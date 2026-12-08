package unified.qol.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Inventory Tabs (inventory-tabs-v1.md §8.1): reads the container's position and drag state; changes nothing. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenTabsAccessor {
    @Accessor("leftPos")
    int qolUnified$tabsLeft();

    @Accessor("topPos")
    int qolUnified$tabsTop();

    @Accessor("imageWidth")
    int qolUnified$tabsImageWidth();

    @Accessor("imageHeight")
    int qolUnified$tabsImageHeight();

    @Accessor("isQuickCrafting")
    boolean qolUnified$tabsQuickCrafting();
}
