package unified.client.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.client.neoforge.NeoForgeScreens;

/**
 * A screen that only moves its own widgets when the window changes (Options does) sends no NeoForge event, so widgets
 * added to it would keep their old place.
 */
@Mixin(Screen.class)
abstract class ScreenRepositionMixin {
    @WrapOperation(method = {"init(II)V", "resize(II)V"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;repositionElements()V"))
    private void unifiedClient$repositioned(Screen screen, Operation<Void> original) {
        NeoForgeScreens.reposition(screen, () -> original.call(screen));
    }
}
