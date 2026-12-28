package unified.qol.feature.enhanceddebug;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugEntryCategory;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import net.minecraft.resources.Identifier;
import unified.client.era.ClientEra;
import unified.qol.core.debug.DebugMetric;
import unified.qol.core.era.EraDebugOptions;
import unified.qol.mixin.DebugOptionsScreenAccessor;

/**
 * Enhanced Debug's use of vanilla's debug entries and its F3 + F6 screen (enhanced-debug-v1.md §4). Minecraft has both
 * since 1.21.9; an older target has its own version of this class, without either.
 */
public final class DebugScreens {
    private static final Map<Identifier, MetricDebugEntry> METRIC_ENTRIES = new HashMap<>(); // render thread only

    private DebugScreens() {
    }

    static void install() {
        // The version Mixins draw the metrics inside vanilla's own loop, and F3 + F6 has a swatch on every row.
    }

    /** Whether an entry gets a color swatch: a text entry (renderer toggles draw no text). */
    public static boolean colorable(DebugScreenEntry entry) {
        return EnhancedDebugHooks.active() && entry != null && entry.category() == DebugEntryCategory.SCREEN_TEXT;
    }

    /** The entry that draws a metric, for a private metric identifier; null for any other identifier. */
    public static DebugScreenEntry metricEntry(Identifier id) {
        DebugMetric metric = EnhancedDebugHooks.metric(id);
        return metric == null ? null : METRIC_ENTRIES.computeIfAbsent(id, i -> new MetricDebugEntry(i, metric));
    }

    /** Remembers the search and scroll position of the F3 + F6 screen; running the result shows them again. */
    static Runnable keepPosition(Screen screen) {
        if (!(screen instanceof DebugOptionsScreen before) || EraDebugOptions.list(before) == null) {
            return () -> { };
        }
        String search = ((DebugOptionsScreenAccessor) before).qolUnified$searchBox().getValue();
        double scroll = EraDebugOptions.list(before).scrollAmount();
        return () -> {
            // Returning re-initializes the screen.
            if (ClientEra.screen(Minecraft.getInstance()) instanceof DebugOptionsScreen options
                    && EraDebugOptions.list(options) != null) {
                EraDebugOptions.search(options, search);
                EraDebugOptions.list(options).setScrollAmount(scroll);
            }
        };
    }
}
