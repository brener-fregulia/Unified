package unified.mlspike.mixin;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.mlspike.client.SpikeClient;

/** Shared, harmless Mixin: one callback after the vanilla title screen initializes. No state is changed. */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void unified_mlspike$onInit(CallbackInfo ci) {
        SpikeClient.onTitleScreen();
    }
}
