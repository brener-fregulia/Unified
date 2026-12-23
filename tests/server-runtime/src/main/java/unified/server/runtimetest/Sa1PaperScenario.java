package unified.server.runtimetest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import unified.client.era.ClientEra;

/**
 * SA1 Paper runtime feasibility (docs/qol/specifications/shulker-access-v1.md §3): a real Paper 26.3 server, in its own
 * process, runs the development-only Bukkit-API prototype plugin (src/sa1paper, never distributed); this client joins
 * over loopback TCP and checks what vanilla synchronization delivers after each server-side step. Blocked, not passed,
 * unless the PO accepted the EULA in the isolated fixture.
 */
final class Sa1PaperScenario {
    final ClientGameTestContext ctx;
    final Path paperJar = Path.of(System.getProperty("unified_server.test.paper.server"));
    final Path proto = Path.of(System.getProperty("unified_server.test.sa1.paperPlugin"));
    final Path dir = Path.of(System.getProperty("unified_server.test.paper.dir"));
    final List<String> evidence = new ArrayList<>();
    int failures;
    ServerProcess paper;
    String name;

    Sa1PaperScenario(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    boolean run() throws Exception {
        if (!AcceptanceInputs.acceptance()) {
            Files.createDirectories(dir);
        }
        if (!Files.isDirectory(dir) || !ServerProcess.eulaAccepted(dir)) {
            ServerRuntimeGameTest.LOGGER.warn("[server-runtime] Sa1Paper: BLOCKED, not run: no accepted eula.txt in {}",
                    dir.toAbsolutePath());
            return false;
        }
        AcceptanceInputs.record("paper-server", paperJar);
        AcceptanceInputs.record("sa1-paper-prototype", proto);
        paper = ServerProcess.startPaper(paperJar, dir, null, null, List.of(proto));
        try {
            join();
            steps();
        } finally {
            try {
                ServerRuntimeGameTest.leaveServer(ctx);
            } finally {
                paper.close();
                Path out = Files.createDirectories(Path.of("sa1-evidence"));
                Files.write(out.resolve("paper-26.3.txt"), evidence);
            }
        }
        if (failures > 0) {
            throw new AssertionError("SA1 Paper: " + failures + " failed checks; see sa1-evidence/paper-26.3.txt");
        }
        return true;
    }

    private void join() {
        String address = "127.0.0.1:" + paper.port;
        ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData("Unified SA1 Paper", address, ServerData.Type.OTHER), false, null));
        ctx.waitFor(mc -> mc.player != null && mc.level != null && ClientEra.screen(mc) == null, 20 * 120);
        paper.command("gamemode survival @a");
        paper.command("fill -3 99 -3 9 99 5 stone");
        paper.command("fill -3 100 -3 9 103 5 air");
        paper.command("tp @a 0.5 100 0.5 0 20");
        ctx.waitTicks(60);
        name = ctx.computeOnClient(mc -> mc.player.getName().getString());
    }

    private void step(String step) {
        List<String> lines = paper.console("sa1 " + step + " " + name, "SA1-PAPER STEP " + step + " DONE");
        for (String l : lines) {
            int at = l.indexOf("SA1-PAPER ");
            if (at >= 0 && (l.contains(" PASS ") || l.contains(" FAIL "))) {
                evidence.add("SA1 paper-26.3 " + l.substring(at + 10));
                if (l.contains(" FAIL ")) failures++;
            }
        }
        ctx.waitTicks(4);
    }

    private void record(String id, boolean ok, String detail) {
        String line = "SA1 paper-26.3 " + id + " " + (ok ? "PASS" : "FAIL") + " " + detail + " (client side)";
        evidence.add(line);
        ServerRuntimeGameTest.LOGGER.info(line);
        if (!ok) failures++;
    }

    private ItemStack clientSlot(int slot) {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.getSlot(slot).getItem().copy());
    }

    private static NonNullList<ItemStack> inner(ItemStack box) {
        NonNullList<ItemStack> l = NonNullList.withSize(27, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(l);
        return l;
    }

    private void steps() {
        step("setup");
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?>, 200);
        ctx.waitTicks(5);
        ItemStack before = clientSlot(0);
        step("roundtrip");
        step("extract");
        ItemStack after = clientSlot(0);
        NonNullList<ItemStack> expected = inner(before);
        expected.set(4, ItemStack.EMPTY);
        ItemStack expectedBox = before.copy();
        expectedBox.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(expected));
        record("S2 vanilla-slot-sync", ItemStack.matches(after, expectedBox),
                "the box the client received equals its earlier copy minus inner slot 4, every component kept");
        ItemStack cursor = ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().copy());
        record("S3 vanilla-cursor-sync", cursor.is(Items.COBBLESTONE) && cursor.getCount() == 64, cursor.toString());
        step("insert");
        record("S5 insert-sync", ItemStack.matches(clientSlot(0), before)
                && ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().isEmpty()),
                "client box identical to the original, cursor empty");
        step("rules");
        record("E-sync after cancel, revalidation and rollback", ItemStack.matches(clientSlot(0), before),
                "client box unchanged");
        step("stale");
        ctx.waitFor(mc -> ClientEra.screen(mc) instanceof AbstractContainerScreen<?>, 200);
        ctx.waitTicks(5);
        record("V4 other-viewer-sync", inner(clientSlot(0)).get(20).is(Items.GOLD_INGOT),
                "the change made through the block inventory reached this viewer");
        ctx.takeScreenshot("sa1-paper-26.3-chest");
        step("barrel");
        step("ender");
        step("inventory");
    }
}
