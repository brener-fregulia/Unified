package unified.qol.feature.soundcontrol;

import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;

/** Asks vanilla to recompute the gain of every playing sound; 1.21.8 also sets the master volume, here to itself. */
final class VolumeRefresh {
    private VolumeRefresh() {
    }

    static void all(SoundManager sounds) {
        sounds.updateSourceVolume(SoundSource.MASTER,
                Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER));
    }
}
