package unified.mv1probe.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Measures the hooked volume without playing a sound. */
@Mixin(SoundEngine.class)
public interface SoundEngineInvoker {
    @Invoker("calculateVolume")
    float unified_mv1probe$calculateVolume(SoundInstance sound);
}
