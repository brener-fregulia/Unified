package unified.mlspike.selftest;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Self-test only (deliberately broken): TitleScreen has init()V, not init(I)V. Compiles fine. */
@Mixin(TitleScreen.class)
abstract class WrongSignatureMixin {
    @Inject(method = "init(I)V", at = @At("TAIL"))
    private void unified_mlspike$wrongSignature(int value, CallbackInfo ci) {
    }
}
