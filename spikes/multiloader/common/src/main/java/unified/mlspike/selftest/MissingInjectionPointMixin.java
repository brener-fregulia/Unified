package unified.mlspike.selftest;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Self-test only (deliberately broken): the method exists, the invoked call it targets does not. Compiles fine. */
@Mixin(TitleScreen.class)
abstract class MissingInjectionPointMixin {
    @Inject(method = "init()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/TitleScreen;unifiedSpikeMissing()V"))
    private void unified_mlspike$missingInjectionPoint(CallbackInfo ci) {
    }
}
