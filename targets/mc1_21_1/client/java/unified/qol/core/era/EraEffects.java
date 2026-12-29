package unified.qol.core.era;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;

/** Effect icons (1.21.1: an atlas of their own, drawn at once). */
public final class EraEffects {
    private EraEffects() {
    }

    public static void draw(GuiGraphics g, Holder<MobEffect> effect, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        g.blit(x, y, 0, w, h, Minecraft.getInstance().getMobEffectTextures().get(effect));
    }
}
