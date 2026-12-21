package unified.qol.feature.enhanceddebug;

import java.util.List;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import unified.qol.core.debug.DebugMetric;
import unified.qol.core.era.EraClient;

/**
 * Draws one Unified metric inside the vanilla F3 loop (enhanced-debug-v1.md §6.3). Never registered with the game:
 * {@link EnhancedDebugHooks#metricEntry} hands it to the loop for the metric's private identifier only.
 */
final class MetricDebugEntry implements DebugScreenEntry {
    private final Identifier id;
    private final DebugMetric metric;

    MetricDebugEntry(Identifier id, DebugMetric metric) {
        this.id = id;
        this.metric = metric;
    }

    @Override
    public void display(DebugScreenDisplayer displayer, Level level, LevelChunk clientChunk, LevelChunk serverChunk) {
        List<String> lines = metric.lines();
        if (!lines.isEmpty()) {
            EraClient.debugGroup(displayer, id, I18n.get(metric.nameKey()), EnhancedDebugHooks.metricRgb(metric),
                    lines);
        }
    }

    @Override
    public boolean isAllowed(boolean reducedDebugInfo) {
        return !reducedDebugInfo || metric.allowedWithReducedDebugInfo();
    }
}
