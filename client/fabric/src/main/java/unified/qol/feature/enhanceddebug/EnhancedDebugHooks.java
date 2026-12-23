package unified.qol.feature.enhanceddebug;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugEntryCategory;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.color.ColorPickerScreen;
import unified.qol.core.color.ColorSwatch;
import unified.qol.core.color.Rgb;
import unified.qol.core.debug.DebugMetric;
import unified.qol.core.debug.DebugMetrics;
import unified.qol.core.debug.MetricMode;
import unified.qol.core.era.EraClient;
import unified.qol.mixin.DebugOptionsScreenAccessor;

/**
 * Enhanced Debug's join points (enhanced-debug-v1.md §4). The version Mixins call these methods; each returns the
 * vanilla value at once while the feature is inactive.
 *
 * <p>Colors (ED1): {@link #entryArgb} gives the color of each entry; the version Mixins tag that entry's lines with
 * it through {@link unified.qol.core.debug.DebugTint}. Lines nobody tagged (other mods' text added outside an entry,
 * the help lines) stay vanilla.
 *
 * <p>Metrics (ED2): a visible Unified metric is appended to the overlay's list of enabled entries under a private
 * identifier that is never registered or saved, and resolved to its {@link MetricDebugEntry}; the vanilla loop then
 * draws it like any entry, once.
 */
public final class EnhancedDebugHooks {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    public static final String NAMESPACE = "qol_unified";
    /** Private identifiers of metrics inside the overlay loop; never registered or written to debug-profile.json. */
    public static final String METRIC_PREFIX = "unified_metric/";
    public static final int SWATCH_SIZE = 12;
    private static final Identifier LABEL_ELEMENT = Identifier.fromNamespaceAndPath(NAMESPACE, "enhanced_debug_label");
    private static final int NONE = 0;

    // Render thread only.
    private static final Map<Identifier, Integer> RESOLVED = new HashMap<>();
    private static final Map<Identifier, MetricDebugEntry> METRIC_ENTRIES = new HashMap<>();
    private static SettingsSnapshot resolvedFor;
    private static Identifier previewId;
    private static int previewRgb;

    private EnhancedDebugHooks() {
    }

    static void install() {
        EraClient.hudAfterBossBar(LABEL_ELEMENT, EntityCountLabel::extract);
        ClientTickEvents.END_CLIENT_TICK.register(EntityCounter::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> EntityCounter.clear());
    }

    static void disabled() {
        previewId = null;
        EntityCounter.clear();
    }

    public static boolean active() {
        return EnhancedDebugFeature.isActive();
    }

    // ---- ED1: colors ----

    /** The ARGB color of an entry's lines this frame, or 0 to leave them vanilla. */
    public static int entryArgb(Identifier id) {
        SettingsSnapshot settings = EnhancedDebugFeature.settings();
        if (settings == null) {
            return NONE;
        }
        if (id.equals(previewId)) {
            return Rgb.argb(previewRgb);
        }
        if (settings != resolvedFor) {
            RESOLVED.clear();
            resolvedFor = settings;
        }
        Integer argb = RESOLVED.get(id);
        if (argb == null) {
            argb = resolve(settings, id);
            RESOLVED.put(id, argb);
        }
        return argb;
    }

    private static int resolve(SettingsSnapshot settings, Identifier id) {
        if (isMetricId(id)) {
            return DebugMetrics.find(id.getPath().substring(METRIC_PREFIX.length()))
                    .map(m -> Rgb.argb(metricRgb(settings, m))).orElse(NONE);
        }
        String key = id.toString();
        OptionalInt custom = customColor(settings, key);
        if (custom.isPresent()) {
            return Rgb.argb(custom.getAsInt());
        }
        OptionalInt palette = DebugPalette.of(key);
        return palette.isPresent() ? Rgb.argb(palette.getAsInt()) : NONE;
    }

    /** The color an entry currently shows, for its swatch: custom, else palette, else vanilla. */
    public static int entryRgb(Identifier id) {
        if (id.equals(previewId)) {
            return previewRgb;
        }
        SettingsSnapshot settings = EnhancedDebugFeature.settings();
        String key = id.toString();
        OptionalInt custom = settings == null ? OptionalInt.empty() : customColor(settings, key);
        return custom.isPresent() ? custom.getAsInt() : DebugPalette.defaultOf(key);
    }

