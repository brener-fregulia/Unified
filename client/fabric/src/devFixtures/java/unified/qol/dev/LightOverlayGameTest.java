package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.era.EraClient;
import unified.qol.feature.lightoverlay.LightOverlayHooks;
import unified.qol.feature.lightoverlay.LightOverlaySettings;
import unified.test.era.TestEra;

/**
 * Development-only client game test for the Light Overlay (light-overlay-v1.md §8), in a disposable singleplayer world.
 * A closed stone room holds the fixtures; every shown number is compared with the server's own light.
 */
final class LightOverlayGameTest {
    private static final String ID = LightOverlaySettings.ID;
    /** The room's inside is x and z 1 to 19, spaces y 101 to 105. */
    private static final int Y = 101;

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    LightOverlayGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        check(ctx.computeOnClient(mc -> LightOverlayHooks.key().isUnbound()), "the shortcut starts unbound");
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode creative @a");
            server.runCommand(TestEra.gameRule("advance_time", false));
            server.runCommand("time set noon");
            server.runCommand("difficulty peaceful");
            room();
            ctx.waitTicks(20);
            check(labels() == 0, "hidden until the shortcut is pressed");
            bindAndToggle();
            exactBlockLight();
            surfaces();
            sourceRemoved();
            skyBoundary();
            settings();
            hiddenHud();
            fastMovement();
            otherDimension();
            featureOff();
        }
        ctx.waitTicks(5);
        check(labels() == 0 && cached() == 0, "nothing is kept after leaving the world");
    }

    private void room() {
        server.runCommand("fill 0 100 0 20 106 20 stone hollow"); // the floor first, or the player falls past it
        server.runCommand("tp @a 10.5 101 10.5 180 60");
        ctx.waitTicks(20);
        server.runCommand("setblock 10 101 4 torch");
        server.runCommand("setblock 5 101 5 smooth_stone_slab");
        server.runCommand("setblock 6 101 5 smooth_stone_slab[type=top]");
        server.runCommand("setblock 7 101 5 glass");
        server.runCommand("setblock 8 101 5 oak_leaves[persistent=true]");
        server.runCommand("setblock 13 101 5 white_carpet");
        server.runCommand("setblock 14 101 5 snow");
        server.runCommand("setblock 15 101 5 oak_fence");
        // A pool two deep, closed by stone.
        server.runCommand("fill 3 101 12 7 102 16 stone hollow");
        server.runCommand("fill 4 101 13 6 102 15 water");
        ctx.waitTicks(20);
    }

    private void bindAndToggle() {
        ctx.runOnClient(mc -> {
            LightOverlayHooks.key().setKey(ClientEra.KEYBOARD.getOrCreate(InputConstants.KEY_F9));
            KeyMapping.resetMapping();
        });
        toggle();
        check(ctx.computeOnClient(mc -> LightOverlayHooks.visible()), "the shortcut shows the numbers");
        check(labels() > 200, "numbers around the player: " + labels());
        drawn("01-block-light", true, false, false);
    }

    /** A torch gives 14 in its own space and one less per block along the floor; two known spaces, then all of them. */
    private void exactBlockLight() {
        expect(10, Y, 4, 14, 0, 16);
        expect(10, Y, 6, 12, 0, 16);
        expect(12, Y, 6, 10, 0, 16);
        expect(10, Y, 10, 8, 0, 16);
        compareWithServer("torch");
    }

    private void surfaces() {
        expect(5, Y + 1, 5, null, 0, 8); // above a bottom slab, drawn on the slab
        expect(6, Y + 1, 5, null, 0, 16);
        expect(7, Y + 1, 5, null, 0, 16);
        expect(8, Y + 1, 5, null, 0, 16);
        expect(13, Y + 1, 5, null, 0, 1); // on a carpet
        expect(14, Y, 5, null, 0, 18); // inside one snow layer, drawn on top of it
        expect(15, Y + 1, 5, null, 0, 16); // a fence is taller than a block: drawn at the block's top
        check(reading(5, Y, 5) == null, "a slab's own space has collision: no number");
        check(reading(5, Y, 14) != null, "the floor of the pool has a number");
        check(reading(5, Y + 1, 14) == null, "the water surface has none");
        server.runCommand("tp @a 9.5 101 8.5 180 50");
        ctx.waitTicks(10);
        drawn("02-surfaces", true, false, false);
        // Occlusion: a wall right in front of the player hides every number behind it.
        server.runCommand("tp @a 9.5 101 8.5 180 0");
        ctx.waitTicks(10);
        drawn("02b-before-the-wall", true, false, false);
        server.runCommand("fill 1 101 7 19 105 7 stone");
        ctx.waitTicks(10);
        drawn("02c-behind-the-wall", false, false, false);
        server.runCommand("fill 1 101 7 19 105 7 air");
        server.runCommand("tp @a 9.5 101 8.5 180 50");
        ctx.waitTicks(10);
    }

    private void sourceRemoved() {
        server.runCommand("setblock 10 101 4 air");
        ctx.waitTicks(10);
        expect(10, Y, 4, 0, 0, 16);
        expect(10, Y, 6, 0, 0, 16);
        compareWithServer("dark");
        server.runCommand("setblock 10 101 4 glowstone");
        ctx.waitTicks(10);
        expect(10, Y, 6, 13, 0, 16);
        expect(10, Y + 1, 4, 14, 0, 16); // on top of the glowstone
        check(reading(10, Y, 4) == null, "a solid block's own space has no number");
        compareWithServer("glowstone");
        server.runCommand("setblock 10 101 4 air");
        ctx.waitTicks(10);
    }

    /** One missing ceiling block: 15 straight below, one less per block to the side; with both numbers shown. */
    private void skyBoundary() {
        apply(s -> s.with(LightOverlaySettings.SKY, true));
        server.runCommand("setblock 12 106 9 air");
        ctx.waitTicks(15);
        expect(12, Y, 9, 0, 15, 16);
        expect(12, Y, 8, 0, 14, 16);
        expect(14, Y, 9, 0, 13, 16);
        compareWithServer("sky boundary");
        drawn("03-block-and-sky", true, true, false);
        apply(s -> s.with(LightOverlaySettings.BLOCK, false));
        ctx.waitTicks(3);
        drawn("04-sky-only", false, true, false);
        apply(s -> s.with(LightOverlaySettings.SKY, false));
        ctx.waitTicks(3);
        check(labels() == 0, "both numbers off: nothing drawn");
        apply(s -> s.with(LightOverlaySettings.BLOCK, true));
        ctx.waitTicks(10);
        int[] dark = reading(3, Y, 9);
        check(dark != null && dark[3] == 1, "a dark stone floor may allow spawning");
        check(reading(7, Y + 1, 5)[3] == 0, "glass never does");
        check(reading(5, Y, 14)[3] == 0, "neither does a space full of water");
        apply(s -> s.with(LightOverlaySettings.HINT, true));
        ctx.waitTicks(3);
        drawn("05-spawn-surface-hint", true, false, true);
        apply(s -> s.with(LightOverlaySettings.HINT, false));
    }

    private void settings() {
        int before = labels();
        apply(s -> s.with(LightOverlaySettings.HORIZONTAL, 4));
        ctx.waitTicks(5);
        int near = labels();
        check(near > 0 && near < before / 3, "a smaller range shows fewer numbers: " + before + " to " + near);
        check(reading(10, Y, 1) == null, "nothing beyond the range");
        apply(s -> s.with(LightOverlaySettings.HORIZONTAL, LightOverlaySettings.MAX_HORIZONTAL)
                .with(LightOverlaySettings.VERTICAL, LightOverlaySettings.MAX_VERTICAL));
        ctx.waitTicks(60);
        check(labels() <= 4096 && cached() <= 75, "bounded at the largest range: " + labels() + ", " + cached());
        apply(s -> s.with(LightOverlaySettings.HORIZONTAL, 12).with(LightOverlaySettings.VERTICAL, 6));
        ctx.waitTicks(10);
    }

    private void hiddenHud() {
        ctx.runOnClient(EraClient::toggleHud);
        ctx.waitTicks(3);
        drawn("06-f1", false, false, false);
        ctx.runOnClient(EraClient::toggleHud);
        toggle();
        check(labels() == 0 && cached() == 0, "the shortcut hides and forgets them");
        toggle();
        ctx.waitTicks(10);
        check(labels() > 0, "and shows them again");
    }

    private void fastMovement() {
        for (int i = 1; i <= 12; i++) {
            server.runCommand("tp @a " + i * 150 + ".5 120 0.5");
            ctx.waitTicks(2);
            check(cached() <= 48, "the cache stays bounded while moving: " + cached());
        }
        check(reading(10, Y, 10) == null, "the room is gone");
        server.runCommand("tp @a 10.5 101 10.5 180 60");
        ctx.waitTicks(60);
        compareWithServer("after moving away and back");
    }

    private void otherDimension() {
        server.runCommand("execute in minecraft:the_nether run forceload add 0 0 15 15");
        ctx.waitTicks(40);
        server.runCommand("execute in minecraft:the_nether run fill 6 100 6 14 104 14 blackstone hollow");
        server.runCommand("execute in minecraft:the_nether run tp @a 10.5 101 10.5 180 60");
        ctx.waitTicks(60);
        // After arriving: a light change in the tick that sends the chunk can leave vanilla's own client light wrong.
        server.runCommand("execute in minecraft:the_nether run setblock 10 101 8 soul_torch");
        ctx.waitTicks(10);
        expect(10, Y, 8, 10, 0, 16);
        expect(10, Y, 10, 8, 0, 16);
        compareWithServer("the Nether");
        server.runCommand("execute in minecraft:overworld run tp @a 10.5 101 10.5 180 60");
        ctx.waitTicks(60);
        expect(10, Y, 8, 0, null, 16);
        compareWithServer("back in the Overworld");
    }

    private void featureOff() {
        setEnabled(false);
        ctx.waitTicks(3);
        check(labels() == 0 && cached() == 0, "feature off: nothing drawn or kept");
        toggle();
        check(labels() == 0, "the shortcut does nothing while the feature is off");
        setEnabled(true);
        ctx.waitTicks(10);
        check(labels() > 0, "LIVE: back at once");
    }

    // ---- helpers ----

    private void toggle() {
        ctx.getInput().pressKey(LightOverlayHooks.key());
        ctx.waitTicks(20);
    }

    private int labels() {
        return ctx.computeOnClient(mc -> LightOverlayHooks.labels());
    }

    private int cached() {
        return ctx.computeOnClient(mc -> LightOverlayHooks.cachedSections());
    }

    private int[] reading(int x, int y, int z) {
        return ctx.computeOnClient(mc -> LightOverlayHooks.reading(new BlockPos(x, y, z)));
    }

    private void expect(int x, int y, int z, Integer block, Integer sky, int height) {
        int[] reading = reading(x, y, z);
        check(reading != null && (block == null || reading[0] == block) && (sky == null || reading[1] == sky)
                && reading[2] == height, "at " + x + " " + y + " " + z + " expected " + block + ", " + sky + ", " + height
                + "/16, got " + Arrays.toString(reading));
    }

    /** Every number in the room equals the server's light at the same space. */
    private void compareWithServer(String where) {
        List<int[]> shown = ctx.computeOnClient(mc -> {
            List<int[]> out = new ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(1, Y, 1, 19, Y + 4, 19)) {
                int[] reading = LightOverlayHooks.reading(pos);
                if (reading != null) {
                    out.add(new int[] {pos.getX(), pos.getY(), pos.getZ(), reading[0], reading[1]});
                }
            }
            return out;
        });
        check(shown.size() > 40, where + ": numbers to compare: " + shown.size());
        String difference = server.computeOnServer(s -> {
            ServerLevel level = (ServerLevel) s.getPlayerList().getPlayers().getFirst().level();
            for (int[] n : shown) {
                BlockPos pos = new BlockPos(n[0], n[1], n[2]);
                int block = level.getBrightness(LightLayer.BLOCK, pos);
                int sky = level.getBrightness(LightLayer.SKY, pos);
                if (block != n[3] || sky != n[4]) {
                    return pos + ": shown " + n[3] + "/" + n[4] + ", server " + block + "/" + sky;
                }
            }
            return "";
        });
        check(difference.isEmpty(), where + ": " + difference);
    }

    private void apply(UnaryOperator<SettingsSnapshot> change) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withSettings(
                change.apply(core.choices().get(ID).settings())))));
        ctx.waitTicks(2);
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        ctx.waitTicks(3);
    }

    private void on(Consumer<CoreRuntime> assertion) {
        ctx.runOnClient(mc -> assertion.accept(QolUnifiedClient.core()));
    }

    /**
     * Saves the game loop's last real frame and returns how many pixels show {block, sky, hint} colors. The game test
     * API's own screenshot renders outside the game loop, where vanilla collects no gizmos, so it never shows any.
     */
    private int[] shot(String name) {
        ctx.waitTicks(2);
        AtomicReference<int[]> counted = new AtomicReference<>();
        ctx.runOnClient(mc -> Screenshot.takeScreenshot(TestEra.renderTarget(mc), image -> {
            try (image) {
                Path folder = FabricLoader.getInstance().getGameDir().resolve("screenshots");
                Files.createDirectories(folder);
                image.writeToFile(folder.resolve("lightoverlay-" + name + ".png"));
                int[] counts = new int[3];
                for (int pixel : image.getPixels()) {
                    counts[0] += near(pixel, 0xFFE08A);
                    counts[1] += near(pixel, 0x8AD0FF);
                    counts[2] += near(pixel, 0xE05CFF);
                }
                counted.set(counts);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }));
        ctx.waitFor(mc -> counted.get() != null);
        return counted.get();
    }

    private static int near(int argb, int rgb) {
        return Math.abs((argb >> 16 & 255) - (rgb >> 16)) <= 4 && Math.abs((argb >> 8 & 255) - (rgb >> 8 & 255)) <= 4
                && Math.abs((argb & 255) - (rgb & 255)) <= 4 ? 1 : 0;
    }

    private void drawn(String name, boolean block, boolean sky, boolean hint) {
        int[] pixels = shot(name);
        check(pixels[0] > 100 == block && pixels[1] > 100 == sky && pixels[2] > 100 == hint,
                name + ": block, sky and hint pixels " + Arrays.toString(pixels));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Light Overlay: " + message);
        }
    }
}
