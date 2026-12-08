package unified.uspike.client.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.uspike.client.UniversalClient;

/** Shared, harmless Mixin (both loaders): observes every Screen#init(int, int). */
@Mixin(Screen.class)
abstract class ScreenInitMixin {
    @Inject(method = "init(II)V", at = @At("HEAD"))
    private void unified_uspike$onInit(int width, int height, CallbackInfo ci) {
        UniversalClient.onScreen((Screen) (Object) this);
    }
}
