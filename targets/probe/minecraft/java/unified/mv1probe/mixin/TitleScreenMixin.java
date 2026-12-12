package unified.mv1probe.mixin;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.mv1probe.Probe;

/** Runs the probe on the first title screen (the same hook on every loader). */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
    @Inject(method = "tick()V", at = @At("TAIL"))
    private void unified_mv1probe$tick(CallbackInfo ci) {
        Probe.onTitleScreen();
    }
}
