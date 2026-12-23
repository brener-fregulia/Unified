package unified.qol.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.SettingsSnapshot;
import unified.qol.feature.effecthud.EffectHudRenderer;
import unified.qol.feature.effecthud.EffectHudRenderer.Drawn;
import unified.qol.feature.effecthud.EffectHudSettings;
import unified.qol.ui.screen.QolWorkspace;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.test.era.TestEra;

/**
 * Development-only client game test for Effect HUD (effect-hud-v1.md §9). A disposable singleplayer world in
 * {@code build/run-gametest-effecthud}; only harmless effects (high amplifiers of Luck, Bad Luck, Haste, Night Vision
 * and similar never endanger the player or the world). Checks what each panel drew ({@link EffectHudRenderer#drawn()})
 * and the tracked baselines; screenshots are saved for visual review.
 */
final class EffectHudGameTest {
    private static final String ID = EffectHudSettings.ID;

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    EffectHudGameTest(ClientGameTestContext ctx) {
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
            expirationWarning();
            several();
            levels();
            progressAndRefresh();
            hiddenTakesOver();
            infinite();
            hiddenIcons();
            settings();
            guiScales();
            disabled();
            settingsPage();
        }
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> EffectHudRenderer.tracked()) == 0, "leaving the world forgets durations");
    }

    private void expirationWarning() {
        give("haste 60 2");
        give("luck infinite 0");
        give("speed 4 1");
        give("weakness 3 0");
        Map<Object, Drawn> d = drawn();
        check(!d.get(MobEffects.HASTE).warning() && !d.get(MobEffects.LUCK).warning(),
                "long and infinite effects have no outline");
        check(d.get(MobEffects.SPEED).warning() && d.get(MobEffects.WEAKNESS).warning(),
                "short beneficial and harmful effects warn independently");
        check(label(d, MobEffects.SPEED).equals("II") && d.get(MobEffects.SPEED).lit() > 0,
                "warning preserves the level and duration bar");
        shot("eh2-warning");
        apply(s -> s.with(EffectHudSettings.EXPIRATION_WARNING, false));
        d = drawn();
        check(!d.get(MobEffects.SPEED).warning() && !d.get(MobEffects.WEAKNESS).warning(), "warning off");
        shot("eh2-disabled");
        apply(s -> s.with(EffectHudSettings.EXPIRATION_WARNING, true));
        give("speed 30 1");
        d = drawn();
        check(!d.get(MobEffects.SPEED).warning() && d.get(MobEffects.WEAKNESS).warning(),
                "renewal stops only the renewed effect's warning");
        shot("eh2-renewed");
        ctx.waitFor(mc -> !mc.player.hasEffect(MobEffects.WEAKNESS), 100);
        check(!drawn().containsKey(MobEffects.WEAKNESS), "expired panel disappears");
        shot("eh2-normal");
        give("unluck 4 0");
        check(drawn().get(MobEffects.UNLUCK).warning(), "warning before explicit removal");
        server.runCommand("effect clear @a unluck");
        ctx.waitTicks(3);
        check(!drawn().containsKey(MobEffects.UNLUCK), "cleared panel disappears");
        clear();
    }

    /** Several effects, beneficial and harmful, at levels I to III. */
    private void several() {
        give("speed 120 0");
        give("strength 120 1");
        give("haste 120 2");
        give("weakness 120 0");
        give("mining_fatigue 120 1");
        Map<Object, Drawn> d = drawn();
        check(label(d, MobEffects.SPEED).equals("I"), "level I");
        check(label(d, MobEffects.STRENGTH).equals("II"), "level II");
        check(label(d, MobEffects.HASTE).equals("III"), "level III");
        check(label(d, MobEffects.WEAKNESS).equals("I") && label(d, MobEffects.MINING_FATIGUE).equals("II"),
                "harmful effects decorated");
        check(d.get(MobEffects.SPEED).lit() == 18, "a fresh effect's bar is full");
        shot("01-several-effects");
        clear();
    }

    /** High levels: up to amplifier 255 (CCLVI), which must fit. */
    private void levels() {
        give("luck 60 255");
        give("unluck 60 254");
        give("haste 60 99");
        give("night_vision 60 49");
        give("speed 60 9");
        give("slowness 60 3");
        Map<Object, Drawn> d = drawn();
        check(label(d, MobEffects.LUCK).equals("CCLVI"), "amplifier 255 is CCLVI");
        check(label(d, MobEffects.UNLUCK).equals("CCLV"), "amplifier 254 is CCLV");
        check(label(d, MobEffects.HASTE).equals("C") && label(d, MobEffects.NIGHT_VISION).equals("L")
                && label(d, MobEffects.SPEED).equals("X") && label(d, MobEffects.SLOWNESS).equals("IV"),
                "C, L, X, IV");
        shot("02-high-levels-roman");
        apply(s -> s.with(EffectHudSettings.USE_ROMAN_NUMERALS, false));
        d = drawn();
        check(label(d, MobEffects.LUCK).equals("256") && label(d, MobEffects.UNLUCK).equals("255")
                && label(d, MobEffects.SLOWNESS).equals("4"), "Arabic numerals switch at once");
        shot("03-high-levels-arabic");
        apply(s -> s.with(EffectHudSettings.USE_ROMAN_NUMERALS, true));
        clear();
    }

    /** The bar decreases with ticks; a refresh or extension restarts it; an amplifier replacement too. */
    private void progressAndRefresh() {
        give("speed 10 0"); // 200 ticks
        ctx.waitTicks(2);
        check(baseline(MobEffects.SPEED) >= 195, "baseline is the applied duration");
        ctx.waitTicks(100);
        Map<Object, Drawn> d = drawn();
        int lit = d.get(MobEffects.SPEED).lit();
        check(lit >= 8 && lit <= 11, "about half remains after 100 of 200 ticks: " + lit);
        check(baseline(MobEffects.SPEED) >= 195, "ordinary decrements keep the baseline");
        shot("04-partially-elapsed");
        give("speed 30 0"); // refresh and extension: 600 ticks
        check(baseline(MobEffects.SPEED) >= 595, "refresh resets the baseline");
        check(drawn().get(MobEffects.SPEED).lit() == 18, "refreshed bar is full");
        ctx.waitTicks(60);
        give("speed 5 2"); // stronger, shorter: replaces the level and the duration
        d = drawn();
        check(label(d, MobEffects.SPEED).equals("III"), "replacement shows the new level");
        check(baseline(MobEffects.SPEED) <= 100 && d.get(MobEffects.SPEED).lit() == 18,
                "replacement restarts the bar at the new duration");
        server.runCommand("effect clear @a speed");
        ctx.waitTicks(3);
        check(baseline(MobEffects.SPEED) == 0, "removal forgets the effect");
        check(!drawn().containsKey(MobEffects.SPEED), "removed effects are not drawn");
        clear();
    }

    /** A stronger short effect over a longer weak one: when it ends, the weak one comes back with its remainder. */
    private void hiddenTakesOver() {
        give("strength 30 0");
        ctx.waitTicks(20);
        give("strength 2 2"); // 40 ticks; the level I instance waits hidden
        check(label(drawn(), MobEffects.STRENGTH).equals("III"), "the stronger instance shows");
        ctx.waitTicks(50);
        Map<Object, Drawn> d = drawn();
        check(label(d, MobEffects.STRENGTH).equals("I"), "the hidden instance takes over");
        check(d.get(MobEffects.STRENGTH).lit() == 18, "with a new baseline: its remaining duration");
        int duration = ctx.computeOnClient(mc -> mc.player.getEffect(MobEffects.STRENGTH).getDuration());
        check(Math.abs(baseline(MobEffects.STRENGTH) - duration) <= 30, "baseline near the remainder");
        clear();
    }

    /** Infinite effects: a full dashed bar, never a countdown. */
    private void infinite() {
        give("night_vision infinite 0");
        give("speed 60 1");
        ctx.waitTicks(40);
        Map<Object, Drawn> d = drawn();
        check(d.get(MobEffects.NIGHT_VISION).lit() == -1, "infinite effects get the infinite bar");
        check(baseline(MobEffects.NIGHT_VISION) == MobEffectInstance.INFINITE_DURATION, "no finite baseline");
        shot("05-infinite");
        clear();
    }

    /** Hidden icons stay hidden: vanilla skips them, so Effect HUD never sees them. */
    private void hiddenIcons() {
        give("speed 60 0");
        server.runCommand("effect give @a haste 60 1 true"); // hideParticles: no icon either
        ctx.waitTicks(3);
        Map<Object, Drawn> d = drawn();
        check(d.containsKey(MobEffects.SPEED), "visible icon decorated");
        check(!d.containsKey(MobEffects.HASTE), "hidden icon never decorated");
        clear();
    }

    /** Each option independently; the format is kept while the level is hidden. */
    private void settings() {
        give("speed 60 2");
        give("weakness 60 0");
        ctx.waitTicks(30);
        apply(s -> s.with(EffectHudSettings.SHOW_DURATION_BAR, false));
        Map<Object, Drawn> d = drawn();
        check(d.get(MobEffects.SPEED).lit() == -2 && label(d, MobEffects.SPEED).equals("III"), "bar off only");
        shot("06-bar-off");
        apply(s -> s.with(EffectHudSettings.SHOW_DURATION_BAR, true).with(EffectHudSettings.SHOW_EFFECT_LEVEL,
                false).with(EffectHudSettings.USE_ROMAN_NUMERALS, false));
        d = drawn();
        check(d.get(MobEffects.SPEED).label() == null && d.get(MobEffects.SPEED).lit() > 0,
                "level hidden whatever the format, bar kept");
        shot("07-level-off");
        apply(s -> s.with(EffectHudSettings.SHOW_EFFECT_LEVEL, true));
        check(label(drawn(), MobEffects.SPEED).equals("3"), "the chosen format is kept on re-enable");
        apply(s -> s.with(EffectHudSettings.USE_ROMAN_NUMERALS, true));
        apply(s -> s.with(EffectHudSettings.SHOW_DURATION_BAR, false).with(EffectHudSettings.SHOW_EFFECT_LEVEL,
                false));
        d = drawn();
        check(d.get(MobEffects.SPEED).lit() == -2 && d.get(MobEffects.SPEED).label() == null, "both off");
        shot("08-both-off-vanilla");
        apply(s -> SettingsSnapshot.defaults(EffectHudSettings.DESCRIPTOR));
        clear();
    }

    private void guiScales() {
        give("luck 60 255");
        give("speed 60 3");
        give("unluck 60 254");
        give("night_vision infinite 0");
        ctx.waitTicks(40);
        for (int scale : new int[] {1, 2, 3, 4, 0}) {
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(scale);
                mc.resizeGui();
            });
            check(label(drawn(), MobEffects.LUCK).equals("CCLVI"), "drawn at GUI scale " + scale);
            shot("09-gui-scale-" + (scale == 0 ? "auto" : scale));
        }
        apply(s -> s.with(EffectHudSettings.USE_ROMAN_NUMERALS, false));
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(4);
            mc.resizeGui();
        });
        shot("10-gui-scale-4-arabic");
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(0);
            mc.resizeGui();
        });
        apply(s -> s.with(EffectHudSettings.USE_ROMAN_NUMERALS, true));
    }

    /** Disabled: vanilla rendering only, durations forgotten; re-enabled: the first observation is the baseline. */
    private void disabled() {
        setEnabled(false);
        check(ctx.computeOnClient(mc -> EffectHudRenderer.tracked()) == 0, "disabling forgets durations");
        ctx.runOnClient(mc -> EffectHudRenderer.resetDrawn());
        long before = ctx.computeOnClient(mc -> EffectHudRenderer.decorated());
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> EffectHudRenderer.decorated()) == before, "disabled draws nothing");
        shot("11-disabled-vanilla");
        setEnabled(true);
        check(baseline(MobEffects.SPEED) > 0 && drawn().get(MobEffects.SPEED).lit() == 18,
                "re-enabled: the first observation is the new baseline");
        clear();
    }

    /** The feature's Settings page; "Use Roman numerals" is inactive while "Show effect level" is off. */
    private void settingsPage() {
        ctx.setScreen(() -> QolWorkspace.open(new TitleScreen(), ID));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(3);
        List<Boolean> active = settingButtons();
        check(active.equals(List.of(true, true, true, true)), "four active controls: " + active);
        translation("Expiration warning", "Highlights effects with less than 5 seconds remaining.");
        scrollPanel(-3);
        shot("eh2-preview");
        scrollPanel(-20);
        shot("12-settings-page");
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            mc.options.languageCode = "pt_br";
            mc.getLanguageManager().setSelected("pt_br");
        });
        var reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        reload.join();
        translation("Aviso de expiração", "Destaca efeitos com menos de 5 segundos restantes.");
        apply(s -> s.with(EffectHudSettings.SHOW_EFFECT_LEVEL, false));
        ctx.setScreen(() -> QolWorkspace.open(new TitleScreen(), ID));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(3);
        active = settingButtons();
        check(active.equals(List.of(true, true, false, true)), "format inactive while the level is hidden: " + active);
        scrollPanel(-20);
        shot("13-settings-format-inactive");
        ctx.setScreen(() -> null);
        apply(s -> SettingsSnapshot.defaults(EffectHudSettings.DESCRIPTOR));
    }

    private void translation(String label, String description) {
        ctx.runOnClient(mc -> {
            String key = "qol_unified.feature.effect_hud.setting.expiration_warning";
            check(I18n.get(key).equals(label) && I18n.get(key + ".description").equals(description),
                    "localized warning control: " + label);
        });
    }

    // ---- Helpers ----

    /** Scrolls the feature panel down with the wheel, as a player would, to show the setting controls. */
    private void scrollPanel(int amount) {
        ctx.getInput().setCursorPos(ctx.computeOnClient(mc -> mc.getWindow().getScreenWidth() * 0.7),
                ctx.computeOnClient(mc -> mc.getWindow().getScreenHeight() * 0.6));
        ctx.getInput().scroll(amount);
        ctx.waitTicks(2);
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

    private void give(String args) {
        server.runCommand("effect give @a " + args);
        ctx.waitTicks(3);
    }

    private void clear() {
        server.runCommand("effect clear @a");
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> EffectHudRenderer.tracked()) == 0, "clearing forgets every effect");
    }

    /** What each panel drew over the next few frames. */
    private Map<Object, Drawn> drawn() {
        ctx.runOnClient(mc -> EffectHudRenderer.resetDrawn());
        ctx.waitTicks(3);
        return ctx.computeOnClient(mc -> EffectHudRenderer.drawn());
    }

    private static String label(Map<Object, Drawn> drawn, Holder<MobEffect> effect) {
        Drawn d = drawn.get(effect);
        check(d != null, "panel drawn for " + effect.getRegisteredName());
        return String.valueOf(d.label());
    }

    private int baseline(Holder<MobEffect> effect) {
        return ctx.computeOnClient(mc -> EffectHudRenderer.baseline(effect));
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
        ctx.takeScreenshot("effecthud-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }
}
