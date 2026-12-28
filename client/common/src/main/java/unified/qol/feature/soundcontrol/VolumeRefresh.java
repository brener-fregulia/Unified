package unified.qol.feature.soundcontrol;

import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;

/** Asks vanilla to recompute the gain of every playing sound (version adapter: 1.21.8 also wants the volume). */
final class VolumeRefresh {
    private VolumeRefresh() {
    }

    static void all(SoundManager sounds) {
        sounds.refreshCategoryVolume(SoundSource.MASTER);
    }
}