    @SuppressWarnings("unchecked")
    private static OptionalInt customColor(SettingsSnapshot settings, String key) {
        var colors = (Map<String, Map<String, Object>>) settings.get(EnhancedDebugSettings.COLORS);
        var entry = colors.get(key);
        return entry != null && entry.get(EnhancedDebugSettings.RGB) instanceof Integer rgb
                ? OptionalInt.of(rgb) : OptionalInt.empty();
    }

    // ---- ED1: F3 + F6 swatches ----

    /** Whether an entry gets a color swatch: a text entry (renderer toggles draw no text). */
    public static boolean colorable(DebugScreenEntry entry) {
        return active() && entry != null && entry.category() == DebugEntryCategory.SCREEN_TEXT;
    }

    /** The swatch of one F3 + F6 row; pressing it opens the picker over the F3 + F6 screen. */
    public static ColorSwatch swatch(Identifier id, String name) {
        Component subject = Component.literal(name);
        return new ColorSwatch(0, 0, SWATCH_SIZE, subject, entryRgb(id), s -> openPicker(id, subject));
    }

    private static void openPicker(Identifier id, Component subject) {
        Minecraft mc = Minecraft.getInstance();
        Screen parent = ClientEra.screen(mc);
        String search = "";
        double scroll = 0;
        if (parent instanceof DebugOptionsScreen options && options.getOptionList() != null) {
            search = ((DebugOptionsScreenAccessor) options).qolUnified$searchBox().getValue();
            scroll = options.getOptionList().scrollAmount();
        }
        String keepSearch = search;
        double keepScroll = scroll;
        String key = id.toString();
        ColorPickerScreen picker = new ColorPickerScreen(parent, subject, entryRgb(id), DebugPalette.defaultOf(key),
                new ColorPickerScreen.Listener() {
                    @Override
                    public void preview(int rgb) {
                        previewId = id;
                        previewRgb = rgb;
                    }

                    @Override
                    public void apply(int rgb) {
                        previewId = null;
                        saveColors(colors -> colors.put(key, Map.of(EnhancedDebugSettings.RGB, rgb)));
                    }

                    @Override
                    public void reset() {
                        previewId = null;
                        saveColors(colors -> colors.remove(key));
                    }

                    @Override
                    public void cancelled() {
                        previewId = null;
                    }
                }, () -> {
                    previewId = null;
                    saveColors(Map::clear);
                }, true);
        picker.afterReturn(() -> {
            // Returning re-initializes the F3 + F6 screen: show the same search and scroll position again.
            if (ClientEra.screen(mc) instanceof DebugOptionsScreen options && options.getOptionList() != null) {
                options.getOptionList().updateSearch(keepSearch);
                options.getOptionList().setScrollAmount(keepScroll);
            }
        });
        ClientEra.open(mc, picker);
    }

    @SuppressWarnings("unchecked")
    private static void saveColors(java.util.function.Consumer<Map<String, Map<String, Object>>> edit) {
        CoreRuntime core = QolUnifiedClient.core();
        if (core == null || !active()) {
            return;
        }
        var choice = core.choices().get(EnhancedDebugSettings.ID);
        var colors = new LinkedHashMap<>((Map<String, Map<String, Object>>) choice.settings()
                .get(EnhancedDebugSettings.COLORS));
        edit.accept(colors);
        if (colors.size() > EnhancedDebugSettings.MAX_COLORS) {
            LOGGER.warn("Feature {}: at most {} custom debug colors; not saved", EnhancedDebugSettings.ID,
                    EnhancedDebugSettings.MAX_COLORS);
            return;
        }
        core.saveAndApply(Map.of(EnhancedDebugSettings.ID,
                choice.withSettings(choice.settings().with(EnhancedDebugSettings.COLORS, Map.copyOf(colors)))));
    }

    // ---- Read-only views for game tests (enhanced-debug-v1.md §9) ----

    /** The entity count as the metric sees it now: block, total, per-type counts by type id, the target's type. */
    public record CountView(String block, int total, Map<String, Integer> byType, String targetType) {
    }

