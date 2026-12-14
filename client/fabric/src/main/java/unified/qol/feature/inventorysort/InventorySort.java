package unified.qol.feature.inventorysort;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import unified.qol.core.*;
import unified.qol.core.SettingDescriptor.BooleanSetting;
import unified.qol.core.SettingDescriptor.EnumSetting;
import unified.qol.core.era.EraWidgets;
import unified.qol.core.gui.*;

import static unified.qol.core.ApplyMode.LIVE;

public final class InventorySort implements Feature {
    private static final String ID = "inventory_sort";
    private static final String PREFIX = "qol_unified.feature.inventory_sort.";
    private static final List<String> KEYS = List.of("off", "r", "shift_r", "g", "shift_g", "v", "shift_v",
            "j", "shift_j", "k", "shift_k", "y", "shift_y");
    private static final FeatureDescriptor DESCRIPTOR = descriptorForSort();
    private static FeatureContext active;
    private static SortOperation operation;
    private static Object consent;
    private static Controls controls;

    private static FeatureDescriptor descriptorForSort() {
        List<SettingDescriptor> settings = new ArrayList<>();
        for (String option : List.of("player", "storage", "merge", "buttons", "hotbar", "remote")) {
            settings.add(new BooleanSetting(option, !option.equals("hotbar") && !option.equals("remote"), LIVE));
        }
        settings.add(new EnumSetting("order", "category", List.of("category", "identifier"), LIVE));
        for (String target : List.of("player", "storage")) {
            settings.add(new EnumSetting(target + "_key", "off", KEYS, LIVE));
        }
        for (String target : List.of("player", "storage")) {
            int count = target.equals("player") ? 36 : 54;
            for (int i = 1; i <= count; i++) settings.add(new BooleanSetting(target + "_" + i, false, LIVE));
        }
        return new FeatureDescriptor(ID, FeatureCategory.INVENTORY, true, LIVE, settings, List.of());
    }

    @Override public FeatureDescriptor descriptor() { return DESCRIPTOR; }
    @Override public void enable(FeatureContext context) { active = context; }
    @Override public void disable() {
        active = null;
        operation = null;
        consent = null;
    }

    private static boolean enabled(String option) {
        return active != null && active.settings().getBoolean(option);
    }

    private static boolean permitted(Minecraft mc) {
        return mc.hasSingleplayerServer() || enabled("remote") && consent != null && consent == mc.getConnection();
    }

    private static final InventoryLayouts.Provider ROW = new InventoryLayouts.Provider() {
        public GuiContribution contribution(AbstractContainerScreen<?> screen) {
            if (controls == null || controls.screen != screen || active == null) return null;
            return controls.visible() ? new GuiContribution(ID, 100, 5, 18, 18, 176, 160, GuiAlign.END, true) : null;
        }

        public void layoutChanged(AbstractContainerScreen<?> screen) {
            if (controls != null && controls.screen == screen) controls.place();
        }
    };

