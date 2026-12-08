package unified.optimizations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import unified.optimizations.core.OptimizationFeature;
import unified.optimizations.core.OptimizationFeatures;
import unified.optimizations.core.Optimizations;
import unified.settings.api.PanelArea;
import unified.settings.api.SettingsWorkspace;
import unified.settings.api.WorkspaceFeature;
import unified.settings.api.WorkspaceHost;
import unified.settings.ui.FeatureSwitch;

/**
 * Unified: Optimizations' part of the shared settings workspace: its implemented features under Network and
 * Performance, each with the shared ON/OFF switch. A change is saved first and applied only once saved (live); a
 * failed save leaves the feature as it was and says so on the footer.
 */
public final class OptimizationsWorkspace implements SettingsWorkspace {
    public static final String ACTIVE = "unified_optimizations.status.active";
    public static final String INACTIVE = "unified_optimizations.status.inactive";
    public static final String CONFLICT = "unified_optimizations.status.conflict";
    public static final String SAVE_FAILED = "unified_optimizations.message.save_failed";
    private static final int WARNING = 0xFFFFC040;
    private static final int ACTIVE_COLOR = 0xFFB8D8B8;
    private static final int MUTED = 0xFFA8A8A8;

    private WorkspaceHost host; // null until attach

    @Override
    public void attach(WorkspaceHost host) {
        this.host = host;
    }

    @Override
    public List<WorkspaceFeature> features() {
        List<OptimizationFeature> sorted = new ArrayList<>(OptimizationFeatures.ALL);
        sorted.sort(Comparator.comparingInt(f -> f.category().ordinal())); // stable: catalog order within a category
        List<WorkspaceFeature> features = new ArrayList<>(sorted.size());
        for (OptimizationFeature f : sorted) {
            features.add(new WorkspaceFeature(f.category().id(), f.category().nameKey(), f.id(), f.nameKey(),
                    I18n.get(f.nameKey()), I18n.get(f.descriptionKey()), List.of()));
        }
        return features;
    }

    @Override
    public void panel(String featureId, PanelArea area) {
        OptimizationFeature feature = OptimizationFeatures.byId(featureId);
        if (feature == null) {
            return;
        }
        Font font = area.getFont();
        List<String> conflicts = Optimizations.conflictsOf(featureId);
        String conflictList = String.join(", ", conflicts);
        FeatureSwitch toggle = new FeatureSwitch(Component.translatable(feature.nameKey()),
                Optimizations.isEnabled(featureId), on -> {
                    changed(feature, featureId, on);
                    return kotlin.Unit.INSTANCE; // FeatureSwitch (Settings, Kotlin until R2.3) takes (Boolean) -> Unit
                });
        toggle.setX(area.getX() + area.getWidth() - FeatureSwitch.WIDTH - 2);
        toggle.setY(area.getY());
        if (!conflicts.isEmpty()) {
            toggle.setTooltip(Tooltip.create(Component.translatable(CONFLICT, conflictList)));
        }
        area.add(toggle);
        int textWidth = area.getWidth() - FeatureSwitch.WIDTH - 12;
        StringWidget name = new StringWidget(area.getX() + 4, area.getY() + 1, textWidth, font.lineHeight,
                Component.translatable(feature.nameKey()).copy().withStyle(ChatFormatting.BOLD), font);
        area.add(name);
        Component status;
        if (!conflicts.isEmpty()) {
            status = Component.translatable(CONFLICT, conflictList).withColor(WARNING);
        } else if (Optimizations.isActive(featureId)) {
            status = Component.translatable(ACTIVE).withColor(ACTIVE_COLOR);
        } else {
            status = Component.translatable(INACTIVE).withColor(MUTED);
        }
        StringWidget statusWidget = new StringWidget(area.getX() + 4, area.getY() + 11, textWidth, font.lineHeight,
                status, font);
        statusWidget.setMaxWidth(textWidth);
        area.add(statusWidget);
        MultiLineTextWidget description = new MultiLineTextWidget(
                Component.translatable(feature.descriptionKey()).withColor(MUTED), font).setMaxWidth(area.getWidth() - 16);
        description.setX(area.getX() + 8);
        description.setY(area.getY() + 32);
        area.add(description);
    }

    /** The switch changed: save, then apply (Optimizations.setEnabled); the footer reports a failed save. */
    private void changed(OptimizationFeature feature, String featureId, boolean on) {
        WorkspaceHost current = host;
        if (current == null) {
            throw new IllegalStateException("panel used before attach");
        }
        if (Optimizations.setEnabled(featureId, on) == null) {
            current.setMessage(Component.empty(), false);
        } else {
            current.setMessage(Component.translatable(SAVE_FAILED, Component.translatable(feature.nameKey())), true);
        }
        current.requestRebuild();
    }
}
