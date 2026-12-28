package unified.qol.feature.soundcontrol;

import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;

/**
 * Asks vanilla to recompute the gain of every playing sound. In 1.21.8 the master volume only sets the listener's gain,
 * and any other source but music, which also has a toast, recomputes all sounds whatever their own source is.
 */
final class VolumeRefresh {
    private VolumeRefresh() {
    }

    static void all(SoundManager sounds) {
        sounds.updateSourceVolume(SoundSource.BLOCKS,
                Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.BLOCKS));
    }
}
