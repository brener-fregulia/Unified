package unified.qol.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.HumanoidArm;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.era.EraClient;
import unified.qol.feature.armorhud.ArmorHudLayout;
import unified.qol.feature.armorhud.ArmorHudRenderer;
import unified.qol.feature.armorhud.ArmorHudSettings;
import unified.qol.ui.screen.QolWorkspace;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.test.era.TestEra;

/**
 * Development-only client game test for Armor HUD (armor-hud-v1.md §7). A disposable singleplayer world in
 * {@code build/run-gametest-armorhud}; checks whether the strip is drawn ({@link ArmorHudRenderer#drawn()}) and the
 * numbers it showed ({@link ArmorHudRenderer#lastNumbers()}); screenshots for visual review.
 */
final class ArmorHudGameTest {
    private static final String ID = ArmorHudSettings.ID;

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    ArmorHudGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("time set noon");
            scale(2);
            check(!drawing(), "nothing worn: no strip");
            fullSet();
            missingAndSpecial();
            numbers();
            refinements();
            hands();
            scales();
            hidden();
        }
    }

    /** Helmet enchanted and undamaged, chestplate half worn, leggings nearly broken, boots full; offhand empty. */
    private void fullSet() {
        wear("head", "netherite_helmet[enchantments={protection:4}]");
        wear("chest", "diamond_chestplate[damage=264]");
        wear("legs", "iron_leggings[damage=220]");
        wear("feet", "leather_boots");
        check(drawing(), "four pieces drawn");
        shot("01-full-set");
        server.runCommand("item replace entity @a weapon.offhand with shield");
        ctx.waitTicks(3);
        check(drawing(), "offhand occupied: still drawn");
        shot("02-offhand-shield");
    }

    /** Missing pieces keep the others in place; Elytra and a carved pumpkin. */
    private void missingAndSpecial() {
        server.runCommand("item replace entity @a armor.chest with air");
        server.runCommand("item replace entity @a weapon.offhand with air");
        ctx.waitTicks(3);
        check(drawing(), "three pieces drawn");
        shot("03-missing-chestplate");
        wear("chest", "elytra[damage=400]");
        wear("head", "carved_pumpkin");
        shot("04-elytra-pumpkin");
    }

    private void numbers() {
        check(numbersOff(), "numbers off by default");
        apply(s -> s.with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, true));
        ctx.waitTicks(3);
        String shown = ctx.computeOnClient(mc -> ArmorHudRenderer.lastNumbers());
        check(shown.equals("_,32,5,65"), "pumpkin has none; Elytra 32, leggings 5, boots 65: " + shown);
        shot("05-numbers-elytra-pumpkin");
        wear("head", "netherite_helmet[enchantments={protection:4}]");
        wear("chest", "netherite_chestplate[damage=1]");
        shown = ctx.computeOnClient(mc -> ArmorHudRenderer.lastNumbers());
        check(shown.equals("407,591,5,65"), "full, partly damaged, nearly broken: " + shown);
        shot("06-numbers-full-damaged-broken");
        server.runCommand("item replace entity @a armor.legs with air");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ArmorHudRenderer.lastNumbers()).equals("407,591,-,65"), "missing leggings");
        shot("07-numbers-missing");
        wear("legs", "iron_leggings[damage=220]");
        apply(s -> s.with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, false));
        ctx.waitTicks(3);
        check(numbersOff(), "numbers off again at once");
    }

    private boolean numbersOff() {
        return !ctx.computeOnClient(mc -> ArmorHudRenderer.lastNumbers()).matches(".*\\d.*");
    }

    // ---- FR1.1: slot backgrounds, number position and size (armor-hud-v1.md §10) ----

    private void refinements() {
        on(core -> {
            SettingsSnapshot s = core.choices().get(ID).settings();
            check(!s.getBoolean(ArmorHudSettings.SHOW_SLOT_BACKGROUNDS)
                    && "above".equals(s.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_POSITION))
                    && "75".equals(s.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_SCALE)), "FR1.1 defaults");
        });
        check(drawing() && !lastStyle().backgrounds(), "drawn without slot backgrounds by default");
        shot("20-no-backgrounds");
        // An empty slot without backgrounds: nothing drawn there, the others keep their places.
        ArmorHudLayout.Origin before = ctx.computeOnClient(mc -> ArmorHudRenderer.lastOrigin());
        server.runCommand("item replace entity @a armor.legs with air");
        ctx.waitTicks(3);
        check(drawing() && before.equals(ctx.computeOnClient(mc -> ArmorHudRenderer.lastOrigin())),
                "stable positions with an empty slot");
        shot("21-no-backgrounds-missing-leggings");
        wear("legs", "iron_leggings[damage=220]");
        apply(s -> s.with(ArmorHudSettings.SHOW_SLOT_BACKGROUNDS, true));
        check(drawing() && lastStyle().backgrounds(), "backgrounds on at once");
        check(before.equals(ctx.computeOnClient(mc -> ArmorHudRenderer.lastOrigin())), "same place with backgrounds");
        shot("22-backgrounds");
        // Every combination of backgrounds, position and size: numbers shown, inside the screen, strip placed.
        apply(s -> s.with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, true));
        for (boolean backgrounds : new boolean[] {false, true}) {
            for (String position : List.of("above", "below")) {
                for (String size : ArmorHudSettings.SCALES) {
                    apply(s -> s.with(ArmorHudSettings.SHOW_SLOT_BACKGROUNDS, backgrounds)
                            .with(ArmorHudSettings.NUMERIC_DURABILITY_POSITION, position)
                            .with(ArmorHudSettings.NUMERIC_DURABILITY_SCALE, size));
                    String where = (backgrounds ? "bg" : "nobg") + "-" + position + "-" + size;
                    check(drawing(), "drawn " + where);
                    checkNumbersPlaced(where, "407,591,5,65");
                    shot("23-" + where);
                }
            }
        }
        // Below at 100 % with backgrounds (the largest lift) at every GUI scale of 1920 × 1080, and left-handed.
        apply(s -> s.with(ArmorHudSettings.NUMERIC_DURABILITY_POSITION, "below")
                .with(ArmorHudSettings.NUMERIC_DURABILITY_SCALE, "100"));
        ctx.getInput().resizeWindow(1920, 1080);
        for (int s : new int[] {1, 2, 3, 4}) {
            scale(s);
            check(drawing(), "1920x1080 gui " + s);
            checkNumbersPlaced("1920x1080 gui " + s, "407,591,5,65");
            shot("24-below-1920x1080-gui" + s);
        }
        ctx.runOnClient(mc -> {
            mc.options.mainHand().set(HumanoidArm.LEFT);
            mc.options.broadcastOptions();
        });
        ctx.waitTicks(10);
        check(drawing(), "left-handed, numbers below");
        check(ctx.computeOnClient(mc -> ArmorHudRenderer.lastOrigin().x() > mc.getWindow().getGuiScaledWidth() / 2),
                "mirrored to the right");
        checkNumbersPlaced("left-handed below", "407,591,5,65");
        shot("25-left-handed-below");
        ctx.runOnClient(mc -> {
            mc.options.mainHand().set(HumanoidArm.RIGHT);
            mc.options.broadcastOptions();
        });
        ctx.waitTicks(10);
        ctx.getInput().resizeWindow(854, 480);
        scale(2);
        // Saved: the choices are in the file.
        String config = config();
        check(config.contains("\"show_slot_backgrounds\": true")
                && config.contains("\"numeric_durability_position\": \"below\"")
                && config.contains("\"numeric_durability_scale\": \"100\""), "saved: " + config);
        settingsPage();
        apply(s -> SettingsSnapshot.defaults(ArmorHudSettings.DESCRIPTOR));
    }

    /**
     * The last strip showed {@code numbers}, at the place its style asks for: at the hotbar's height with numbers above,
     * raised by the style's lift with numbers below, and every number inside the screen.
     */
    private void checkNumbersPlaced(String where, String numbers) {
        String problem = ctx.computeOnClient(mc -> {
            ArmorHudLayout.Origin o = ArmorHudRenderer.lastOrigin();
            ArmorHudLayout.Style style = ArmorHudRenderer.lastStyle();
            int height = mc.getWindow().getGuiScaledHeight();
            if (!ArmorHudRenderer.lastNumbers().equals(numbers)) {
                return "numbers " + ArmorHudRenderer.lastNumbers();
            }
            if (o.y() != height - ArmorHudLayout.HEIGHT - ArmorHudLayout.lift(style)) {
                return "strip at " + o.y() + " in " + height;
            }
            float top = ArmorHudLayout.numberTop(o, style, style.scale());
            float bottom = top + ArmorHudLayout.LINE * style.scale();
            if (top < 0 || bottom > height) {
                return "numbers from " + top + " to " + bottom + " in " + height;
            }
            int boxTop = style.backgrounds() ? o.y() : o.itemY();
            int boxBottom = style.backgrounds() ? o.y() + ArmorHudLayout.HEIGHT : o.itemY() + ArmorHudLayout.ITEM;
            if (style.below() ? top < boxBottom : bottom > boxTop) {
                return "numbers over the pieces: " + top + "-" + bottom + ", box " + boxTop + "-" + boxBottom;
            }
            return null;
        });
        check(problem == null, where + ": " + problem);
    }

    /**
     * The Settings page: position and size are inactive while numbers are off (their values kept), active when on; the
     * comparison draws with exactly the style the HUD uses.
     */
    private void settingsPage() {
        apply(s -> s.with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, false));
        openPage();
        List<Boolean> active = settingButtons();
        check(active.equals(List.of(true, true, false, false)), "position and size inactive while off: " + active);
        shot("26-settings-numbers-off");
        ctx.setScreen(() -> null);
        on(core -> check("below".equals(core.choices().get(ID).settings()
                .getEnum(ArmorHudSettings.NUMERIC_DURABILITY_POSITION)), "position kept while numbers are off"));
        apply(s -> s.with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, true)
                .with(ArmorHudSettings.NUMERIC_DURABILITY_SCALE, "50"));
        openPage();
        active = settingButtons();
        check(active.equals(List.of(true, true, true, true)), "all active while on: " + active);
        ArmorHudLayout.Style expected = new ArmorHudLayout.Style(true, true, true, 0.5f);
        check(expected.equals(ctx.computeOnClient(mc -> ArmorHudRenderer.lastPreviewStyle())),
                "the comparison follows the settings: " + ctx.computeOnClient(mc -> ArmorHudRenderer.lastPreviewStyle()));
        shot("27-settings-comparison-below-50");
        ctx.setScreen(() -> null);
        ctx.waitTicks(2);
    }

    private void openPage() {
        ctx.setScreen(() -> QolWorkspace.open(new TitleScreen(), ID));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(3);
        ctx.getInput().setCursorPos(ctx.computeOnClient(mc -> mc.getWindow().getScreenWidth() * 0.7),
                ctx.computeOnClient(mc -> mc.getWindow().getScreenHeight() * 0.6));
        ctx.getInput().scroll(-10);
        ctx.waitTicks(3);
    }

    private List<Boolean> settingButtons() {
        return ctx.computeOnClient(mc -> {
            List<Boolean> found = new ArrayList<>();
            visit(ClientEra.screen(mc), w -> {
                if (w instanceof CycleButton<?> b) {
                    found.add(b.active);
                }
            });
            return found;
        });
    }

    private static void visit(GuiEventListener listener, Consumer<GuiEventListener> action) {
        action.accept(listener);
        if (listener instanceof ContainerEventHandler container) {
            for (GuiEventListener child : List.copyOf(container.children())) {
                visit(child, action);
            }
        }
    }

    private ArmorHudLayout.Style lastStyle() {
        return ctx.computeOnClient(mc -> ArmorHudRenderer.lastStyle());
    }

    private static String config() {
        try {
            return java.nio.file.Files.readString(
                    FabricLoader.getInstance().getConfigDir().resolve("qol_unified").resolve("config.json"));
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Left-handed: offhand slot and strip on the right; offhand occupied and empty. */
    private void hands() {
        ctx.runOnClient(mc -> {
            mc.options.mainHand().set(HumanoidArm.LEFT);
            mc.options.broadcastOptions();
        });
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> mc.player.getMainArm()) == HumanoidArm.LEFT, "left-handed");
        check(drawing(), "drawn left-handed");
        shot("08-left-handed");
        server.runCommand("item replace entity @a weapon.offhand with torch 16");
        ctx.waitTicks(3);
        shot("09-left-handed-offhand");
        ctx.runOnClient(mc -> {
            mc.options.mainHand().set(HumanoidArm.RIGHT);
            mc.options.broadcastOptions();
        });
        server.runCommand("item replace entity @a weapon.offhand with air");
        ctx.waitTicks(10);
    }

    /** 854 × 480 at scales 1 and 2, 1920 × 1080 at 2 to 4; 854 × 480 at 3 is too narrow (not drawn). */
    private void scales() {
        apply(s -> s.with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, true));
        scale(1);
        check(drawing(), "854x480 gui 1");
        shot("10-854x480-gui1");
        // A width the strip does not fit (less than 422 GUI px): 640 × 480 at scale 2 is 320 wide.
        ctx.getInput().resizeWindow(640, 480);
        scale(2);
        check(ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth()) < 422 && !drawing(),
                "640x480 gui 2: too narrow, not drawn");
        shot("11-640x480-gui2-hidden");
        ctx.getInput().resizeWindow(1920, 1080);
        for (int s : new int[] {2, 3, 4}) {
            scale(s);
            boolean fits = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth()) >= 422;
            check(drawing() == fits, "1920x1080 gui " + s + (fits ? " drawn" : " too narrow"));
            shot("12-1920x1080-gui" + s);
        }
        ctx.getInput().resizeWindow(854, 480);
        scale(2);
        apply(s -> s.with(ArmorHudSettings.SHOW_NUMERIC_DURABILITY, false));
    }

    /** F1, spectator and the feature off: nothing drawn. */
    private void hidden() {
        ctx.runOnClient(EraClient::toggleHud); // F1
        ctx.waitTicks(2);
        check(!drawing(), "F1 hides it");
        ctx.runOnClient(EraClient::toggleHud);
        server.runCommand("gamemode spectator @a");
        ctx.waitTicks(5);
        check(!drawing(), "spectator: no hotbar, no strip");
        server.runCommand("gamemode creative @a");
        ctx.waitTicks(5);
        check(drawing(), "creative: drawn");
        server.runCommand("gamemode survival @a");
        setEnabled(false);
        check(!drawing(), "feature off: vanilla");
        shot("13-disabled");
        setEnabled(true);
        check(drawing(), "on again");
    }

    // ---- Helpers ----

    private void wear(String slot, String item) {
        server.runCommand("item replace entity @a armor." + slot + " with " + item);
        ctx.waitTicks(3);
    }

    private boolean drawing() {
        long before = ctx.computeOnClient(mc -> ArmorHudRenderer.drawn());
        ctx.waitTicks(3);
        return ctx.computeOnClient(mc -> ArmorHudRenderer.drawn()) > before;
    }

    private void scale(int s) {
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(s);
            mc.resizeGui();
        });
        ctx.waitTicks(2);
    }

    private void apply(UnaryOperator<SettingsSnapshot> change) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withSettings(
                change.apply(core.choices().get(ID).settings())))));
        ctx.waitTicks(2);
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        on(core -> check(core.lifecycle().state(ID) == (enabled ? FeatureState.ACTIVE : FeatureState.INACTIVE),
                "state after toggle"));
        ctx.waitTicks(2);
    }

    private void on(Consumer<CoreRuntime> assertion) {
        ctx.runOnClient((Minecraft mc) -> assertion.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        ctx.waitTicks(3);
        ctx.takeScreenshot("armorhud-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }
}
