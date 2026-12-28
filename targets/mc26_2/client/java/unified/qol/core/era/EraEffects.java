package unified.qol.core.era;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;

/** Effect icons (version adapter). */
public final class EraEffects {
    private EraEffects() {
    }

    public static void draw(GuiGraphicsExtractor g, Holder<MobEffect> effect, int x, int y, int w, int h) {
        EraGui.sprite(g, Hud.getMobEffectSprite(effect), x, y, w, h);
    }
}
