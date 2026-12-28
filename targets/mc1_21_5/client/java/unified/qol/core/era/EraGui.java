package unified.qol.core.era;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ARGB;

/** 1.21.5 GUI drawing: render types in the place of pipelines. */
public final class EraGui {
    private EraGui() {}

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        g.blitSprite(RenderType::guiTextured, sprite, x, y, w, h);
    }

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h, float alpha) {
        g.blitSprite(RenderType::guiTextured, sprite, x, y, w, h, ARGB.white(alpha));
    }

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int textureWidth, int textureHeight, int u,
            int v, int x, int y, int w, int h) {
        g.blitSprite(RenderType::guiTextured, sprite, textureWidth, textureHeight, u, v, x, y, w, h);
    }

    public static void blit(GuiGraphics g, ResourceLocation texture, int x, int y, float u, float v, int w, int h,
            int textureWidth, int textureHeight) {
        g.blit(RenderType::guiTextured, texture, x, y, u, v, w, h, textureWidth, textureHeight);
    }

    /** A fill on the plain GUI render type. */
    public static void fill(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(RenderType.gui(), x1, y1, x2, y2, color);
    }

    public static void extract(Renderable renderable, GuiGraphics g, int mouseX, int mouseY, float a) {
        renderable.render(g, mouseX, mouseY, a);
    }

    public static void tooltipBackground(GuiGraphics g, int x, int y, int width, int height) {
        TooltipRenderUtil.renderTooltipBackground(g, x, y, width, height, 0, null);
    }
}
