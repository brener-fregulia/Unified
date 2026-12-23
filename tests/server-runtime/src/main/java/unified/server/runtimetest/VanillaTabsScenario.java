package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.client.era.ClientEra;
import unified.protocol.message.Message;
import unified.qol.core.companion.CompanionClient;
import unified.qol.feature.inventorytabs.InventoryTabsHooks;
import unified.qol.feature.shulkeraccess.ShulkerAccessClient;

/**
 * SA3.4 (inventory-tabs-v1.md SA3.4, VANILLA-DEDICATED): Unified Client on Mojang's own dedicated server. No companion
 * answers, so there is no session and no Shulker Access: no tab and no quick button over a chest holding boxes, Shulker
 * Preview stays available, no Shulker Access frame can be sent, and vanilla's own interactions with the chest are
 * unchanged (a click takes and puts back, Shift + click both ways, a hotbar key swap, Mouse Tweaks' wheel). The chest
 * and the player's items are checked on the server after each.
 */
final class VanillaTabsScenario {
    private static final String BOX = "minecraft:shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond_sword\","
            + "count:1}},{slot:1,item:{id:\"minecraft:stone\",count:5}}]]";
    private final ClientGameTestContext ctx;
    private final ServerProcess server;

    VanillaTabsScenario(ServerRuntimeGameTest test, ServerProcess server) {
        this.ctx = test.ctx;
        this.server = server;
    }

    void run() {
        ctx.runOnClient(mc -> {
            try {
                unified.settings.api.ExperimentalFeatures.setEnabled(true);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        ctx.waitTicks(40); // longer than any companion announcement would take
        check(ctx.computeOnClient(mc -> CompanionClient.session().isEmpty() && !CompanionClient.shulkerAccess()
                && !CompanionClient.shulkerSingleTransfers()), "vanilla server: no session, no Shulker Access");
        server.command("gamemode survival @a");
        server.runChecked("setblock 0 100 2 chest[facing=north]");
        server.runChecked("item replace block 0 100 2 container.0 with " + BOX);
        server.runChecked("item replace block 0 100 2 container.9 with minecraft:iron_ingot 40");
        server.runChecked("clear @a");
        server.runChecked("item replace entity @a hotbar.0 with minecraft:cobblestone 16");
        server.runChecked("item replace entity @a inventory.0 with minecraft:flint 5");
        ctx.waitTicks(10);
        List<String> before = chest();
        open();
        check(ctx.computeOnClient(mc -> InventoryTabsHooks.session(ClientEra.screen(mc)) == null
                || !InventoryTabsHooks.session(ClientEra.screen(mc)).shown()), "vanilla server: no tab");
        check(!ctx.computeOnClient(mc -> InventoryTabsHooks.quickButtonForDevelopment(
                (AbstractContainerScreen<?>) ClientEra.screen(mc), 0)), "vanilla server: no quick button");
        check(ctx.computeOnClient(mc -> unified.qol.QolUnifiedClient.core().lifecycle().state("shulker_preview")
                == unified.qol.core.FeatureState.ACTIVE), "vanilla server: Shulker Preview stays available");
        check(!ctx.computeOnClient(mc -> CompanionClient.shulker(new Message.SaStateRequest(
                ShulkerAccessClient.nextRequestIdForDevelopment(), mc.player.containerMenu.containerId,
                mc.player.containerMenu.getStateId(), 0))), "vanilla server: no Shulker Access frame can be sent");
        hover(slotCenter(0));
        ctx.takeScreenshot("sa34-vanilla-no-tabs-preview");
        // Vanilla's own interactions are unchanged.
        click(slotCenter(0), false);
        check(carried().is(Items.SHULKER_BOX), "vanilla server: a click takes the box");
        click(slotCenter(0), false);
        check(carried().isEmpty() && before.equals(chest()), "vanilla server: and puts it back, the box unchanged");
        click(slotCenter(9), true);
        check(playerSlot(Items.IRON_INGOT) >= 0 && !chest().toString().contains("iron_ingot"),
                "vanilla server: Shift + click moves the iron to the player");
        click(slotCenter(playerSlot(Items.IRON_INGOT)), true);
        check(playerSlot(Items.IRON_INGOT) < 0 && chest().toString().contains("iron_ingot"),
                "vanilla server: and Shift + click moves it back");
        before = chest(); // vanilla put the iron into the chest's first free slot
        hover(slotCenter(0));
        ctx.getInput().pressKey(InputConstants.KEY_1);
        ctx.waitTicks(8);
        check(chest().toString().contains("cobblestone") && playerSlot(Items.SHULKER_BOX) >= 0,
                "vanilla server: the hotbar key swaps the box with the hotbar's cobblestone");
        ctx.getInput().pressKey(InputConstants.KEY_1);
        ctx.waitTicks(8);
        check(before.equals(chest()), "vanilla server: and swaps it back");
        // Mouse Tweaks' wheel is vanilla clicks: one flint per step into the chest, then back.
        hover(slotCenter(playerSlot(Items.FLINT)));
        ctx.getInput().scroll(-2);
        ctx.waitTicks(10);
        check(chest().toString().contains("flint") && flint() == 3, "vanilla server: the wheel pushed two flint: "
                + flint());
        ctx.getInput().scroll(2);
        ctx.waitTicks(10);
        check(flint() == 5 && before.equals(chest()), "vanilla server: and pulled them back; the chest as before");
        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
        ctx.waitTicks(5);
        LOGGER.info("[server-runtime] SA3.4 vanilla dedicated: no session, no tab, Preview available, vanilla unchanged");
    }

    private List<String> chest() {
        List<String> out = new ArrayList<>(server.runChecked("data get block 0 100 2 Items"));
        out.removeIf(l -> !l.contains("has the following block data"));
        return out;
    }

    private void open() {
        ctx.getInput().pressKey(options -> options.keyUse);
        ctx.waitFor(mc -> mc.player.containerMenu instanceof ChestMenu chest
                && !chest.getSlot(0).getItem().isEmpty(), 200);
        ctx.waitTicks(20);
    }

    private ItemStack carried() {
        return ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().copy());
    }

    private int flint() {
        return ctx.computeOnClient(mc -> mc.player.getInventory().countItem(Items.FLINT));
    }

    private int[] slotCenter(int menuSlot) {
        return ctx.computeOnClient(mc -> {
            var screen = (AbstractContainerScreen<?>) ClientEra.screen(mc);
            var acc = (unified.qol.mixin.ContainerScreenLayoutAccessor) screen;
            Slot s = screen.getMenu().getSlot(menuSlot);
            return new int[] {acc.qolUnified$layoutLeft() + s.x + 8, acc.qolUnified$layoutTop() + s.y + 8};
        });
    }

    private int playerSlot(net.minecraft.world.item.Item item) {
        return ctx.computeOnClient(mc -> {
            for (Slot s : mc.player.containerMenu.slots) {
                if (s.container == mc.player.getInventory() && s.getItem().is(item)) return s.index;
            }
            return -1;
        });
    }

    private void hover(int[] at) {
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(at[0] * scale, at[1] * scale);
        ctx.waitTicks(2);
    }

    private void click(int[] at, boolean shift) {
        hover(at);
        if (shift) ctx.getInput().holdShift();
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, InputConstants.MOUSE_BUTTON_LEFT, true));
        ctx.runOnClient(mc -> PaperTabsScenario.button(mc, InputConstants.MOUSE_BUTTON_LEFT, false));
        if (shift) ctx.getInput().releaseShift();
        ctx.waitTicks(8);
    }
}
