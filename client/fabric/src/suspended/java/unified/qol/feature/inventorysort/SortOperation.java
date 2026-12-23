package unified.qol.feature.inventorysort;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import unified.client.era.ClientEra;
import unified.qol.core.SettingsSnapshot;
import unified.qol.feature.inventorysort.SortPlanner.Stack;

final class SortOperation {
    private final AbstractContainerScreen<?> screen;
    private final AbstractContainerMenu menu;
    private final Object connection;
    private final List<Slot> mapping;
    private final SettingsSnapshot settings;
    private final int state;
    private final int offset;
    private final List<ItemStack> variants = new ArrayList<>();
    private final List<ItemStack> expected;
    private final List<SortPlanner.Click> plan;
    private final long started = System.nanoTime();
    private ItemStack cursor = ItemStack.EMPTY;
    private int index;
    private int wait;

    // Vanilla generic menus contain no block identity. Decline renamed and unknown translations.
    static int storage(AbstractContainerScreen<?> screen) {
        var menu = screen.getMenu();
        if (screen.getClass() == InventoryScreen.class && menu.getClass() == InventoryMenu.class
                && menu.slots.size() == 46) return 0;
        if (screen.getClass() == ShulkerBoxScreen.class && menu.getClass() == ShulkerBoxMenu.class
                && menu.slots.size() == 63) return 27;
        if (screen.getClass() != ContainerScreen.class || menu.getClass() != ChestMenu.class
                || !(screen.getTitle().getContents() instanceof TranslatableContents title)) return -1;
        return switch (title.getKey()) {
            case "container.chest", "container.barrel", "container.enderchest" -> menu.slots.size() == 63 ? 27 : -1;
            case "container.chestDouble" -> menu.slots.size() == 90 ? 54 : -1;
            default -> -1;
        };
    }

    SortOperation(Minecraft mc, AbstractContainerScreen<?> screen, boolean container, SettingsSnapshot settings) {
        this.screen = screen;
        this.settings = settings;
        menu = screen.getMenu();
        connection = mc.getConnection();
        mapping = List.copyOf(menu.slots);
        state = menu.getStateId();
        int storage = storage(screen);
        if (storage < 0 || container && storage == 0 || !menu.getCarried().isEmpty()
                || mc.player == null || mc.player.containerMenu != menu || connection == null) {
            throw new IllegalArgumentException("unavailable menu");
        }
        int player = storage == 0 ? 9 : storage;
        for (int i = 0; i < 36; i++) {
            Slot slot = menu.getSlot(player + i);
            if (slot.container != mc.player.getInventory() || slot.getContainerSlot() != (i + 9) % 36
                    || slot.index != player + i || slot.getClass() != Slot.class) {
                throw new IllegalArgumentException("player mapping");
            }
        }
        for (int i = 0; i < storage; i++) {
            Slot slot = menu.getSlot(i);
            if (slot.container != menu.getSlot(0).container || slot.container == mc.player.getInventory()
                    || slot.container.getContainerSize() != storage || slot.getContainerSlot() != i || slot.index != i
                    || slot.getClass() != (menu instanceof ShulkerBoxMenu ? ShulkerBoxSlot.class : Slot.class)) {
                throw new IllegalArgumentException("storage mapping");
            }
        }
        offset = container ? 0 : player;
        int n = container ? storage : settings.getBoolean("hotbar") ? 36 : 27;
        expected = new ArrayList<>();
        for (Slot slot : menu.slots) expected.add(slot.getItem().copy());
        var input = new ArrayList<Stack>();
        boolean[] locked = new boolean[n];
        for (int i = 0; i < n; i++) {
            locked[i] = settings.getBoolean((container ? "storage_" : "player_") + (i + 1));
            Slot slot = menu.getSlot(offset + i);
            if (!locked[i] && (!slot.isActive() || !slot.mayPickup(mc.player))) {
                throw new IllegalArgumentException("restricted source");
            }
            input.add(identify(expected.get(offset + i)));
        }
        plan = SortPlanner.plan(input, locked, settings.getBoolean("merge"),
                settings.getEnum("order").equals("category"),
                (i, stack) -> fits(menu.getSlot(offset + i), materialize(stack)));
    }

    private Stack identify(ItemStack item) {
        if (item.isEmpty()) return null;
        int id = 0;
        while (id < variants.size() && !ItemStack.isSameItemSameComponents(item, variants.get(id))) id++;
        if (id == variants.size()) variants.add(item);
        int category = item.getItem() instanceof BlockItem ? 0 : item.has(DataComponents.FOOD) ? 1 :
                item.isDamageableItem() ? 2 : 3;
        return new Stack(BuiltInRegistries.ITEM.getKey(item.getItem()).toString(), category, id,
                item.getCount(), item.getMaxStackSize());
    }

    private ItemStack materialize(Stack stack) {
        return stack == null ? ItemStack.EMPTY : variants.get(stack.identity()).copyWithCount(stack.count());
    }

    private static boolean fits(Slot slot, ItemStack stack) {
        return stack.isEmpty() || slot.mayPlace(stack) && stack.getCount() <= slot.getMaxStackSize(stack);
    }

    private boolean matches() {
        if (menu.getStateId() != state || menu.slots.size() != expected.size()
                || !ItemStack.matches(cursor, menu.getCarried())) return false;
        for (int i = 0; i < expected.size(); i++) {
            if (mapping.get(i) != menu.getSlot(i) || mapping.get(i).index != i
                    || !ItemStack.matches(expected.get(i), menu.getSlot(i).getItem())) return false;
        }
        return true;
    }

    boolean tick(Minecraft mc, SettingsSnapshot current) {
        if (ClientEra.screen(mc) != screen || mc.getConnection() != connection || mc.player == null || mc.gameMode == null
                || screen.getMenu() != menu || mc.player.containerMenu != menu || !mc.player.isAlive() || mc.player.isSpectator()
                || !settings.equals(current) || !mc.isWindowActive() || !menu.stillValid(mc.player)
                || System.nanoTime() - started > 60_000_000_000L || !matches()) return false;
        if (wait-- > 0) return true;
        if (index == plan.size()) return false;
        var click = plan.get(index++);
        int pos = offset + click.slot();
        Slot slot = menu.getSlot(pos);
        ItemStack after = materialize(click.after());
        if (!slot.isActive() || !slot.mayPickup(mc.player) || !fits(slot, after)) return false;
        expected.set(pos, after);
        cursor = materialize(click.cursor());
        mc.gameMode.handleContainerInput(menu.containerId, pos, 0, ContainerInput.PICKUP, mc.player);
        wait = 2;
        return matches();
    }
}
