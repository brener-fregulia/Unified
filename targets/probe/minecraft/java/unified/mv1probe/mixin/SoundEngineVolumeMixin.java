package unified.mv1probe.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.mv1probe.ProbeCore;
import unified.mv1probe.SoundIds;

/**
 * Sound Control's volume hook, reduced to the representative part: the instance's volume times the rule factor
 * (production: SoundEngineVolumeMixin). The target is mapping-sensitive: on Fabric 1.21.11 it reaches the
 * intermediary name only through the remapped reference map.
 */
@Mixin(SoundEngine.class)
abstract class SoundEngineVolumeMixin {
    @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"),
            cancellable = true)
    private void unified_mv1probe$factor(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(cir.getReturnValueF() * ProbeCore.factor(SoundIds.of(sound)));
    }
}
