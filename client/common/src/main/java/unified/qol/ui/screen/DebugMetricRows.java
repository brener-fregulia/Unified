package unified.qol.ui.screen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import unified.client.era.ClientEra;
import unified.qol.core.color.ColorPickerScreen;
import unified.qol.core.color.ColorSwatch;
import unified.qol.core.debug.DebugMetric;
import unified.qol.core.debug.DebugMetrics;
import unified.qol.core.debug.MetricMode;
import unified.qol.ui.SettingsDraft;

/**
 * Rows for Enhanced Debug's settings (enhanced-debug-v1.md §6.4). The Enhanced Statistics panel gets a separate
 * "Unified debug metrics" section with one row per metric, styled like vanilla's F3 + F6 rows: Off, Overlay and
 * Always (exactly one selected), then a color swatch. The values are Enhanced Debug's ({@link DebugMetrics#OWNER}),
 * so turning the Statistics screen replacement off changes nothing here. Enhanced Debug's own panel shows its color
 * overrides with "Restore palette defaults" and points to that section. Edits go through the draft and apply at once.
 */
final class DebugMetricRows {
    static final String SECTION = "qol_unified.debug_metrics.section";
    static final String SECTION_DESCRIPTION = "qol_unified.debug_metrics.section.description";
    static final String NEEDS_ENHANCED_DEBUG = "qol_unified.debug_metrics.needs_enhanced_debug";
    static final String MODE_NARRATION = "qol_unified.debug_metrics.mode.narration";
    static final String COLORS_DETAIL = "qol_unified.feature.enhanced_debug.colors.detail";
    static final String COLORS_DETAIL_SETTINGS = "qol_unified.feature.enhanced_debug.colors.detail.settings";
    static final String ENTRIES = "qol_unified.debug_entries.section";
    static final String ENTRIES_DESCRIPTION = "qol_unified.debug_entries.section.description";
    static final String METRICS_ELSEWHERE = "qol_unified.feature.enhanced_debug.metrics_elsewhere";
    // Vanilla's F3 + F6 texts and colors: selected Always red, Overlay yellow, Off white; the others gray.
    private static final Component ALWAYS = Component.translatable("debug.entry.always");
    private static final Component OVERLAY = Component.translatable("debug.entry.overlay");
    private static final Component OFF = CommonComponents.OPTION_OFF;
    private static final int SELECTED_ALWAYS = -2142128;
    private static final int SELECTED_OVERLAY = -171;
    private static final int SELECTED_OFF = -1;
    private static final int UNSELECTED = -4539718;
    private static final int SWATCH = 16;

    private DebugMetricRows() {
    }

    /** The key of a metric's row in Settings search (on the Enhanced Statistics page); no descriptor setting uses it. */
    static String searchKey(DebugMetric metric) {
        return "debug_metric." + metric.id();
    }

    /** Search entries for the metric rows, appended to the Enhanced Statistics feature's settings. */
    static List<unified.settings.api.WorkspaceSetting> searchSettings() {
        List<String> modes = List.of(OFF.getString(), OVERLAY.getString(), ALWAYS.getString());
        var settings = new ArrayList<unified.settings.api.WorkspaceSetting>();
        for (DebugMetric metric : DebugMetrics.all()) {
            settings.add(new unified.settings.api.WorkspaceSetting(searchKey(metric), metric.nameKey(),
                    I18n.get(metric.nameKey()), modes));
        }
        for (DebugMetrics.EntryColor entry : DebugMetrics.entryColors()) {
            settings.add(new unified.settings.api.WorkspaceSetting(entrySearchKey(entry), entry.nameKey(),
                    I18n.get(entry.nameKey()), List.of()));
        }
        return settings;
    }

    /** Whether the generic row of this setting is replaced by the rows below. */
    static boolean replaces(String featureId, String key) {
        return DebugMetrics.OWNER.equals(featureId)
                && (DebugMetrics.METRICS.equals(key) || DebugMetrics.COLORS.equals(key));
    }

    static List<PanelList.Row> rows(Font font, Screen parent, SettingsDraft draft, String featureId, int width,
            SettingRows.Host host) {
        if (DebugMetrics.PRESENTER.equals(featureId)) {
            return metricSection(font, parent, draft, width, host);
        }
        if (DebugMetrics.OWNER.equals(featureId)) {
            return ownerRows(font, parent, draft, width, host);
        }
        return List.of();
    }

