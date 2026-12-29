package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.soundcontrol.SoundControlHooks;

/**
 * Sound Control (sound-control-v1.md §5.3), up to 1.21.5: these versions look at the volume before they tell the sound
 * listeners, so a muted sound never reached the recent sounds. The game asks this only for a sound of volume zero, and
 * plays it and tells the listeners when the answer is yes. Observes only: the answer is returned unchanged.
 */
@Mixin(SoundEngine.class)
abstract class SkippedSoundMixin {
    @ModifyExpressionValue(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/sounds/SoundInstance;canStartSilent()Z"))
    private boolean qolUnified$recordSkipped(boolean startsSilent, @Local(argsOnly = true) SoundInstance sound) {
        if (!startsSilent) {
            SoundControlHooks.skipped(sound);
        }
        return startsSilent;
    }
}
