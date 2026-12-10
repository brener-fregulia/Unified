package unified.qol.dev;

import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.SettingsSnapshot;
import unified.qol.feature.armorhud.ArmorHudRenderer;
import unified.qol.feature.armorhud.ArmorHudSettings;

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
            world.getConnection().waitForChunksRender();
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("time set noon");
            scale(2);
            check(!drawing(), "nothing worn: no strip");
            fullSet();
            missingAndSpecial();
            numbers();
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
        ctx.runOnClient(mc -> mc.gui.hud.toggle()); // F1
        ctx.waitTicks(2);
        check(!drawing(), "F1 hides it");
        ctx.runOnClient(mc -> mc.gui.hud.toggle());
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
