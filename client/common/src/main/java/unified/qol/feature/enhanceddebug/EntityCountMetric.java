package unified.qol.feature.enhanceddebug;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;
import unified.qol.core.debug.DebugMetric;

/** ED2's first metric (enhanced-debug-v1.md §7): living mobs in the targeted mob's block, by type. */
final class EntityCountMetric implements DebugMetric {
    static final EntityCountMetric INSTANCE = new EntityCountMetric();
    static final String ID = "entity_count";
    static final String NAME = "qol_unified.debug_metric.entity_count";
    static final String TOTAL = "qol_unified.debug_metric.entity_count.total";
    static final String TYPE = "qol_unified.debug_metric.entity_count.type";
    static final String NONE = "qol_unified.debug_metric.entity_count.none";
    static final String LABEL = "qol_unified.debug_metric.entity_count.label";
    static final String LABEL_MIXED = "qol_unified.debug_metric.entity_count.label_mixed";

    private EntityCountMetric() {
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String nameKey() {
        return NAME;
    }

    @Override
    public int defaultRgb() {
        return DebugPalette.ENTITIES;
    }

    @Override
    public String featureId() {
        return EnhancedDebugSettings.ID;
    }

    @Override
    public List<String> lines() {
        EntityCounter.Result result = EntityCounter.current();
        if (result == null) {
            return List.of(I18n.get(NONE));
        }
        var pos = result.pos();
        List<String> lines = new ArrayList<>(1 + result.groups().size());
        lines.add(I18n.get(TOTAL, pos.getX() + " " + pos.getY() + " " + pos.getZ(), result.total()));
        for (var group : result.groups()) {
            lines.add(I18n.get(TYPE, group.name(), group.count()));
        }
        return lines;
    }

    /** The label above the group: "Piglin ×24", or with mixed types "Piglin ×20 (24 in block)". */
    static String label(EntityCounter.Result result) {
        String name = EntityCounter.name(result.targetType());
        return result.mixed() ? I18n.get(LABEL_MIXED, name, result.targetCount(), result.total())
                : I18n.get(LABEL, name, result.targetCount());
    }
}
