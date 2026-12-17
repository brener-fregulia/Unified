package unified.server.common.shulker;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Fabric 26.3/26.4. Only the JDK fixed-size array view and the vanilla carried field are publication primitives. */
final class VanillaStorage {
    private static final Class<?> FIXED = Arrays.asList(new Object[1]).getClass();
    private static final VarHandle ITEMS = field(Inventory.class, "items", NonNullList.class);
    private static final VarHandle LIST = field(NonNullList.class, "list", List.class);
    private static final VarHandle CURSOR = field(AbstractContainerMenu.class, "carried", ItemStack.class);

    private static final VarHandle ENDER = field(SimpleContainer.class, "items", NonNullList.class);
    private static final VarHandle ACTIVE = field(PlayerEnderChestContainer.class, "activeChest", EnderChestBlockEntity.class);
    private static final VarHandle CHEST = field(ChestBlockEntity.class, "items", NonNullList.class);
    private static final VarHandle BARREL = field(BarrelBlockEntity.class, "items", NonNullList.class);
    private static final VarHandle FIRST = field(CompoundContainer.class, "container1", Container.class);
    private static final VarHandle SECOND = field(CompoundContainer.class, "container2", Container.class);

    private static VarHandle field(Class<?> owner, String name, Class<?> type) {
        try {
            return MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findVarHandle(owner, name, type);
        } catch (ReflectiveOperationException | SecurityException unavailable) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ItemStack> fixed(Object items, int size) {
        if (items == null || items.getClass() != NonNullList.class || LIST == null) return null;
        Object list = LIST.get(items);
        if (list == null || list.getClass() != FIXED) return null;
        List<ItemStack> result = (List<ItemStack>) list;
        return result.size() == size ? result : null;
    }

    private record Cell(Container owner, List<ItemStack> storage, int index, ItemStack before) {
        boolean same(Cell other) {
            return other != null && owner == other.owner && storage == other.storage && index == other.index;
        }
    }

    private final AbstractContainerMenu menu;
    private final Cell[] cells;
    private final ItemStack cursor;

    private VanillaStorage(AbstractContainerMenu menu) {
        this.menu = menu;
        cells = new Cell[menu.slots.size()];
        cursor = (ItemStack) CURSOR.get(menu);
    }

    private static boolean chest(Container c) {
        return c != null && (c.getClass() == ChestBlockEntity.class || c.getClass() == TrappedChestBlockEntity.class);
    }

    private static List<ItemStack> block(ServerPlayer player, Container container, boolean paired) {
        if (!(container instanceof RandomizableContainerBlockEntity block)
                || block.getLevel() != player.level() || block.isRemoved()
                || player.level().getBlockEntity(block.getBlockPos()) != block || block.getLootTable() != null
                || !player.level().mayInteract(player, block.getBlockPos())
                || !block.stillValid(player) || !block.canOpen(player)) return null;
        if (chest(container) && CHEST != null
                && (block.getBlockState().getValue(ChestBlock.TYPE) != ChestType.SINGLE) == paired) {
            return fixed(CHEST.get(block), 27);
        }
        if (!paired && container.getClass() == BarrelBlockEntity.class && BARREL != null) {
            return fixed(BARREL.get(block), 27);
        }
        return null;
    }

    private boolean parent(ServerPlayer player, ChestMenu chest, List<ItemStack> main) {
        Container outer = chest.getContainer();
        Container first = outer;
        Container second = null;
        List<ItemStack> left;
        List<ItemStack> right = null;
        if (chest.getRowCount() == 6 && outer.getClass() == CompoundContainer.class && FIRST != null && SECOND != null) {
            first = (Container) FIRST.get(outer);
            second = (Container) SECOND.get(outer);
            if (!chest(first) || !chest(second) || first == second || first.getClass() != second.getClass()) return false;
            left = block(player, first, true);
            right = block(player, second, true);
            if (right == null || right == main || left == right || left == null) return false;
            var a = (ChestBlockEntity) first;
            var b = (ChestBlockEntity) second;
            if (!ChestBlock.getConnectedBlockPos(a.getBlockPos(), a.getBlockState()).equals(b.getBlockPos())
                    || !ChestBlock.getConnectedBlockPos(b.getBlockPos(), b.getBlockState()).equals(a.getBlockPos())
                    || a.getBlockState().getValue(ChestBlock.FACING) != b.getBlockState().getValue(ChestBlock.FACING)
                    || a.getBlockState().getValue(ChestBlock.TYPE) == b.getBlockState().getValue(ChestBlock.TYPE)) return false;
        } else if (chest.getRowCount() == 3) {
            if (outer == player.getEnderChestInventory() && outer.getClass() == PlayerEnderChestContainer.class
                    && ENDER != null && ACTIVE != null) {
                var active = (EnderChestBlockEntity) ACTIVE.get(outer);
                if (active == null || active.isRemoved() || active.getLevel() != player.level()
                        || player.level().getBlockEntity(active.getBlockPos()) != active
                        || !player.level().mayInteract(player, active.getBlockPos())) return false;
                left = fixed(ENDER.get(outer), 27);
            } else left = block(player, outer, false);
        } else return false;
        int size = chest.getRowCount() * 9;
        if (left == null || left == main || outer.getContainerSize() != size || cells.length != size + 36) return false;
        for (int i = 0; i < size; i++) {
            Slot slot = menu.getSlot(i);
            if (slot.container != outer || slot.getContainerSlot() != i || slot.index != i || slot.getClass() != Slot.class) {
                return false;
            }
            var list = i < 27 ? left : right;
            cells[i] = new Cell(i < 27 ? first : second, list, i % 27, list.get(i % 27));
        }
        return true;
    }

    static VanillaStorage resolve(ServerPlayer player) {
        var menu = player.containerMenu;
        var inventory = player.getInventory();
        if (!player.level().getServer().isSameThread() || ITEMS == null || CURSOR == null
                || inventory.getClass() != Inventory.class || inventory.player != player) return null;
        var main = fixed(ITEMS.get(inventory), Inventory.INVENTORY_SIZE);
        if (main == null) return null;
        var result = new VanillaStorage(menu);
        if (menu.getClass() == ChestMenu.class) {
            if (!result.parent(player, (ChestMenu) menu, main)) return null;
        } else if (menu != player.inventoryMenu || menu.getClass() != InventoryMenu.class) return null;
        var seen = new IdentityHashMap<ItemStack, Boolean>();
        if (result.cursor != menu.getCarried()) return null;
        seen.put(result.cursor, true);
        boolean[] occupied = new boolean[main.size()];
        int count = 0;
        for (int i = 0; i < result.cells.length; i++) {
            Slot slot = menu.getSlot(i);
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && seen.put(stack, true) != null) return null;
            if (result.cells[i] != null) {
                if (stack != result.cells[i].before) return null;
                continue;
            }
            int index = slot.getContainerSlot();
            if (slot.container != inventory || index < 0 || index >= main.size()) continue;
            if (slot.getClass() != Slot.class || slot.index != i || occupied[index] || main.get(index) != stack) return null;
            occupied[index] = true;
            result.cells[i] = new Cell(inventory, main, index, stack);
            count++;
        }
        return count == main.size() ? result : null;
    }

