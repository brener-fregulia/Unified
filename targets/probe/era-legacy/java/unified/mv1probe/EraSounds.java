package unified.mv1probe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Era adapter, legacy family (1.21.11): forUI(Holder, pitch) and resolve, as in Minecraft 1.21.11. */
final class EraSounds {
    private EraSounds() {
    }

    /** A resolved UI click instance, ready for a volume calculation; never played. */
    static SoundInstance resolvedClick(Minecraft minecraft) {
        SoundInstance click = SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F);
        click.resolve(minecraft.getSoundManager());
        return click;
    }
}
