package unified.mlspike.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.mlspike.client.SpikeClient;

/**
 * Shared, harmless Mixin: observes every screen initialization (Screen#init(int, int)). Needed because NeoForge
 * can show its "mods loaded with warnings" screen before the title screen, so the smoke test cannot depend on
 * reaching the title screen.
 */
@Mixin(Screen.class)
abstract class ScreenInitMixin {
    @Inject(method = "init(II)V", at = @At("HEAD"))
    private void unified_mlspike$onInit(int width, int height, CallbackInfo ci) {
        SpikeClient.onScreen((Screen) (Object) this);
    }
}