    private static List<PanelList.Row> metricSection(Font font, Screen parent, SettingsDraft draft, int width,
            SettingRows.Host host) {
        List<DebugMetric> metrics = DebugMetrics.all();
        if (metrics.isEmpty() || draft.core().registry().find(DebugMetrics.OWNER).isEmpty()) {
            return List.of();
        }
        var rows = new ArrayList<PanelList.Row>();
        rows.add(PanelList.divider());
        rows.add(PanelList.text(font, Component.translatable(SECTION), PanelList.TEXT, width));
        rows.add(PanelList.text(font, Component.translatable(SECTION_DESCRIPTION), PanelList.MUTED, width));
        boolean ownerOff = !draft.choice(DebugMetrics.OWNER).enabled();
        if (ownerOff) {
            rows.add(PanelList.text(font, Component.translatable(NEEDS_ENHANCED_DEBUG), PanelList.WARNING, width));
        }
        for (DebugMetric metric : metrics) {
            boolean featureOff = metric.featureId() != null
                    && draft.core().registry().find(metric.featureId()).isPresent()
                    && !draft.choice(metric.featureId()).enabled();
            rows.add(metricRow(font, parent, draft, metric, ownerOff || featureOff, width, host));
        }
        entrySection(font, parent, draft, ownerOff, width, host, rows);
        return rows;
    }

    /** Where Minecraft has no F3 + F6 screen: a color swatch for each kind of vanilla F3 line. */
    private static void entrySection(Font font, Screen parent, SettingsDraft draft, boolean dimmed, int width,
            SettingRows.Host host, List<PanelList.Row> rows) {
        var entries = DebugMetrics.entryColors();
        if (entries.isEmpty()) {
            return;
        }
        rows.add(PanelList.divider());
        rows.add(PanelList.text(font, Component.translatable(ENTRIES), PanelList.TEXT, width));
        rows.add(PanelList.text(font, Component.translatable(ENTRIES_DESCRIPTION), PanelList.MUTED, width));
        for (DebugMetrics.EntryColor entry : entries) {
            String key = entry.id();
            Component name = Component.translatable(entry.nameKey());
            var custom = colors(draft).get(key);
            int standard = entry.defaultRgb();
            int rgb = custom != null && custom.get(DebugMetrics.RGB) instanceof Integer value ? value : standard;
            ColorSwatch swatch = new ColorSwatch(0, 0, SWATCH, name, rgb, s -> ClientEra.open(Minecraft.getInstance(),
                    new ColorPickerScreen(parent, name, rgb, standard, new ColorPickerScreen.Listener() {
                        @Override
                        public void apply(int chosen) {
                            writeColor(draft, key, Map.of(DebugMetrics.RGB, chosen), host);
                        }

                        @Override
                        public void reset() {
                            writeColor(draft, key, null, host);
                        }
                    }, null, false)));
            swatch.active = draft.editable();
            rows.add(new PanelList.SettingRow(font, name, null, PanelList.MUTED, List.of(swatch), dimmed,
                    entrySearchKey(entry), width));
        }
    }

