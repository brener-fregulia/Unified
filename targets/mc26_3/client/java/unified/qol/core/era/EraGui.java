package unified.qol.core.era;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** 26.3 GUI drawing (MV2.2 adapter): GUI pipelines are render pipelines; renderables receive mouse and partial tick. */
public final class EraGui {
    private EraGui() {}

    public static void sprite(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
    }

    public static void sprite(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h, float alpha) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h, alpha);
    }

    public static void sprite(GuiGraphicsExtractor g, Identifier sprite, int textureWidth, int textureHeight, int u,
            int v, int x, int y, int w, int h) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, textureWidth, textureHeight, u, v, x, y, w, h);
    }

    public static void blit(GuiGraphicsExtractor g, Identifier texture, int x, int y, float u, float v, int w, int h,
            int textureWidth, int textureHeight) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, textureWidth, textureHeight);
    }

    /** A fill on the plain GUI pipeline. */
    public static void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        g.fill(RenderPipelines.GUI, x1, y1, x2, y2, color);
    }

    public static void extract(Renderable renderable, GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        renderable.extractRenderState(g, mouseX, mouseY, a);
    }

    /** Draws after the whole screen (26.3 passes the mouse and frame time too; 26.4 does not). Shulker Access, SA2. */
    public static void afterScreen(net.minecraft.client.gui.screens.Screen screen,
            java.util.function.BiConsumer<net.minecraft.client.gui.screens.Screen, GuiGraphicsExtractor> draw) {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> draw.accept(s, g));
    }
}
