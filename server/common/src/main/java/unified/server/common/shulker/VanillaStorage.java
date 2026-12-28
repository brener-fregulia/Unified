package unified.server.common.shulker;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.PlayerEquipment;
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

/**
 * Fabric 26.3/26.4 and (SA4) Paper 26.3 build 273, whose patched classes keep these fields. Only the JDK fixed-size array view, the vanilla carried field and (SA3.5) the offhand entry of the
 * player's exact {@code EnumMap} of equipment are publication primitives.
 */
final class VanillaStorage {
    private static final Class<?> FIXED = Arrays.asList(new Object[1]).getClass();
    private static final VarHandle ITEMS = field(Inventory.class, "items", NonNullList.class);
    private static final VarHandle LIST = field(NonNullList.class, "list", List.class);
    private static final VarHandle CURSOR = field(AbstractContainerMenu.class, "carried", ItemStack.class);
    /** SA3.5: the offhand lives in {@code Inventory.equipment}'s {@code EntityEquipment.items}, a private EnumMap. */
    private static final VarHandle EQUIPMENT = field(Inventory.class, "equipment", EntityEquipment.class);
    private static final VarHandle EQUIPMENT_ITEMS = field(EntityEquipment.class, "items", EnumMap.class);

    private static final VarHandle ENDER = field(SimpleContainer.class, "items", NonNullList.class);
    private static final VarHandle ACTIVE = field(PlayerEnderChestContainer.class, "activeChest", EnderChestBlockEntity.class);
    private static final VarHandle CHEST = field(ChestBlockEntity.class, "items", NonNullList.class);
    private static final VarHandle BARREL = field(BarrelBlockEntity.class, "items", NonNullList.class);
    private static final VarHandle FIRST = field(CompoundContainer.class, "container1", Container.class);
    private static final VarHandle SECOND = field(CompoundContainer.class, "container2", Container.class);

    /** SA4: every publication primitive resolved (Paper's patched classes keep them; checked before attaching). */
    static boolean available() {
        return ITEMS != null && LIST != null && CURSOR != null && EQUIPMENT != null && EQUIPMENT_ITEMS != null
                && ENDER != null && ACTIVE != null && CHEST != null && BARREL != null && FIRST != null && SECOND != null;
    }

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
    /** SA3.5: the player's exact equipment map and its offhand stack when resolved; else null. */
    private EnumMap<EquipmentSlot, ItemStack> equipment;
    private Inventory inventory;
    /** The offhand entry as found; null when the map holds none (a player who never used the offhand: empty). */
    private ItemStack offhand;

    private VanillaStorage(AbstractContainerMenu menu) {
        this.menu = menu;
        cells = new Cell[menu.slots.size()];
        cursor = (ItemStack) CURSOR.get(menu);
    }

    /**
     * SA3.5: the virtual index of the player's offhand, outside every menu slot (a chest menu has no offhand slot, and
     * the inventory menu's is a vanilla subclass this storage never writes through).
     */
    int offhandIndex() {
        return cells.length;
    }

