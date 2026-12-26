package unified.qol.core.color;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import unified.client.era.ClientEra;
import unified.client.era.TextBoxes;
import unified.qol.core.era.EraClient;

/**
 * A small color picker (enhanced-debug-v1.md §5.3): a preview, a hexadecimal field, red/green/blue sliders, a preset
 * palette, "Reset to default", optionally "Restore palette defaults", Done and Cancel. Every change is reported to
 * {@link Listener#preview} at once; Done applies, Cancel and Escape discard. It holds no feature logic and writes no
 * configuration itself.
 */
public final class ColorPickerScreen extends Screen {
    public static final String TITLE = "qol_unified.color_picker.title";
    public static final String HEX = "qol_unified.color_picker.hex";
    public static final String RED = "qol_unified.color_picker.red";
    public static final String GREEN = "qol_unified.color_picker.green";
    public static final String BLUE = "qol_unified.color_picker.blue";
    public static final String PRESETS = "qol_unified.color_picker.presets";
    public static final String RESET = "qol_unified.color_picker.reset";
    public static final String RESET_TOOLTIP = "qol_unified.color_picker.reset.tooltip";
    public static final String RESTORE_ALL = "qol_unified.color_picker.restore_all";
    public static final String RESTORE_ALL_CONFIRM = "qol_unified.color_picker.restore_all.confirm";
    public static final String RESTORE_ALL_MESSAGE = "qol_unified.color_picker.restore_all.message";
    public static final String PRESET = "qol_unified.color_picker.preset";

    /**
     * Preset palette: the Enhanced Debug category colors first, then neutral and strong accents. Light enough to stay
     * legible on the F3 overlay's dark background.
     */
    public static final List<Integer> PRESET_COLORS = List.of(
            0x8CE68C, 0x7FDBEA, 0xF2C25B, 0xB8DC72, 0xFFAA55, 0xC9A0FF, 0xE0E0E0, 0xFFFFFF,
            0xFF6B6B, 0xFF8FD0, 0xFFE066, 0x55FF55, 0x55FFFF, 0x8FA8FF, 0xAAAAAA, 0x9C9C9C);

    /** What the caller does with the choice. */
    public interface Listener {
        /** A new color is shown in the picker (live preview); nothing is saved. */
        default void preview(int rgb) {
        }

        /** Done: keep this color. */
        void apply(int rgb);

        /** Reset to default: forget the custom color. */
        void reset();

        /** Cancel or Escape: the previous color stays. */
        default void cancelled() {
        }
    }

    private final Screen parent;
    private final Component subject;
    private final int defaultRgb;
    private final Listener listener;
    private final Runnable restoreAll;
    private final boolean debugBackground;
    private int rgb;
    private boolean finished;
    private boolean syncing;
    private Runnable afterReturn = () -> { };
    private ColorSwatch preview;
    private EditBox hex;
    private final List<ChannelSlider> sliders = new ArrayList<>();

    /**
     * @param restoreAll restores every color of the owning palette, or null to hide that button
     * @param debugBackground draw the F3 overlay behind the picker, as the F3 + F6 screen does, for a live preview
     */
    public ColorPickerScreen(Screen parent, Component subject, int current, int defaultRgb, Listener listener,
            Runnable restoreAll, boolean debugBackground) {
        super(Component.translatable(TITLE, subject));
        this.parent = parent;
        this.subject = subject;
        this.rgb = current & Rgb.MAX;
        this.defaultRgb = defaultRgb & Rgb.MAX;
        this.listener = listener;
        this.restoreAll = restoreAll;
        this.debugBackground = debugBackground;
    }

    public int rgb() {
        return rgb;
    }

    /** Runs after the parent screen is shown again, e.g. to restore its search or scroll position. */
    public void afterReturn(Runnable action) {
        this.afterReturn = action;
    }

