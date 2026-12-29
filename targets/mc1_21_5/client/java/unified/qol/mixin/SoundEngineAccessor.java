package unified.qol.mixin;

import java.util.Map;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Read-only: whether the engine has an audio device; vanilla plays nothing otherwise (sound-control-v1.md §6.5). Up to
 * 1.21.5 also the playing sounds and their gain, for {@code VolumeRefresh}.
 */
@Mixin(SoundEngine.class)
public interface SoundEngineAccessor {
    @Accessor("loaded")
    boolean qolUnified$loaded();

    @Accessor("instanceToChannel")
    Map<SoundInstance, ChannelAccess.ChannelHandle> qolUnified$playing();

    @Invoker("calculateVolume")
    float qolUnified$volume(SoundInstance sound);
}
