package unified.qol.mixin;

import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Inventory Tabs SA3.2: the rows vanilla's chest background draws, so a Shulker Box view of a double chest uses the
 * same container texture at 3 rows (resource packs included) instead of covering unused rows. Presentation only.
 */
@Mixin(ContainerScreen.class)
public interface ChestScreenRowsAccessor {
    @Accessor("containerRows")
    int qolUnified$rows();

    @Mutable
    @Accessor("containerRows")
    void qolUnified$setRows(int rows);
}
