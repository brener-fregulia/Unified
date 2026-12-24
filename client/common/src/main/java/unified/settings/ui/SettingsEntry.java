package unified.settings.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import unified.client.LoaderHooks;
import unified.client.era.ClientEra;
import unified.settings.transfer.ConfigTransfers;

/**
 * The Settings entry points into the workspace, the same on every loader ({@link LoaderHooks}): the one key mapping, the one
 * Options button and the title-screen key.
 */
public final class SettingsEntry {
    public static final String MOD_ID = "unified_settings";
    public static final String KEY_OPEN = "key.unified_settings.open";
    public static final String OPTIONS_BUTTON = "unified_settings.options_button";

    private static volatile @Nullable KeyMapping openKey;

    private SettingsEntry() {
    }

    /**
     * Wires the key mapping (default physical U), the Options button and the title-screen key; called once by the
     * bootstrap, before any component starts.
     */
    public static void register() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "unified"));
        KeyMapping key = LoaderHooks.get().registerKey(
                new KeyMapping(KEY_OPEN, ClientEra.KEYBOARD, InputConstants.KEY_U, category));
        openKey = key;
        LoaderHooks.get().onTick(minecraft -> onClientTick(minecraft, key));
        LoaderHooks.get().onScreenInit((minecraft, screen) -> {
            if (screen instanceof OptionsScreen) {
                addOptionsButton(minecraft, screen);
            }
            if (screen instanceof TitleScreen) {
                LoaderHooks.get().screen(screen).afterKey(event -> {
                    if (!key.isUnbound() && key.matches(event)) {
                        ClientEra.open(minecraft, new UnifiedSettingsScreen(screen));
                    }
                });
            }
        });
    }

    /** Adds the single button at its Tab position; replaces the copy of an earlier init of the same screen. */
    private static void addOptionsButton(Minecraft minecraft, Screen screen) {
        List<AbstractWidget> widgets = LoaderHooks.get().widgets(screen);
        widgets.removeIf(SettingsEntry::isOptionsButton);
        OptionsButton placed = optionsButton(screen, screen.width, screen.height, widgets, minecraft.font);
        if (placed != null) {
            widgets.add(placed.index(), placed.button());
        }
    }

    /** The registered key mapping, once registered; for QoL's key migration and tests. */
    public static @Nullable KeyMapping getOpenKey() {
        return openKey;
    }

    /** Client tick: each press of {@code key} outside any screen opens the workspace. Client thread only. */
    private static void onClientTick(Minecraft minecraft, KeyMapping key) {
        ConfigTransfers.onClientTick(minecraft);
        while (key.consumeClick()) {
            if (ClientEra.screen(minecraft) == null) {
                ClientEra.open(minecraft, new UnifiedSettingsScreen(null));
            }
        }
    }

    /** The Options button and where it goes in the screen's widget list (its Tab position). */
    record OptionsButton(Button button, int index) {
    }

    /**
     * The single "Unified Settings…" button for the Options {@code screen}, or null when no spot fits. Preferred spot
     * (FR1.1): centered between the top controls and the options grid, as wide as the grid's columns, derived from
     * {@code widgets} at the current size and GUI scale ({@link ButtonPlacement#betweenRows}); otherwise the earlier
     * spots beside Done or in a header corner ({@link ButtonPlacement#choose}). It goes in at {@link OptionsButton#index()},
     * so Tab reaches it between the top controls and the grid.
     */
    static @Nullable OptionsButton optionsButton(Screen screen, int width, int height,
            List<AbstractWidget> widgets, Font font) {
        Component label = Component.translatable(OPTIONS_BUTTON);
        int labelWidth = font.width(label) + 20;
        Rect done = null;
        List<Rect> occupied = new ArrayList<>(widgets.size());
        for (AbstractWidget widget : widgets) {
            if (done == null && widget instanceof Button
                    && Objects.equals(widget.getMessage(), CommonComponents.GUI_DONE)) {
                done = rect(widget);
            }
            occupied.add(rect(widget));
        }
        Rect spot = ButtonPlacement.betweenRows(width, height, done, occupied, labelWidth, 20);
        if (spot == null) {
            spot = ButtonPlacement.choose(width, height, done, null, occupied, Math.max(90, labelWidth), 20);
        }
        if (spot == null) {
            return null;
        }
        Button button = Button.builder(label,
                        b -> ClientEra.open(Minecraft.getInstance(), new UnifiedSettingsScreen(screen)))
                .bounds(spot.x(), spot.y(), spot.width(), spot.height()).build();
        return new OptionsButton(button, ButtonPlacement.tabIndex(occupied, spot));
    }

    private static Rect rect(AbstractWidget widget) {
        return new Rect(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
    }

    /** Whether {@code widget} is the Settings Options button. */
    public static boolean isOptionsButton(@Nullable Object widget) {
        return widget instanceof Button button && button.getMessage().getContents() instanceof TranslatableContents t
                && OPTIONS_BUTTON.equals(t.getKey());
    }
}