    /** The label drawn in the last HUD frame. */
    public record LabelView(String text, int x, int y, int width, int height, int argb) {
    }

    public static CountView entityCount() {
        EntityCounter.Result r = EntityCounter.current();
        if (r == null) {
            return null;
        }
        var byType = new LinkedHashMap<String, Integer>();
        for (var g : r.groups()) {
            byType.put(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(g.key()).toString(),
                    g.count());
        }
        return new CountView(r.pos().getX() + " " + r.pos().getY() + " " + r.pos().getZ(), r.total(), byType,
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(r.targetType()).toString());
    }

    public static LabelView lastLabel() {
        Object[] l = EntityCountLabel.last();
        return l == null ? null : new LabelView((String) l[0], (int) l[1], (int) l[2], (int) l[3], (int) l[4],
                (int) l[5]);
    }

    /** The metric's F3 lines now, as the overlay would draw them. */
    public static List<String> entityCountLines() {
        return EntityCountMetric.INSTANCE.lines();
    }

    // ---- ED2: metrics ----

    public static boolean isMetricId(Identifier id) {
        return NAMESPACE.equals(id.getNamespace()) && id.getPath().startsWith(METRIC_PREFIX);
    }

    public static Identifier metricId(DebugMetric metric) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, METRIC_PREFIX + metric.id());
    }

    /** The private identifiers of the metrics to draw in this frame, in registration order. */
    public static List<Identifier> visibleMetrics(boolean overlayOpen) {
        SettingsSnapshot settings = EnhancedDebugFeature.settings();
        if (settings == null) {
            return List.of();
        }
        boolean reduced = Minecraft.getInstance().showOnlyReducedInfo();
        List<Identifier> visible = null;
        for (DebugMetric metric : DebugMetrics.all()) {
            if (metricMode(settings, metric).shows(overlayOpen)
                    && (!reduced || metric.allowedWithReducedDebugInfo())) {
                if (visible == null) {
                    visible = new ArrayList<>(2);
                }
                visible.add(metricId(metric));
            }
        }
        return visible == null ? List.of() : visible;
    }

    /** The entry that draws a metric, for a private metric identifier; null for any other identifier. */
    public static DebugScreenEntry metricEntry(Identifier id) {
        if (!isMetricId(id) || !active()) {
            return null;
        }
        MetricDebugEntry entry = METRIC_ENTRIES.get(id);
        if (entry == null) {
            var metric = DebugMetrics.find(id.getPath().substring(METRIC_PREFIX.length()));
            if (metric.isEmpty()) {
                return null;
            }
            entry = new MetricDebugEntry(id, metric.get());
            METRIC_ENTRIES.put(id, entry);
        }
        return entry;
    }

    /** Whether a metric shows now, by its mode, the F3 overlay state and reduced debug info. */
    static boolean metricShows(DebugMetric metric) {
        SettingsSnapshot settings = EnhancedDebugFeature.settings();
        Minecraft mc = Minecraft.getInstance();
        return settings != null && metricMode(settings, metric).shows(mc.debugEntries.isOverlayVisible())
                && (!mc.showOnlyReducedInfo() || metric.allowedWithReducedDebugInfo());
    }

    static int metricRgb(DebugMetric metric) {
        SettingsSnapshot settings = EnhancedDebugFeature.settings();
        return settings == null ? metric.defaultRgb() : metricRgb(settings, metric);
    }

    @SuppressWarnings("unchecked")
    static MetricMode metricMode(SettingsSnapshot settings, DebugMetric metric) {
        var entry = ((Map<String, Map<String, Object>>) settings.get(EnhancedDebugSettings.METRICS)).get(metric.id());
        return entry == null ? metric.defaultMode() : MetricMode.of((String) entry.get(EnhancedDebugSettings.MODE));
    }

    @SuppressWarnings("unchecked")
    static int metricRgb(SettingsSnapshot settings, DebugMetric metric) {
        var entry = ((Map<String, Map<String, Object>>) settings.get(EnhancedDebugSettings.METRICS)).get(metric.id());
        return entry != null && entry.get(EnhancedDebugSettings.RGB) instanceof Integer rgb ? rgb : metric.defaultRgb();
    }
}