    public static void register() {
        InventoryLayouts.register(ROW);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (consent != mc.getConnection() || !enabled("remote")) consent = null;
            if (operation != null && (!permitted(mc) || active == null || !operation.tick(mc, active.settings()))) {
                operation = null;
            }
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            operation = null;
            controls = null;
            if (!(screen instanceof AbstractContainerScreen<?> container) || SortOperation.storage(container) < 0) return;
            Controls row = new Controls(mc, container);
            controls = row;
            row.place();
            ScreenEvents.afterTick(screen).register(s -> row.place());
            ScreenEvents.remove(screen).register(s -> {
                if (controls == row) {
                    controls = null;
                    operation = null;
                }
            });
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> row.key(event));
            ScreenKeyboardEvents.allowKeyRelease(screen).register((s, event) -> {
                if (event.key() == row.held) row.held = -1;
                return true;
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                boolean dragging = !row.down.isEmpty();
                row.down.add(event.button());
                if (operation != null) {
                    operation = null;
                    row.consumed.add(event.button());
                    return false;
                }
                // A reflow between the frame and the press must never turn a button into an outside drop.
                Button drawn = row.at(event.x(), event.y());
                row.place();
                Button current = row.at(event.x(), event.y());
                if (drawn == null && current == null) return true;
                // Vanilla can drop a carried stack on release outside the menu even without a press.
                row.consumed.add(event.button());
                if (!dragging && drawn == current && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
                    row.press(current);
                }
                return false;
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) ->
                    !row.consumed.contains(event.button()));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                row.down.remove(event.button());
                return !row.consumed.remove(event.button())
                        && (container.getMenu().getCarried().isEmpty() || row.at(event.x(), event.y()) == null);
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, dx, dy) -> {
                if (operation == null) return true;
                operation = null;
                return false;
            });
        });
    }

    private static final class Controls {
        final Minecraft mc;
        final AbstractContainerScreen<?> screen;
        final List<Button> buttons = new ArrayList<>();
        final Button player;
        final Button storage;
        final Button allow;
        int held = -1;
        final java.util.Set<Integer> down = new java.util.HashSet<>();
        final java.util.Set<Integer> consumed = new java.util.HashSet<>();

        Controls(Minecraft mc, AbstractContainerScreen<?> screen) {
            this.mc = mc;
            this.screen = screen;
            player = button("sort_player");
            storage = button("sort_storage");
            allow = button("allow");
            allow.setTooltip(Tooltip.create(Component.translatable(PREFIX + "warning")));
        }

        Button button(String label) {
            Button b = Button.builder(Component.translatable(PREFIX + label), this::press).bounds(0, 0, 78, 18).build();
            InventoryLayouts.own(b);
            EraWidgets.setVisible(b, false);
            Screens.getWidgets(screen).add(b);
            buttons.add(b);
            return b;
        }

        boolean visible() {
            return (enabled("player") || enabled("storage") && SortOperation.storage(screen) > 0)
                    && (permitted(mc) ? enabled("buttons") : enabled("remote"));
        }

        void place() {
            if (controls != this) return;
            var allocation = InventoryLayouts.snapshot(screen, ROW).of(ID);
            for (Button b : buttons) EraWidgets.setVisible(b, false);
            if (allocation == null || !allocation.placed()) return;
            var rect = allocation.rect();
            if (!permitted(mc)) {
                show(allow, rect.x(), rect.y(), rect.width());
            } else {
                int width = rect.width() / 2 - 1;
                if (enabled("player")) show(player, rect.x(), rect.y(), width);
                if (enabled("storage") && SortOperation.storage(screen) > 0) {
                    show(storage, rect.right() - width, rect.y(), width);
                }
            }
        }

        void show(Button b, int x, int y, int width) {
            b.setPosition(x, y);
            b.setWidth(width);
            EraWidgets.setVisible(b, true);
        }

        Button at(double x, double y) {
            for (Button b : buttons) {
                if (EraWidgets.visible(b) && b.isMouseOver(x, y)) return b;
            }
            return null;
        }

        void press(Button b) {
            if (controls != this || !EraWidgets.visible(b)) return;
            if (b == allow && enabled("remote")) consent = mc.getConnection();
            else if (b != allow) start(b == storage);
        }

        boolean key(KeyEvent event) {
            if (event.key() == held) return false;
            if (operation != null) {
                operation = null;
                return event.isEscape();
            }
            if (active == null || !permitted(mc) || !down.isEmpty() || event.hasControlDown() || event.hasAltDown()
                    || screen.getFocused() instanceof EditBox) return true;
            String name = InputConstants.getKey(event).getName();
            if (!name.startsWith("key.keyboard.")) return true;
            String chord = (event.hasShiftDown() ? "shift_" : "") + name.substring("key.keyboard.".length());
            boolean first = chord.equals(active.settings().getEnum("player_key"));
            boolean second = chord.equals(active.settings().getEnum("storage_key"));
            if (first == second || chord.equals("off")) return true;
            for (var mapping : mc.options.keyMappings) if (mapping.matches(event)) return true;
            if (List.of("jei", "rei", "roughlyenoughitems", "emi").stream()
                    .anyMatch(FabricLoader.getInstance()::isModLoaded)) return true;
            if (!start(second)) return true;
            held = event.key();
            return false;
        }

        boolean start(boolean container) {
            if (controls != this || operation != null || !permitted(mc)
                    || !enabled(container ? "storage" : "player")) return false;
            try {
                operation = new SortOperation(mc, screen, container, active.settings());
                return true;
            } catch (IllegalArgumentException unsafe) {
                org.slf4j.LoggerFactory.getLogger(ID).debug("inventory_sort declined: {}", unsafe.getMessage());
                return false;
            }
        }
    }
}