    /** The key of an F3 line's color row in Settings search. */
    static String entrySearchKey(DebugMetrics.EntryColor entry) {
        return "debug_entry." + entry.id();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> colors(SettingsDraft draft) {
        return (Map<String, Map<String, Object>>) draft.choice(DebugMetrics.OWNER).settings().get(DebugMetrics.COLORS);
    }

    /** Stores an F3 line's color where F3 + F6 stores it on later versions; null goes back to the palette. */
    private static void writeColor(SettingsDraft draft, String key, Map<String, Object> color, SettingRows.Host host) {
        if (!draft.editable()) {
            return;
        }
        var colors = new LinkedHashMap<>(colors(draft));
        if (color == null) {
            colors.remove(key);
        } else {
            colors.put(key, color);
        }
        draft.setValue(DebugMetrics.OWNER, DebugMetrics.COLORS, Map.copyOf(colors));
        host.changed();
    }

    private static PanelList.Row metricRow(Font font, Screen parent, SettingsDraft draft, DebugMetric metric,
            boolean dimmed, int width, SettingRows.Host host) {
        Component name = Component.translatable(metric.nameKey());
        MetricMode mode = mode(draft, metric);
        int rgb = rgb(draft, metric);
        int buttonWidth = SettingRows.fit(font, List.of(OFF.getString(), OVERLAY.getString(), ALWAYS.getString()),
                44, 60);
        List<AbstractWidget> widgets = new ArrayList<>(4);
        widgets.add(modeButton(draft, metric, name, MetricMode.OFF, OFF, SELECTED_OFF, mode, rgb, buttonWidth, host));
        widgets.add(modeButton(draft, metric, name, MetricMode.OVERLAY, OVERLAY, SELECTED_OVERLAY, mode, rgb,
                buttonWidth, host));
        widgets.add(modeButton(draft, metric, name, MetricMode.ALWAYS, ALWAYS, SELECTED_ALWAYS, mode, rgb,
                buttonWidth, host));
        ColorSwatch swatch = new ColorSwatch(0, 0, SWATCH, name, rgb, s -> ClientEra.open(Minecraft.getInstance(),
                new ColorPickerScreen(parent, name, rgb, metric.defaultRgb(), new ColorPickerScreen.Listener() {
                    @Override
                    public void apply(int chosen) {
                        write(draft, metric, mode(draft, metric), chosen, host);
                    }

                    @Override
                    public void reset() {
                        write(draft, metric, mode(draft, metric), metric.defaultRgb(), host);
                    }
                }, null, false)));
        swatch.active = draft.editable();
        widgets.add(swatch);
        return new PanelList.SettingRow(font, name, null, PanelList.MUTED, widgets, dimmed, searchKey(metric), width);
    }

    private static Button modeButton(SettingsDraft draft, DebugMetric metric, Component name, MetricMode target,
            Component text, int selectedColor, MetricMode current, int rgb, int width, SettingRows.Host host) {
        boolean selected = current == target;
        Button button = Button.builder(text.copy().withColor(selected ? selectedColor : UNSELECTED),
                        b -> write(draft, metric, target, rgb, host))
                .size(width, 20)
                .createNarration(n -> Component.translatable(MODE_NARRATION, name, text,
                        selected ? CommonComponents.OPTION_ON : OFF))
                .build();
        button.active = !selected && draft.editable(); // like vanilla: the selected mode is the inactive button
        return button;
    }

    /** Stores a metric's mode and color; the default combination is stored as no entry. */
    @SuppressWarnings("unchecked")
    private static void write(SettingsDraft draft, DebugMetric metric, MetricMode mode, int rgb,
            SettingRows.Host host) {
        if (!draft.editable()) {
            return;
        }
        var metrics = new LinkedHashMap<>((Map<String, Map<String, Object>>) draft.choice(DebugMetrics.OWNER)
                .settings().get(DebugMetrics.METRICS));
        if (mode == metric.defaultMode() && rgb == metric.defaultRgb()) {
            metrics.remove(metric.id());
        } else {
            metrics.put(metric.id(), Map.of(DebugMetrics.MODE, mode.id(), DebugMetrics.RGB, rgb));
        }
        draft.setValue(DebugMetrics.OWNER, DebugMetrics.METRICS, Map.copyOf(metrics));
        host.changed();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> entry(SettingsDraft draft, DebugMetric metric) {
        return ((Map<String, Map<String, Object>>) draft.choice(DebugMetrics.OWNER).settings()
                .get(DebugMetrics.METRICS)).get(metric.id());
    }

    private static MetricMode mode(SettingsDraft draft, DebugMetric metric) {
        Map<String, Object> entry = entry(draft, metric);
        return entry == null ? metric.defaultMode() : MetricMode.of((String) entry.get(DebugMetrics.MODE));
    }

    private static int rgb(SettingsDraft draft, DebugMetric metric) {
        Map<String, Object> entry = entry(draft, metric);
        return entry != null && entry.get(DebugMetrics.RGB) instanceof Integer value ? value : metric.defaultRgb();
    }

    /** Enhanced Debug's panel: custom colors with "Restore palette defaults", and where its metrics are set. */
    @SuppressWarnings("unchecked")
    private static List<PanelList.Row> ownerRows(Font font, Screen parent, SettingsDraft draft, int width,
            SettingRows.Host host) {
        boolean off = !draft.choice(DebugMetrics.OWNER).enabled();
        int custom = ((Map<String, ?>) draft.choice(DebugMetrics.OWNER).settings().get(DebugMetrics.COLORS)).size();
        Component label = Component.translatable("qol_unified.feature." + DebugMetrics.OWNER + ".setting."
                + DebugMetrics.COLORS);
        Component restoreText = Component.translatable(ColorPickerScreen.RESTORE_ALL);
        Button restore = Button.builder(restoreText, b -> ClientEra.open(Minecraft.getInstance(), new ConfirmScreen(
                        yes -> {
                            if (yes && draft.editable()) {
                                draft.setValue(DebugMetrics.OWNER, DebugMetrics.COLORS, Map.of());
                                host.changed();
                            }
                            ClientEra.open(Minecraft.getInstance(), parent);
                        }, Component.translatable(ColorPickerScreen.RESTORE_ALL_CONFIRM),
                        Component.translatable(ColorPickerScreen.RESTORE_ALL_MESSAGE))))
                .size(SettingRows.fit(font, List.of(I18n.get(ColorPickerScreen.RESTORE_ALL)), 100, Math.min(170,
                        width / 2)), 20)
                .build();
        restore.active = custom > 0 && draft.editable();
        var rows = new ArrayList<PanelList.Row>();
        rows.add(new PanelList.SettingRow(font, label, Component.translatable(
                DebugMetrics.entryColors().isEmpty() ? COLORS_DETAIL : COLORS_DETAIL_SETTINGS, custom),
                PanelList.MUTED, List.of(restore), off, DebugMetrics.COLORS, width));
        rows.add(PanelList.text(font, Component.translatable(METRICS_ELSEWHERE), PanelList.MUTED, width));
        return rows;
    }
}
