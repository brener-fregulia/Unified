package unified.server.runtimetest;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.qol.core.era.EraClient;
import unified.qol.feature.targetinfo.TargetInfoRenderer;
import unified.qol.feature.targetinfo.TargetView;
import unified.qol.mixin.PlayerTabOverlayAccessor;

/**
 * BUG-TI-01 regression (target-info-v1.md §8): on a real multiplayer connection vanilla shows the Player List while
 * its key is held, in the region Target Info uses. Target Info is drawn before the list opens, suppressed while
 * vanilla actually shows it, and back as soon as it closes; with the binding remapped, the old key held alone hides
 * nothing. Keys go through Fabric's test input, which drives vanilla's real keyboard handler; the Player List state is
 * vanilla's own flag; the panel is checked in real screenshots (its 1 px border against the column just inside it).
 */
final class PlayerListScenario {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_server_runtime_test");
    // Mean luminance step from the panel's border column to the column two GUI pixels inside it.
    private static final double DRAWN = 30.0;
    private static final double ABSENT = 12.0;

    private final ClientGameTestContext ctx;
    private final String where;
    private final List<String> evidence = new ArrayList<>();
    private int[] panel;
    private BufferedImage reference;

    private PlayerListScenario(ClientGameTestContext ctx, String where) {
        this.ctx = ctx;
        this.where = where;
    }

    static void run(ClientGameTestContext ctx, Runnable setUp, String where) {
        new PlayerListScenario(ctx, where).run(setUp);
    }

    private void run(Runnable setUp) {
        setUp.run();
        check(ctx.computeOnClient(mc -> !mc.isLocalServer()), "a remote server: vanilla shows the list for one player");
        // Join toasts (chat verification, social interactions) cover the top right, over the panel's right edge.
        ctx.runOnClient(mc -> ClientEra.toasts(mc).clear());
        ctx.waitTicks(5);
        String target = waitForPanel("before");
        panel = ctx.computeOnClient(mc -> TargetInfoRenderer.lastBounds());
        check(!listShown(), "the Player List is closed at the start");
        reference = shot("before", true);

        // 1-3: the default binding (Tab), held and released.
        ctx.getInput().holdKey(options -> options.keyPlayerList);
        expectList(true, "the Player List key is held");
        shot("player-list-open", false);
        ctx.getInput().releaseKey(options -> options.keyPlayerList);
        expectList(false, "the Player List key is released");
        check(target.equals(drawnName()), "the same target after the list closed");
        shot("player-list-closed", true);

        // 4: remapped to Y. Tab alone shows no list and hides nothing; Y shows the list and hides the panel.
        ctx.runOnClient(mc -> {
            mc.options.keyPlayerList.setKey(InputConstants.getKey("key.keyboard.y"));
            KeyMapping.resetMapping();
        });
        try {
            ctx.getInput().holdKey(InputConstants.KEY_TAB);
            ctx.waitTicks(5);
            check(!listShown(), "remapped: Tab alone opens no Player List");
            check(drawnName() != null, "remapped: Target Info stays while Tab is held without a Player List");
            shot("remapped-tab-held", true);
            ctx.getInput().releaseKey(InputConstants.KEY_TAB);
            ctx.getInput().holdKey(InputConstants.KEY_Y);
            expectList(true, "the remapped key (Y) is held");
            shot("remapped-player-list-open", false);
            ctx.getInput().releaseKey(InputConstants.KEY_Y);
            expectList(false, "the remapped key (Y) is released");
        } finally {
            ctx.runOnClient(mc -> {
                mc.options.keyPlayerList.setKey(mc.options.keyPlayerList.getDefaultKey());
                KeyMapping.resetMapping();
            });
        }
        write();
        LOGGER.info("[server-runtime] {}: Target Info and the Player List (BUG-TI-01) passed", where);
    }

    private void expectList(boolean open, String when) {
        for (int i = 0; i < 40 && listShown() != open; i++) {
            ctx.waitTicks(1);
        }
        check(listShown() == open, when + ": Player List shown " + listShown());
        ctx.waitTicks(3); // frames after vanilla changed its flag
        String name = drawnName();
        check(open == (name == null), when + ": Target Info " + (name == null ? "suppressed" : "drawn " + name));
    }

