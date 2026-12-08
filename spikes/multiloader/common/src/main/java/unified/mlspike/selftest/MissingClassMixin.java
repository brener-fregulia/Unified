package unified.mlspike.selftest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Self-test only (deliberately broken): the target class does not exist. Compiles fine. */
@Mixin(targets = "net.minecraft.client.gui.screens.UnifiedSpikeMissingScreen")
abstract class MissingClassMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void unified_mlspike$missingClass(CallbackInfo ci) {
    }
}
