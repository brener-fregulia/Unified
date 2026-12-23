package unified.qol.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Inventory Tabs SA3.3: while a Shulker Box is shown in place of its parent's grid, the screen's title names that box
 * (as vanilla names the box's own screen); the parent's title is put back exactly when the view ends. Presentation
 * only: the menu, its title packet and the server are untouched.
 */
@Mixin(Screen.class)
public interface ScreenTitleAccessor {
    @Mutable
    @Accessor("title")
    void qolUnified$setTitle(Component title);
}
