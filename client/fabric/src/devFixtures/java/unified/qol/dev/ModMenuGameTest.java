package unified.qol.dev;

import unified.client.era.ClientEra;
import unified.test.era.TestEra;
import unified.qol.core.era.EraWidgets;
import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.api.ModMenuApi;
import com.terraformersmc.modmenu.gui.ModsScreen;
import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import com.terraformersmc.modmenu.gui.widget.entries.ModListEntry;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import unified.client.fabric.UnifiedModMenu;
import unified.settings.config.WorkspacePreferences;
import unified.settings.registry.ModuleEntry;
import unified.settings.registry.ProviderRegistry;
import unified.settings.ui.NavList;
import unified.settings.ui.SettingsEntry;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.settings.ui.WorkspaceKeys;
import unified.settings.ui.WorkspaceNavigation;

/**
 * Development-only client game test of the optional Mod Menu integration (FR1.1; unified-settings-integration.md
 * §29.2), scenario {@code modmenu}: the only run with Mod Menu installed (from {@code build/modmenu-runtime}, never from
 * the Unified JAR). Mod Menu's Configure button opens the one Unified Settings workspace and Back returns to Mod Menu;
 * the Options button stays available alongside it.
 */
final class ModMenuGameTest {
    private static final String MOD_ID = "unified_client";

    private final ClientGameTestContext ctx;

    ModMenuGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeGui();
        });
        check(FabricLoader.getInstance().isModLoaded("modmenu"), "Mod Menu is installed in this run");
        // Exactly one modmenu entry point for Unified, of the adapter class.
        List<EntrypointContainer<ModMenuApi>> ours = FabricLoader.getInstance()
                .getEntrypointContainers("modmenu", ModMenuApi.class).stream()
                .filter(c -> c.getProvider().getMetadata().getId().equals(MOD_ID)).toList();
        check(ours.size() == 1 && ours.getFirst().getEntrypoint() instanceof UnifiedModMenu,
                "one Unified modmenu entry point: " + ours.size());
        WorkspacePreferences preferences = ctx.computeOnClient(mc -> WorkspacePreferences.shared());
        int modules = ProviderRegistry.modules().size();

        // Mod Menu's list: Unified has a config screen; the Configure button opens the workspace.
        ctx.setScreen(() -> ModMenuApi.createModsScreen(new TitleScreen()));
        ctx.waitForScreen(ModsScreen.class);
        ctx.waitTicks(5);
        Screen mods = ctx.computeOnClient(mc -> ClientEra.screen(mc));
        check(ctx.computeOnClient(mc -> ((ModsScreen) mods).getModHasConfigScreen(MOD_ID)),
                "Mod Menu sees Unified's config screen");
        ctx.getInput().typeChars("Unified");
        ctx.waitTicks(5);
        // Select Unified's row with the mouse, then press its Configure button, as a player does.
        clickAt(ctx.computeOnClient(mc -> {
            ModListWidget list = (ModListWidget) ClientEra.screen(mc).children().stream()
                    .filter(ModListWidget.class::isInstance).findFirst().orElseThrow();
            ModListEntry entry = list.children().stream().filter(e -> e.getMod().getId().equals(MOD_ID))
                    .findFirst().orElseThrow(() -> new AssertionError("Unified is not listed"));
            return EraTest.rowCenter(mc, list, entry);
        }));
        check(ctx.computeOnClient(mc -> ((ModsScreen) mods).getSelectedEntry().getMod().getId().equals(MOD_ID)),
                "Unified selected in Mod Menu");
        shot("01-mod-list");
        clickConfigure();
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof UnifiedSettingsScreen),
                "the Configure button opens the workspace");
        shot("02-workspace-from-mod-menu");
        // The same shared preferences and providers: no second Settings infrastructure.
        check(ctx.computeOnClient(mc -> WorkspacePreferences.shared()) == preferences, "the same preferences");
        check(ProviderRegistry.modules().size() == modules && distinctModules(), "the same providers, once each");
        // The sidebar expansion is the shared one (§29.3; since SC9.3 per category): HUD & Information toggled here
        // shows the same from Options below.
        boolean hudOpen = hudExpanded();
        ctx.runOnClient(mc -> visit(ClientEra.screen(mc), w -> {
            if (w instanceof NavList.RowButton row && row.getRow().kind() == WorkspaceNavigation.Kind.CATEGORY
                    && row.getRow().moduleId().equals("qol_unified")
                    && "hud_information".equals(row.getRow().categoryId())) {
                pressKey(w, hudOpen ? InputConstants.KEY_LEFT : InputConstants.KEY_RIGHT);
            }
        }));
        ctx.waitTicks(2);
        check(hudExpanded() != hudOpen, "HUD & Information toggled from Mod Menu's workspace");
        // Back returns to the very Mod Menu screen that opened it.
        clickKey(WorkspaceKeys.BACK);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc)) == mods, "Back returns to Mod Menu");
        shot("03-back-in-mod-menu");
        // Escape too, through Mod Menu's own path.
        ctx.runOnClient(mc -> ((ModsScreen) mods).safelyOpenConfigScreen(MOD_ID));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(2);
        ctx.getInput().pressKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_ESCAPE));
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc)) == mods, "Escape returns to Mod Menu");

        // The Options entry stays available with Mod Menu installed, and returns to Options.
        ctx.setScreen(() -> TestEra.options(new TitleScreen()));
        ctx.waitForScreen(OptionsScreen.class);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> count(ClientEra.screen(mc), SettingsEntry::isOptionsButton)) == 1,
                "one Unified button in Options with Mod Menu installed");
        shot("04-options-with-mod-menu");
        Screen options = ctx.computeOnClient(mc -> ClientEra.screen(mc));
        clickKey(SettingsEntry.OPTIONS_BUTTON);
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        check(hudExpanded() != hudOpen, "the toggle made from Mod Menu shows from Options");
        ctx.runOnClient(mc -> visit(ClientEra.screen(mc), w -> {
            if (w instanceof NavList.RowButton row && row.getRow().kind() == WorkspaceNavigation.Kind.CATEGORY
                    && row.getRow().moduleId().equals("qol_unified")
                    && "hud_information".equals(row.getRow().categoryId())) {
                pressKey(w, hudOpen ? InputConstants.KEY_RIGHT : InputConstants.KEY_LEFT);
            }
        }));
        ctx.waitTicks(2);
        clickKey(WorkspaceKeys.BACK);
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc)) == options, "Back returns to Options");
        ctx.setScreen(TitleScreen::new);
    }

    /** Clicks Mod Menu's Configure button for the selected mod: the active icon button in the details pane. */
    private void clickConfigure() {
        clickAt(ctx.computeOnClient(mc -> {
            List<AbstractWidget> found = new ArrayList<>();
            visit(ClientEra.screen(mc), w -> {
                // The filter toggle is an icon button too; Configure is in the details pane (right). Its class differs between
                // Mod Menu versions; the pane's other buttons are wide.
                if (w instanceof Button && w.getWidth() == w.getHeight() && EraWidgets.visible(w) && w.active && w.getX() >= ClientEra.screen(mc).width / 2) {
                    found.add(w);
                }
            });
            check(found.size() == 1, "one Configure button: " + found.size());
            AbstractWidget w = found.getFirst();
            return center(mc, w.getX(), w.getY(), w.getWidth(), w.getHeight());
        }));
    }

    private static double[] center(Minecraft mc, int x, int y, int width, int height) {
        int scale = (int) mc.getWindow().getGuiScale(); // a whole number
        return new double[] {(x + width / 2.0) * scale, (y + height / 2.0) * scale};
    }

    private void clickAt(double[] at) {
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
    }

    private boolean hudExpanded() {
        return ctx.computeOnClient(mc -> ((UnifiedSettingsScreen) ClientEra.screen(mc)).navigation()
                .isExpanded("qol_unified", "hud_information"));
    }

    private static boolean distinctModules() {
        var ids = new HashSet<String>();
        for (ModuleEntry entry : ProviderRegistry.modules()) {
            if (!ids.add(entry.modId())) {
                return false;
            }
        }
        return true;
    }

    private void clickKey(String key) {
        double[] at = ctx.computeOnClient(mc -> {
            List<AbstractWidget> found = new ArrayList<>();
            visit(ClientEra.screen(mc), w -> {
                if (EraWidgets.visible(w) && w.active && w.getMessage().getContents() instanceof TranslatableContents t
                        && t.getKey().equals(key)) {
                    found.add(w);
                }
            });
            AbstractWidget w = found.getFirst();
            int scale = (int) mc.getWindow().getGuiScale(); // a whole number
            return new double[] {(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
    }

    private static int count(Screen screen, java.util.function.Predicate<Object> test) {
        int[] n = new int[1];
        visit(screen, w -> {
            if (test.test(w)) {
                n[0]++;
            }
        });
        return n[0];
    }

    private static void visit(GuiEventListener listener, Consumer<AbstractWidget> action) {
        if (listener instanceof AbstractWidget widget) {
            action.accept(widget);
        }
        if (listener instanceof ContainerEventHandler container) {
            for (GuiEventListener child : List.copyOf(container.children())) {
                visit(child, action);
            }
        }
    }

    private void shot(String name) {
        ctx.waitTicks(2);
        ctx.takeScreenshot("modmenu-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }

    /** A key press on one widget; the name table splits an event only when it is a variable. */
    private static boolean pressKey(net.minecraft.client.gui.components.events.GuiEventListener widget, int key) {
        KeyEvent event = TestEra.key(key, 0, 0);
        return widget.keyPressed(event);
    }
}
