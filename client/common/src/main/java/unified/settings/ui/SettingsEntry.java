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
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The Settings entry points into the workspace, shared by the loader adapters (Fabric {@code FabricClientPlatform},
 * NeoForge {@code NeoForgeClientPlatform}): the one key mapping and the one Options button. The adapters only wire
 * these to their loader's registration and screen events; behavior and identifiers live here so both loaders match.
 */
public final class SettingsEntry {
    public static final String MOD_ID = "unified_settings";
    public static final String KEY_OPEN = "key.unified_settings.open";
    public static final String OPTIONS_BUTTON = "unified_settings.options_button";

    private static volatile @Nullable KeyMapping openKey;

    private SettingsEntry() {
    }

    /** The key category's id; the adapter registers the category with its loader. */
    public static Identifier categoryId() {
        return Identifier.fromNamespaceAndPath(MOD_ID, "unified");
    }

    /** The shared key mapping (default physical U) in {@code category}; the adapter registers it with its loader. */
    public static KeyMapping createOpenKey(KeyMapping.Category category) {
        return new KeyMapping(KEY_OPEN, InputConstants.Type.KEYBOARD, InputConstants.KEY_U, category);
    }

    /** The registered key mapping, once an adapter has registered it; for QoL's key migration and tests. */
    public static @Nullable KeyMapping getOpenKey() {
        return openKey;
    }

    /** Set by the adapter after registering the key mapping. */
    public static void setOpenKey(@Nullable KeyMapping key) {
        openKey = key;
    }

    /** Client tick: each press of {@code key} outside any screen opens the workspace. Client thread only. */
    public static void onClientTick(Minecraft minecraft, KeyMapping key) {
        while (key.consumeClick()) {
            if (minecraft.gui.screen() == null) {
                minecraft.gui.setScreen(new UnifiedSettingsScreen(null));
            }
        }
    }

    /**
     * The title screen also opens the workspace with the key, as Unified: QoL's former key did. Returns whether
     * {@code matches} (the key event matched the unbound-checked key) opened it. Client thread only.
     */
    public static boolean onTitleScreenKey(Minecraft minecraft, Screen screen, KeyMapping key, boolean matches) {
        if (key.isUnbound() || !matches) {
            return false;
        }
        minecraft.gui.setScreen(new UnifiedSettingsScreen(screen));
        return true;
    }

    /**
     * The single "Unified Settings…" button for the Options {@code screen}, where it overlaps none of {@code widgets},
     * or null when no spot fits. The adapter first removes an earlier copy (found with {@link #isOptionsButton}) and
     * adds the result.
     */
    public static @Nullable Button optionsButton(Screen screen, int width, int height, List<AbstractWidget> widgets,
            Font font) {
        Component label = Component.translatable(OPTIONS_BUTTON);
        int buttonWidth = Math.max(90, font.width(label) + 20);
        Rect done = null;
        List<Rect> occupied = new ArrayList<>(widgets.size());
        for (AbstractWidget widget : widgets) {
            if (done == null && widget instanceof Button
                    && Objects.equals(widget.getMessage(), CommonComponents.GUI_DONE)) {
                done = rect(widget);
            }
            occupied.add(rect(widget));
        }
        Rect spot = ButtonPlacement.choose(width, height, done, null, occupied, buttonWidth, 20);
        if (spot == null) {
            return null;
        }
        return Button.builder(label, button -> Minecraft.getInstance().gui.setScreen(new UnifiedSettingsScreen(screen)))
                .bounds(spot.x(), spot.y(), spot.width(), spot.height()).build();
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