    private String waitForPanel(String when) {
        for (int i = 0; i < 100 && drawnName() == null; i++) {
            ctx.waitTicks(2);
        }
        String name = drawnName();
        check(name != null, when + ": Target Info drawn for the block ahead");
        return name;
    }

    private boolean listShown() {
        return ctx.computeOnClient(mc -> ((PlayerTabOverlayAccessor) EraClient.tabList(mc)).qolUnified$visible());
    }

    private String drawnName() {
        return ctx.computeOnClient(mc -> {
            TargetView view = TargetInfoRenderer.lastDrawn();
            return view == null ? null : view.name().getString();
        });
    }

    /** A screenshot, the panel's border contrast in it, and the hotbar compared with the first one. */
    private BufferedImage shot(String name, boolean panelExpected) {
        Path file = ctx.takeScreenshot("bug-ti-01-" + where + "-" + name);
        int guiWidth = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
        int guiHeight = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
        BufferedImage image;
        try {
            image = ImageIO.read(file.toFile());
        } catch (IOException e) {
            throw new AssertionError("screenshot unreadable: " + file, e);
        }
        double scale = image.getWidth() / (double) guiWidth;
        // The left edge: the right one can sit under a toast vanilla shows at any time.
        double contrast = step(image, scale, panel[0], panel[0] + 2);
        double hotbar = reference == null ? 0.0 : hotbarDifference(image, reference, scale, guiWidth, guiHeight);
        evidence.add(String.format("%s: panel border contrast %.1f (drawn >= %.0f, absent <= %.0f), hotbar "
                + "difference %.1f, %s", name, contrast, DRAWN, ABSENT, hotbar, file.getFileName()));
        if (panelExpected) {
            check(contrast >= DRAWN, name + ": the Target Info panel is in the framebuffer, contrast " + contrast);
        } else {
            check(Math.abs(contrast) <= ABSENT, name + ": no Target Info panel in the framebuffer, contrast "
                    + contrast);
        }
        check(hotbar <= 8.0, name + ": the hotbar is unchanged, difference " + hotbar);
        return image;
    }

    /** Mean luminance of GUI column {@code border} minus column {@code inside}, over the panel's inner rows. */
    private double step(BufferedImage image, double scale, int border, int inside) {
        double sum = 0;
        int rows = 0;
        for (int y = panel[1] + 2; y < panel[1] + panel[3] - 2; y++) {
            int py = (int) ((y + 0.5) * scale);
            sum += luminance(image.getRGB((int) ((border + 0.5) * scale), py))
                    - luminance(image.getRGB((int) ((inside + 0.5) * scale), py));
            rows++;
        }
        return rows == 0 ? 0 : sum / rows;
    }

    private static double hotbarDifference(BufferedImage a, BufferedImage b, double scale, int guiWidth,
            int guiHeight) {
        double sum = 0;
        int samples = 0;
        for (int y = guiHeight - 20; y < guiHeight - 2; y += 2) {
            for (int x = guiWidth / 2 - 90; x < guiWidth / 2 + 90; x += 3) {
                int px = (int) ((x + 0.5) * scale);
                int py = (int) ((y + 0.5) * scale);
                sum += Math.abs(luminance(a.getRGB(px, py)) - luminance(b.getRGB(px, py)));
                samples++;
            }
        }
        return sum / samples;
    }

    private static double luminance(int rgb) {
        return 0.2126 * ((rgb >> 16) & 0xFF) + 0.7152 * ((rgb >> 8) & 0xFF) + 0.0722 * (rgb & 0xFF);
    }

    private void write() {
        evidence.add(0, "BUG-TI-01 " + where + ": panel bounds (GUI px) x " + panel[0] + " y " + panel[1] + " w "
                + panel[2] + " h " + panel[3]);
        String profile = System.getenv("UNIFIED_ACCEPTANCE_PROFILE");
        Path out = Path.of(profile != null ? profile : ".").resolve("bug-ti-01.txt");
        try {
            Files.writeString(out, String.join("\n", evidence) + "\n");
        } catch (IOException e) {
            throw new AssertionError("evidence not written", e);
        }
        evidence.forEach(line -> LOGGER.info("[server-runtime] {}", line));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("BUG-TI-01: " + message);
        }
    }
}
