package unified.qol.feature.soundcontrol;

import net.minecraft.client.sounds.SoundManager;
import unified.qol.mixin.SoundEngineAccessor;
import unified.qol.mixin.SoundManagerAccessor;

/**
 * Recomputes the gain of every playing sound. Up to 1.21.5 vanilla's own refresh stops a sound whose volume becomes
 * zero, so a muted loop or record would not come back when the player unmutes it (sound-control-v1.md §5.2). This sets
 * the gain and nothing else, as vanilla does from 1.21.6 on. Vanilla's volume sliders are not changed.
 */
final class VolumeRefresh {
    private VolumeRefresh() {
    }

    static void all(SoundManager sounds) {
        var engine = (SoundEngineAccessor) ((SoundManagerAccessor) sounds).qolUnified$soundEngine();
        if (engine.qolUnified$loaded()) {
            engine.qolUnified$playing().forEach((sound, handle) -> {
                float gain = engine.qolUnified$volume(sound);
                handle.execute(channel -> channel.setVolume(gain));
            });
        }
    }
}