    @Override
    protected void init() {
        sliders.clear();
        int cx = width / 2;
        int top = Math.max(4, (height - 232) / 2);
        StringWidget title = new StringWidget(getTitle(), font);
        title.setPosition(cx - title.getWidth() / 2, top);
        addRenderableWidget(title);

        int y = top + 16;
        preview = new ColorSwatch(cx - 80, y, 20, subject, rgb, s -> { });
        preview.setWidth(44);
        addRenderableWidget(preview);
        StringWidget hexLabel = new StringWidget(Component.translatable(HEX), font);
        hexLabel.setPosition(cx - 30, y + 6);
        addRenderableWidget(hexLabel);
        hex = new EditBox(font, cx + 10, y, 70, 20, Component.translatable(HEX));
        hex.setMaxLength(7);
        hex.setValue(Rgb.hex(rgb));
        TextBoxes.onText(hex, this::typed);
        addRenderableWidget(hex);

        y += 26;
        String[] keys = {RED, GREEN, BLUE};
        for (int channel = 0; channel < 3; channel++) {
            ChannelSlider slider = new ChannelSlider(cx - 80, y, 160, keys[channel], 16 - channel * 8);
            sliders.add(slider);
            addRenderableWidget(slider);
            y += 22;
        }

        y += 4;
        StringWidget presets = new StringWidget(Component.translatable(PRESETS), font);
        presets.setPosition(cx - 80, y);
        addRenderableWidget(presets);
        y += 12;
        int size = 14;
        int gap = 4;
        int perRow = 8;
        int rowWidth = perRow * size + (perRow - 1) * gap;
        for (int i = 0; i < PRESET_COLORS.size(); i++) {
            int px = cx - rowWidth / 2 + (i % perRow) * (size + gap);
            int py = y + (i / perRow) * (size + gap);
            int color = PRESET_COLORS.get(i);
            addRenderableWidget(new ColorSwatch(px, py, size,
                    Component.translatable(PRESET, i + 1), color, s -> choose(s.rgb())));
        }
        y += 2 * (size + gap) + 6;

        Button reset = Button.builder(Component.translatable(RESET), b -> {
                    finished = true;
                    listener.reset();
                    close();
                }).bounds(restoreAll == null ? cx - 75 : cx - 152, y, 150, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(
                        Component.translatable(RESET_TOOLTIP, Rgb.hex(defaultRgb))))
                .build();
        addRenderableWidget(reset);
        if (restoreAll != null) {
            addRenderableWidget(Button.builder(Component.translatable(RESTORE_ALL), b -> confirmRestoreAll())
                    .bounds(cx + 2, y, 150, 20).build());
        }
        y += 24;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> {
            finished = true;
            listener.apply(rgb);
            close();
        }).bounds(cx - 82, y, 80, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(cx + 2, y, 80, 20).build());
        syncControls(true);
    }

    private void confirmRestoreAll() {
        ClientEra.open(minecraft, new ConfirmScreen(yes -> {
            if (yes) {
                finished = true;
                restoreAll.run();
                close();
            } else {
                ClientEra.open(minecraft, this);
            }
        }, Component.translatable(RESTORE_ALL_CONFIRM),
                Component.translatable(RESTORE_ALL_MESSAGE).withStyle(ChatFormatting.GRAY)));
    }

    /** A preset or slider chose a color. */
    void choose(int color) {
        if ((color & Rgb.MAX) == rgb) {
            return;
        }
        rgb = color & Rgb.MAX;
        syncControls(true);
        listener.preview(rgb);
    }

    private void typed(String text) {
        if (syncing) {
            return;
        }
        OptionalInt parsed = Rgb.parseHex(text);
        hex.setTextColor(parsed.isPresent() ? 0xFFE0E0E0 : 0xFFFF5555);
        if (parsed.isPresent() && parsed.getAsInt() != rgb) {
            rgb = parsed.getAsInt();
            syncControls(false);
            listener.preview(rgb);
        }
    }

    private void syncControls(boolean hexToo) {
        syncing = true;
        try {
            preview.setRgb(rgb);
            for (ChannelSlider slider : sliders) {
                slider.show();
            }
            if (hexToo) {
                hex.setValue(Rgb.hex(rgb));
                hex.setTextColor(0xFFE0E0E0);
            }
        } finally {
            syncing = false;
        }
    }

    @Override
    public void extractBlurredBackground(GuiGraphicsExtractor graphics) {
        if (debugBackground) {
            EraClient.extractDebugOverlay(minecraft, graphics);
        }
        super.extractBlurredBackground(graphics);
    }

    @Override
    public void onClose() {
        if (!finished) {
            finished = true;
            listener.cancelled();
        }
        close();
    }

    private void close() {
        ClientEra.open(minecraft, parent);
        afterReturn.run();
    }

    /** One 0–255 channel; {@code shift} selects it in 0xRRGGBB. */
    private final class ChannelSlider extends AbstractSliderButton {
        private final String key;
        private final int shift;

        ChannelSlider(int x, int y, int width, String key, int shift) {
            super(x, y, width, 20, Component.empty(), 0);
            this.key = key;
            this.shift = shift;
        }

        int channel() {
            return (int) Math.round(value * 255);
        }

        void show() {
            value = ((rgb >> shift) & 0xFF) / 255.0;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable(key, channel()));
        }

        @Override
        protected void applyValue() {
            if (!syncing) {
                choose((rgb & ~(0xFF << shift)) | channel() << shift);
            }
        }
    }
}
