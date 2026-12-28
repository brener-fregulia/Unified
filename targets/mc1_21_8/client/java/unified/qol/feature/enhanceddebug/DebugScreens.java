package unified.qol.feature.enhanceddebug;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import unified.client.LoaderHooks;
import unified.qol.core.debug.DebugMetric;
import unified.qol.core.debug.DebugMetrics;
import unified.qol.core.debug.DebugTint;
import unified.qol.core.era.EraDebugOptions;

/**
 * Enhanced Debug before 1.21.9: vanilla builds the F3 overlay as two lists of text, without entries or an F3 + F6
 * screen. {@code DebugOverlayEraMixin} hands both lists here; their lines get the colors of the entries they show and
 * the visible Unified metrics join the left one. Metrics set to Always are drawn by a HUD element while F3 is closed.
 */
public final class DebugScreens {
    private static final ResourceLocation METRICS =
            ResourceLocation.fromNamespaceAndPath(EnhancedDebugHooks.NAMESPACE, "enhanced_debug_metrics");
    private static final List<ResourceLocation> ENTRIES =
            DebugLines.ENTRIES.stream().map(ResourceLocation::withDefaultNamespace).toList();
    // Vanilla's F3 line height, margin, background and text color.
    private static final int LINE = 9;
    private static final int MARGIN = 2;
    private static final int BACKGROUND = 0x90505050;
    private static final int TEXT = 0xFFE0E0E0;

    private DebugScreens() {
    }

    static void install() {
        LoaderHooks.get().hudAfterBossBars(METRICS, DebugScreens::closed);
        // Unified Settings offers the colors, because there is no F3 + F6 screen to do it.
        DebugMetrics.offerEntryColors(ENTRIES.stream().map(id -> new DebugMetrics.EntryColor(id.toString(),
                "qol_unified.debug_entry." + id.getPath(), DebugPalette.defaultOf(id.toString()))).toList());
    }

    static Runnable keepPosition(Screen screen) {
        return () -> { };
    }

    /** Vanilla's left column with colors and the visible metrics; the same list while the feature is inactive. */
    public static List<String> game(List<String> lines) {
        if (!EnhancedDebugHooks.active()) {
            return lines;
        }
        tag(lines, DebugLines.game(lines));
        List<String> metrics = metricLines(true);
        if (metrics.isEmpty()) {
            return lines;
        }
        var all = new ArrayList<String>(lines.size() + metrics.size() + 1); // vanilla adds its help lines to it
        all.addAll(lines);
        all.add("");
        all.addAll(metrics);
        return all;
    }

    /** Vanilla's right column with colors. */
    public static List<String> system(List<String> lines) {
        if (EnhancedDebugHooks.active()) {
            tag(lines, DebugLines.system(lines));
        }
        return lines;
    }

    private static void tag(List<String> lines, List<String> ids) {
        for (int i = 0; i < lines.size(); i++) {
            if (ids.get(i) != null) {
                DebugTint.tag(lines.get(i), EnhancedDebugHooks.entryArgb(ENTRIES.get(DebugLines.ENTRIES.indexOf(ids.get(i)))));
            }
        }
    }

    /** The lines of the visible metrics, each its own object tagged with its metric's color. */
    private static List<String> metricLines(boolean overlayOpen) {
        var lines = new ArrayList<String>();
        for (ResourceLocation id : EnhancedDebugHooks.visibleMetrics(overlayOpen)) {
            DebugMetric metric = EnhancedDebugHooks.metric(id);
            if (metric != null) {
                for (String line : metric.lines()) {
                    String own = new String(line); // tags go by identity, and a constant may be shared
                    DebugTint.tag(own, EnhancedDebugHooks.entryArgb(id));
                    lines.add(own);
                }
            }
        }
        return lines;
    }

    private static void closed(GuiGraphics graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!EnhancedDebugHooks.active() || mc.options.hideGui || mc.level == null || EraDebugOptions.f3Visible(mc)) {
            return;
        }
        DebugTint.beginFrame();
        int y = MARGIN;
        for (String line : metricLines(false)) {
            graphics.fill(MARGIN - 1, y - 1, MARGIN + mc.font.width(line) + 1, y + LINE - 1, BACKGROUND);
            graphics.drawString(mc.font, line, MARGIN, y, DebugTint.tint(line, TEXT), false);
            y += LINE;
        }
    }
}
