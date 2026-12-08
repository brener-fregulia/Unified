package unified.uspike.client.mixin;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.uspike.client.UniversalClient;

/** Shared, harmless Mixin (both loaders): one callback after the vanilla title screen initializes. */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void unified_uspike$onInit(CallbackInfo ci) {
        UniversalClient.onTitleScreen();
    }
}
