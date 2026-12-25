package unified.settings.forgetest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.forgespi.language.IModInfo;
import unified.client.era.ClientEra;
import unified.qol.search.item.ItemSearchResources;
import unified.settings.api.ExperimentalFeatures;
import unified.settings.config.OpeningBehavior;
import unified.settings.config.WorkspacePreferences;
import unified.settings.registry.ModuleEntry;
import unified.settings.registry.ProviderRegistry;
import unified.settings.ui.SettingsEntry;
import unified.settings.ui.UnifiedSettingsScreen;

/**
 * Automated smoke test of the Unified Client Settings system on Forge (MDA1c; interim adapter since R1), for
 * packaged clients, as the NeoForge test of the same name. There is no Forge counterpart of Fabric's client game-test API, so this
 * client-only test mod drives the game from client ticks. Its constructor registers a synthetic provider explicitly
 * (development only; the production client registers its components the same way, in ClientBootstrap). On the
 * title screen it checks loading, the key mapping, the registered provider and the existing configuration
 * file, then opens Options, presses the Unified Settings button, checks the workspace session and the experimental
 * gate, closes it, opens the workspace with the key from the title screen, writes a report and stops the game.
 * It never opens a world. Report: {@code <game dir>/unified_settings_forge_test-report.txt}, ending in
 * {@code verdict=PASS} or {@code verdict=FAIL}; {@code shutdown=clean} is appended when the game stops normally.
 *
 * <p>The seed configuration (written by the runner before the start) must hold opening_behavior "last_feature",
 * last_module this mod, last_feature "alpha", experimental_features_enabled true and an unknown key x_future_key.
 */
@Mod(SettingsForgeRuntimeTest.MOD_ID)
public final class SettingsForgeRuntimeTest {
    static final String MOD_ID = "unified_settings_forge_test";
    private static final int TIMEOUT_TICKS = 20 * 60;

    private final Map<String, String> report = new LinkedHashMap<>();
    private final List<String> failures = new ArrayList<>();
    private final AtomicInteger listenerCalls = new AtomicInteger();
    private int step;
    private int ticks;
    private int wait;
    private TitleScreen title;
    private long searchGeneration;
    private CompletableFuture<Void> reload;
    private boolean done;

    public SettingsForgeRuntimeTest() {
        report.put("construct.thread", Thread.currentThread().getName());
        // Registration stays open until the workspace first opens, so mod construction order does not matter.
        ProviderRegistry.register(MOD_ID, TestSettingsProvider::new);
        TickEvent.ClientTickEvent.Post.BUS.addListener(this::tick);
        GameShuttingDownEvent.BUS.addListener(event -> append("shutdown=clean"));
    }