    /** Ensure normal saving even if a post-commit neighbour notification later fails. Revalidate after this call. */
    void prepareSave(ServerPlayer player, int[] indices) {
        for (int index : indices) {
            if (cells[index].owner instanceof RandomizableContainerBlockEntity block) {
                player.level().blockEntityChanged(block.getBlockPos());
            }
        }
    }

    void changed(int[] indices) {
        RuntimeException problem = null;
        for (int index : indices) {
            try {
                cells[index].owner.setChanged();
            } catch (RuntimeException failure) {
                problem = failure;
            }
        }
        if (problem != null) throw problem;
    }

    boolean supports(int index) {
        return index >= 0 && index < cells.length && cells[index] != null;
    }

    boolean sameStorage(VanillaStorage other) {
        if (other == null || other.menu != menu || cells.length != other.cells.length) return false;
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == null ? other.cells[i] != null : !cells[i].same(other.cells[i])) return false;
        }
        return true;
    }

    /** No Minecraft calls, listeners, semantic comparisons or allocations between the first store and the last.
     * Arrays.asList.set on the exact JDK class is an array store. A rejected array store leaves its cell intact.
     * Previously stored references always fit back in the same array. */
    boolean publish(int[] indices, ItemStack[] values, ItemStack carried, int abortAt) {
        if (indices.length != values.length || carried == null || CURSOR.get(menu) != cursor) return false;
        for (int i = 0; i < indices.length; i++) {
            if (!supports(indices[i]) || values[i] == null) return false;
            Cell cell = cells[indices[i]];
            if (cell.storage.get(cell.index) != cell.before) return false;
            for (int j = 0; j < i; j++) if (cell.same(cells[indices[j]])) return false;
        }
        int written = 0;
        try {
            while (written < indices.length && written != abortAt) {
                Cell cell = cells[indices[written]];
                cell.storage.set(cell.index, values[written]);
                written++;
            }
            if (written == indices.length && written != abortAt) {
                CURSOR.set(menu, carried);
                boolean verified = abortAt != written + 1 && CURSOR.get(menu) == carried;
                for (int i = 0; i < written; i++) {
                    Cell cell = cells[indices[i]];
                    verified &= cell.storage.get(cell.index) == values[i];
                }
                if (verified) return true;
                CURSOR.set(menu, cursor);
            }
        } catch (ArrayStoreException incompatible) {
            // No callbacks have run. Undo only the successful prefix using its exact original references.
        }
        while (written > 0) {
            Cell cell = cells[indices[--written]];
            cell.storage.set(cell.index, cell.before);
        }
        return false;
    }
}
