package unified.mv1probe;

import net.minecraft.client.resources.sounds.SoundInstance;

/** The sound event id of an instance, as Sound Control keys its rules. */
public final class SoundIds {
    private SoundIds() {
    }

    public static String of(SoundInstance sound) {
        return sound.getIdentifier().toString();
    }
}
