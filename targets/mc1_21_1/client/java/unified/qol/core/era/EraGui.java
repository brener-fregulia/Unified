package unified.qol.core.era;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.21.1 GUI drawing: textures are drawn at once with the shader color, and blending is a state of the renderer that a
 * texture's drawing does not set. It is on while a screen or the HUD is drawn, as vanilla leaves it.
 */
public final class EraGui {
    private EraGui() {}

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        blended(() -> g.blitSprite(sprite, x, y, w, h));
    }

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h, float alpha) {
        g.setColor(1, 1, 1, alpha);
        blended(() -> g.blitSprite(sprite, x, y, w, h));
        g.setColor(1, 1, 1, 1);
    }

    public static void sprite(GuiGraphics g, ResourceLocation sprite, int textureWidth, int textureHeight, int u,
            int v, int x, int y, int w, int h) {
        blended(() -> g.blitSprite(sprite, textureWidth, textureHeight, u, v, x, y, w, h));
    }

    public static void blit(GuiGraphics g, ResourceLocation texture, int x, int y, float u, float v, int w, int h,
            int textureWidth, int textureHeight) {
        blended(() -> g.blit(texture, x, y, u, v, w, h, textureWidth, textureHeight));
    }

    /** Later releases draw these with a render type that blends; the state afterwards is vanilla's usual one. */
    private static void blended(Runnable draw) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        draw.run();
    }

    /** A fill on the plain GUI render type. */
    public static void fill(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(RenderType.gui(), x1, y1, x2, y2, color);
    }

    public static void extract(Renderable renderable, GuiGraphics g, int mouseX, int mouseY, float a) {
        renderable.render(g, mouseX, mouseY, a);
    }

    public static void tooltipBackground(GuiGraphics g, int x, int y, int width, int height) {
        TooltipRenderUtil.renderTooltipBackground(g, x, y, width, height, 0);
    }
}
