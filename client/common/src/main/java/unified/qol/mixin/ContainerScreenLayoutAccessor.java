package unified.qol.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The modular inventory layout (modular-inventory-gui-v1.md §18): reads the container's origin and width only. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenLayoutAccessor {
    @Accessor("leftPos")
    int qolUnified$layoutLeft();

    @Accessor("topPos")
    int qolUnified$layoutTop();

    @Accessor("imageWidth")
    int qolUnified$layoutImageWidth();
}
