package unified.mv1probe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Era adapter, modern family (26.x): forUI(Holder) and resolveAndSelectSound, as in Minecraft 26.4. */
final class EraSounds {
    private EraSounds() {
    }

    /** A resolved UI click instance, ready for a volume calculation; never played. */
    static SoundInstance resolvedClick(Minecraft minecraft) {
        SoundInstance click = SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK);
        click.resolveAndSelectSound(minecraft.getSoundManager());
        return click;
    }
}
