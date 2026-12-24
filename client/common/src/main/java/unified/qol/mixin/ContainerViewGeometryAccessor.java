package unified.qol.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Inventory Tabs SA3.2 compact layout (inventory-tabs-v1.md §SA3.2): a Shulker Box view shows 27 cells, so a double
 * chest's screen is drawn and hit-tested at 3 rows. Client presentation only: the menu, its slot ids and the server
 * never change; {@code ContainerViews} restores every value when the view ends or the screen closes.
 */
@Mixin(AbstractContainerScreen.class)
public interface ContainerViewGeometryAccessor {
    @Accessor("imageHeight")
    int qolUnified$viewImageHeight();

    @Mutable
    @Accessor("imageHeight")
    void qolUnified$setViewImageHeight(int height);

    @Accessor("inventoryLabelY")
    int qolUnified$viewInventoryLabelY();

    @Accessor("inventoryLabelY")
    void qolUnified$setViewInventoryLabelY(int y);

    @Accessor("topPos")
    void qolUnified$setViewTop(int top);
}
