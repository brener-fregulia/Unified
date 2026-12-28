package unified.qol.feature.enhanceddebug;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.Vec3;
import unified.client.era.ClientEra;
import unified.qol.core.color.Rgb;
import unified.qol.core.debug.DebugMetrics;
import unified.qol.core.era.EraClient;
import unified.qol.core.era.EraProjection;

/**
 * One label above the targeted group (enhanced-debug-v1.md §7.4): the block's top center, above the tallest counted
 * mob, projected to the screen with the game's own projection (the locator bar's), drawn on the HUD. Only for the
 * mob under the crosshair, which the player sees; never for other groups, never through walls.
 */
final class EntityCountLabel {
    private static final int BACKGROUND = 0x90000000;
    /** The label of the last HUD frame, for game tests: text, x, y, width, height; null when none was drawn. */
    private static Object[] last;

    private EntityCountLabel() {
    }

    static Object[] last() {
        return last;
    }

    static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        last = null;
        Minecraft mc = Minecraft.getInstance();
        if (!EnhancedDebugHooks.active() || EraClient.hudHidden(mc) || ClientEra.screen(mc) != null || mc.level == null
                || !EnhancedDebugHooks.metricShows(EntityCountMetric.INSTANCE)) {
            return;
        }
        EntityCounter.Result result = EntityCounter.current();
        if (result == null) {
            return;
        }
        Vec3 anchor = new Vec3(result.pos().getX() + 0.5, result.top() + 0.3, result.pos().getZ() + 0.5);
        Camera camera = EraClient.camera(mc);
        Vec3 offset = anchor.subtract(EraProjection.position(camera));
        var forward = camera.forwardVector();
        if (offset.x * forward.x() + offset.y * forward.y() + offset.z * forward.z() <= 0.05) {
            return; // behind the camera: a projection would mirror it
        }
        Vec3 ndc = EraProjection.toScreen(mc, anchor);
        int screenWidth = g.guiWidth();
        int screenHeight = g.guiHeight();
        String text = EntityCountMetric.label(result);
        Font font = mc.font;
        int width = font.width(text);
        int x = (int) Math.round((ndc.x + 1) / 2 * screenWidth) - width / 2;
        int y = (int) Math.round((1 - ndc.y) / 2 * screenHeight) - font.lineHeight;
        x = Math.max(3, Math.min(screenWidth - width - 3, x));
        y = Math.max(3, Math.min(screenHeight - font.lineHeight - 3, y));
        // Keep clear of other HUD panels (Target Info at the top centre): move below one it would cover (§7.4).
        var box = unified.qol.core.gui.HudOccupancy.below(
                new unified.qol.core.gui.GuiRect(x - 2, y - 2, width + 4, font.lineHeight + 2),
                unified.qol.core.gui.HudOccupancy.others(DebugMetrics.OWNER), 2);
        y = Math.min(screenHeight - font.lineHeight - 3, box.y() + 2);
        g.fill(x - 2, y - 2, x + width + 2, y + font.lineHeight, BACKGROUND);
        int argb = Rgb.argb(EnhancedDebugHooks.metricRgb(EntityCountMetric.INSTANCE));
        g.text(font, text, x, y, argb, true);
        last = new Object[] {text, x, y, width, font.lineHeight, argb};
    }
}