    /** The stack this storage would publish over at {@code index}: a menu slot's, or the offhand's. */
    ItemStack stack(int index) {
        if (index == offhandIndex()) {
            return equipment == null ? null : equipment.getOrDefault(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        return menu.getSlot(index).getItem();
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
            if (!a.getBlockPos().relative(ChestBlock.getConnectedDirection(a.getBlockState())).equals(b.getBlockPos())
                    || !b.getBlockPos().relative(ChestBlock.getConnectedDirection(b.getBlockState())).equals(a.getBlockPos())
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
        if (count != main.size()) return null;
        result.resolveOffhand(inventory, seen);
        return result;
    }

    /**
     * SA3.5: the offhand cell, only on the exact vanilla classes with the exact JDK {@code EnumMap} and an unaliased
     * entry. The map starts empty, so an absent entry is an empty offhand (vanilla reads it with {@code getOrDefault});
     * it is published with {@code put} and, on rollback, removed again. Otherwise the offhand is simply not a
     * supported cell. A player's equipment is vanilla's
     * {@code PlayerEquipment}, which redirects only {@code MAINHAND} and leaves {@code OFFHAND} to
     * {@code EntityEquipment.set}, itself exactly {@code items.put(slot, stack)} (26.3 and 26.4 bytecode).
     */
    @SuppressWarnings("unchecked")
    private void resolveOffhand(Inventory owner, IdentityHashMap<ItemStack, Boolean> seen) {
        if (EQUIPMENT == null || EQUIPMENT_ITEMS == null) return;
        Object holder = EQUIPMENT.get(owner);
        if (holder == null || holder.getClass() != PlayerEquipment.class) {
            return;
        }
        Object map = EQUIPMENT_ITEMS.get(holder);
        if (map == null || map.getClass() != EnumMap.class) return;
        var items = (EnumMap<EquipmentSlot, ItemStack>) map;
        ItemStack stack = items.get(EquipmentSlot.OFFHAND);
        if (stack == null ? items.containsKey(EquipmentSlot.OFFHAND) || !owner.getItem(Inventory.SLOT_OFFHAND).isEmpty()
                : owner.getItem(Inventory.SLOT_OFFHAND) != stack) return;
        if (stack != null && !stack.isEmpty() && seen.containsKey(stack)) {
            // Only the inventory menu's own offhand slot may show the same reference.
            boolean own = false;
            for (Slot slot : menu.slots) {
                if (slot.getItem() == stack) {
                    if (slot.container != owner || slot.getContainerSlot() != Inventory.SLOT_OFFHAND || own) return;
                    own = true;
                }
            }
            if (!own) return;
        }
        equipment = items;
        inventory = owner;
        offhand = stack;
    }

    /** Ensure normal saving even if a post-commit neighbour notification later fails. Revalidate after this call. */
    void prepareSave(ServerPlayer player, int[] indices) {
        for (int index : indices) {
            if (index == offhandIndex()) continue;
            if (cells[index].owner instanceof RandomizableContainerBlockEntity block) {
                player.level().blockEntityChanged(block.getBlockPos());
            }
        }
    }

    void changed(int[] indices) {
        RuntimeException problem = null;
        for (int index : indices) {
            try {
                (index == offhandIndex() ? inventory : cells[index].owner).setChanged();
            } catch (RuntimeException failure) {
                problem = failure;
            }
        }
        if (problem != null) throw problem;
    }

    boolean supports(int index) {
        return index >= 0 && index < cells.length && cells[index] != null || index == offhandIndex() && equipment != null;
    }

    boolean sameStorage(VanillaStorage other) {
        if (other == null || other.menu != menu || cells.length != other.cells.length || equipment != other.equipment
                || inventory != other.inventory) return false;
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
        int off = offhandIndex();
        for (int i = 0; i < indices.length; i++) {
            if (!supports(indices[i]) || values[i] == null) return false;
            for (int j = 0; j < i; j++) if (indices[j] == indices[i]) return false;
            if (indices[i] == off) {
                if (equipment.get(EquipmentSlot.OFFHAND) != offhand) return false;
                continue;
            }
            Cell cell = cells[indices[i]];
            if (cell.storage.get(cell.index) != cell.before) return false;
            for (int j = 0; j < i; j++) if (indices[j] != off && cell.same(cells[indices[j]])) return false;
        }
        int written = 0;
        try {
            while (written < indices.length && written != abortAt) {
                store(indices[written], values[written]);
                written++;
            }
            if (written == indices.length && written != abortAt) {
                CURSOR.set(menu, carried);
                boolean verified = abortAt != written + 1 && CURSOR.get(menu) == carried;
                for (int i = 0; i < written; i++) {
                    verified &= load(indices[i]) == values[i];
                }
                if (verified) return true;
                CURSOR.set(menu, cursor);
            }
        } catch (ArrayStoreException incompatible) {
            // No callbacks have run. Undo only the successful prefix using its exact original references.
        }
        while (written > 0) {
            int index = indices[--written];
            store(index, index == off ? offhand : cells[index].before);
        }
        return false;
    }

    /**
     * A plain array store, or (offhand) the exact JDK EnumMap's put of a non-null value, or its remove when restoring
     * an entry that was absent: no callbacks either way.
     */
    private void store(int index, ItemStack value) {
        if (index == offhandIndex()) {
            if (value == null) {
                equipment.remove(EquipmentSlot.OFFHAND);
            } else {
                equipment.put(EquipmentSlot.OFFHAND, value);
            }
            return;
        }
        Cell cell = cells[index];
        cell.storage.set(cell.index, value);
    }

    private ItemStack load(int index) {
        if (index == offhandIndex()) return equipment.get(EquipmentSlot.OFFHAND);
        Cell cell = cells[index];
        return cell.storage.get(cell.index);
    }
}
