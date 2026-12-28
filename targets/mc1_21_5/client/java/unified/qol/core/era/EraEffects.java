package unified.qol.core.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;

/** Effect icons (1.21.5: an atlas of their own). */
public final class EraEffects {
    private EraEffects() {
    }

    public static void draw(GuiGraphics g, Holder<MobEffect> effect, int x, int y, int w, int h) {
        g.blitSprite(RenderType::guiTextured, Minecraft.getInstance().getMobEffectTextures().get(effect), x, y, w, h);
    }
}