    private void tick(TickEvent.ClientTickEvent.Post event) {
        if (done) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (++ticks > TIMEOUT_TICKS) {
            fail("timeout in step " + step);
            finish(mc);
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        try {
            run(mc);
        } catch (Throwable t) {
            fail("step " + step + " threw " + t);
            finish(mc);
        }
    }

    private void run(Minecraft mc) {
        Screen screen = ClientEra.screen(mc);
        switch (step) {
            case 0 -> {
                if (screen instanceof TitleScreen t) {
                    title = t;
                    report.put("tick.thread", Thread.currentThread().getName());
                    loading();
                    keyMapping(mc);
                    configurationRead();
                    providers();
                    ClientEra.open(mc, options(t, mc));
                    next(2);
                }
            }
            case 1 -> {
                optionsButton(screen, "first init");
                screen.resize(screen.width, screen.height); // re-init: the button is replaced, not duplicated
                optionsButton(screen, "after resize");
                // Press it as the keyboard does (Enter on the focused button).
                ((Button) buttons(screen).getFirst()).onPress(key(InputConstants.KEY_RETURN, 0, 0));
                next(2);
            }
            case 2 -> {
                check(screen instanceof UnifiedSettingsScreen, "the Options button opens the workspace");
                UnifiedSettingsScreen workspace = (UnifiedSettingsScreen) screen;
                report.put("workspace.selected", String.valueOf(workspace.navigation().selected()));
                check(TestSettingsProvider.FEATURE.equals(workspace.navigation().selected()),
                        "opening behavior last_feature restores alpha from the existing file");
                check(workspace.workspace(MOD_ID) != null, "test workspace attached");
                report.put("workspace.session", "attach=" + TestSettingsProvider.ATTACHED.get() + " opened="
                        + TestSettingsProvider.OPENED.get() + " panels=" + TestSettingsProvider.PANELS.get());
                check(TestSettingsProvider.ATTACHED.get() == 1, "attached once");
                check(TestSettingsProvider.OPENED.get() >= 1 && TestSettingsProvider.PANELS.get() >= 1,
                        "opened and panel shown");
                experimentalGate();
                workspace.onClose();
                next(2);
            }
            case 3 -> {
                check(screen instanceof OptionsScreen, "closing the workspace returns to Options");
                report.put("workspace.closed", String.valueOf(TestSettingsProvider.CLOSED.get()));
                check(TestSettingsProvider.CLOSED.get() == 1, "workspace told to drop its draft once (cancel)");
                ClientEra.open(mc, title);
                next(2);
            }
            case 4 -> {
                check(screen instanceof TitleScreen, "back on the title screen");
                KeyMapping key = SettingsEntry.getOpenKey();
                InputConstants.Key bound = InputConstants.getKey(key.saveString());
                ScreenEvent.KeyPressed.Post.BUS.post(new ScreenEvent.KeyPressed.Post(screen, key(bound.getValue(), 0, 0)));
                next(2);
            }
            case 5 -> {
                check(screen instanceof UnifiedSettingsScreen, "the key opens the workspace from the title screen");
                screen.onClose();
                next(2);
            }
            case 6 -> {
                check(screen instanceof TitleScreen, "Escape returns to the title screen");
                report.put("world.loaded", String.valueOf(mc.level != null));
                check(mc.level == null, "no world opened");
                searchGeneration = ItemSearchResources.generation();
                reload = mc.reloadResourcePacks();
                next(2);
            }
            case 7 -> {
                if (reload.isDone()) {
                    // Forge collects reload listeners before the components start; the adapter must still reach them.
                    check(ItemSearchResources.generation() > searchGeneration, "a resource reload reaches the client");
                    finish(mc);
                }
            }
            default -> throw new IllegalStateException("step " + step);
        }
    }

    /** Vanilla's options screen; before 26.3 its constructor also says whether a world is open. */
    private static OptionsScreen options(net.minecraft.client.gui.screens.Screen parent, Minecraft mc) {
        try {
            var constructor = OptionsScreen.class.getConstructors()[0];
            return (OptionsScreen) (constructor.getParameterCount() == 2 ? constructor.newInstance(parent, mc.options)
                    : constructor.newInstance(parent, mc.options, false));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A key press without modifiers; since 26.4 the event also says whether it is a repeat. */
    private static KeyEvent key(int key, int scancode, int modifiers) {
        try {
            var constructor = KeyEvent.class.getConstructors()[0];
            return (KeyEvent) (constructor.getParameterCount() == 3 ? constructor.newInstance(key, scancode, modifiers)
                    : constructor.newInstance(key, scancode, modifiers, false));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private void next(int waitTicks) {
        step++;
        wait = waitTicks;
    }

    private void loading() {
        IModInfo client = ModList.getModContainerById("unified_client").orElseThrow().getModInfo();
        String expected = System.getProperty("unified_client.test.version", "?");
        report.put("client.version", client.getVersion().toString());
        report.put("client.file", client.getOwningFile().getFile().getFileName());
        check(client.getVersion().toString().equals(expected), "client version " + expected);
        long copies = ModList.getMods().stream().filter(m -> m.getModId().equals("unified_client")).count();
        check(copies == 1, "one unified_client, found " + copies);
        for (String legacy : List.of("qol_unified", "unified_optimizations", "unified_settings")) {
            check(!ModList.isLoaded(legacy), "no legacy " + legacy);
        }
        // R2.4: the client needs no Kotlin runtime. Kotlin for Forge may still be installed for another mod
        // (coexistence); the packaged script checks the reported values against the scenario.
        List<String> clientDependencies = client.getDependencies().stream().map(d -> d.getModId()).toList();
        report.put("client.dependencies", String.join(",", clientDependencies));
        check(!clientDependencies.contains("kotlinforforge"), "unified_client does not depend on Kotlin for Forge");
        report.put("kff.loaded", String.valueOf(ModList.isLoaded("kotlinforforge")));
        report.put("kotlin.present", String.valueOf(classPresent("kotlin.Unit")));
        report.put("settings.module", String.valueOf(SettingsEntry.class.getModule().getName()));
        report.put("settings.classloader", SettingsEntry.class.getClassLoader().getName());
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, SettingsForgeRuntimeTest.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private void keyMapping(Minecraft mc) {
        KeyMapping[] keys = mc.options.keyMappings;
        long count = Arrays.stream(keys).filter(k -> k.getName().equals(SettingsEntry.KEY_OPEN)).count();
        check(count == 1, "one " + SettingsEntry.KEY_OPEN + ", found " + count);
        KeyMapping open = SettingsEntry.getOpenKey();
        check(open != null && open.getDefaultKey().getValue() == InputConstants.KEY_U, "default physical U");
        report.put("key.open", open == null ? "<none>" : open.saveString());
    }

    private void configurationRead() {
        WorkspacePreferences prefs = WorkspacePreferences.shared();
        report.put("config.status", prefs.getStatus().name());
        report.put("config.opening_behavior", prefs.getOpeningBehavior().id());
        report.put("config.last", prefs.getLastModule() + "/" + prefs.getLastFeature());
        report.put("config.experimental", String.valueOf(prefs.isExperimentalFeaturesEnabled()));
        check(prefs.getStatus() == WorkspacePreferences.LoadStatus.LOADED, "existing config.json loaded");
        check(prefs.getOpeningBehavior() == OpeningBehavior.LAST_FEATURE, "explicit opening behavior kept");
        check(MOD_ID.equals(prefs.getLastModule()) && TestSettingsProvider.FEATURE.equals(prefs.getLastFeature()),
                "remembered feature kept");
        check(ExperimentalFeatures.enabled(), "experimental gate read as enabled");
    }

    private void providers() {
        List<String> ids = ProviderRegistry.modules().stream().map(ModuleEntry::modId).toList();
        report.put("providers", String.join(",", ids));
        check(ids.size() == 4 && ids.containsAll(List.of(MOD_ID, "qol_unified", "unified_optimizations", "unified_server")),
                "the client's three components and the provider registered here, each once");
        check(ProviderRegistry.modules().stream().allMatch(ModuleEntry::available), "no failed provider");
    }

    private List<AbstractWidget> buttons(Screen screen) {
        return screen.children().stream().filter(SettingsEntry::isOptionsButton).map(AbstractWidget.class::cast)
                .toList();
    }

    private void optionsButton(Screen screen, String when) {
        check(screen instanceof OptionsScreen, "Options screen (" + when + ")");
        List<AbstractWidget> ours = buttons(screen);
        check(ours.size() == 1, "one Options button " + when + ", found " + ours.size());
        if (ours.size() != 1) {
            throw new IllegalStateException("no single Options button");
        }
        AbstractWidget button = ours.getFirst();
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget other && other != button) {
                boolean overlap = button.getX() < other.getRight() && other.getX() < button.getRight()
                        && button.getY() < other.getBottom() && other.getY() < button.getBottom();
                check(!overlap, "button overlaps " + other.getMessage().getString() + " " + when);
            }
        }
        check(button.getX() >= 0 && button.getRight() <= screen.width && button.getY() >= 0
                && button.getBottom() <= screen.height, "button inside the screen " + when);
        report.put("options.button." + when.replace(' ', '_'), button.getX() + "," + button.getY() + " "
                + button.getWidth() + "x" + button.getHeight() + " in " + screen.width + "x" + screen.height);
    }

    /** Turns the gate off and on through the API: listeners run, the file keeps every other value and unknown key. */
    private void experimentalGate() {
        ExperimentalFeatures.addListener(listenerCalls::incrementAndGet);
        try {
            ExperimentalFeatures.setEnabled(false);
            check(!ExperimentalFeatures.enabled(), "gate off");
            JsonObject off = config();
            check(!off.get("experimental_features_enabled").getAsBoolean(), "gate off written");
            check("kept".equals(off.get("x_future_key").getAsString()), "unknown key kept on write");
            check("last_feature".equals(off.get("opening_behavior").getAsString()), "opening behavior kept on write");
            ExperimentalFeatures.setEnabled(true);
            check(ExperimentalFeatures.enabled() && config().get("experimental_features_enabled").getAsBoolean(),
                    "gate back on");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        report.put("experimental.listener_calls", String.valueOf(listenerCalls.get()));
        check(listenerCalls.get() == 2, "listener ran for each change");
        report.put("config.after_write", config().toString());
    }

    private static JsonObject config() {
        try {
            Path file = FMLPaths.CONFIGDIR.get().resolve("unified_settings").resolve("config.json");
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void check(boolean condition, String message) {
        if (!condition) {
            fail(message);
        }
    }

    private void fail(String message) {
        failures.add(message);
    }

    private void finish(Minecraft mc) {
        done = true;
        report.put("failures", failures.isEmpty() ? "<none>" : String.join(" | ", failures));
        report.put("verdict", failures.isEmpty() ? "PASS" : "FAIL");
        StringBuilder text = new StringBuilder();
        report.forEach((k, v) -> text.append(k).append('=').append(v).append('\n'));
        try {
            Files.writeString(reportFile(), text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        mc.stop();
    }

    private static void append(String line) {
        try {
            Files.writeString(reportFile(), line + "\n", StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path reportFile() {
        return FMLPaths.GAMEDIR.get().resolve(MOD_ID + "-report.txt");
    }
}
