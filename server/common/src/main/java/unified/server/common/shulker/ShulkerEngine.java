package unified.server.common.shulker;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import org.slf4j.Logger;
import unified.protocol.message.Message.SaAction;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.server.ShulkerDesk;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerDetail;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerPlanner;
import unified.protocol.shulker.ShulkerPlanner.Plan;
import unified.protocol.shulker.ShulkerStatus;

/**
 * The Shulker Access operation engine on a vanilla server (SA2; shulker-access-v1.md §6–§7). Server thread only.
 *
 * <p>Binding (correction 1): a token stands for one menu <em>object</em> (so a reused container id is a different
 * menu), one {@link Slot} object and a semantic copy of the box. Observation (correction 2): every action carries the
 * menu state id and the cursor digest the client saw; after {@code broadcastChanges()} both must equal the server's,
 * these mismatch checks cannot prove exact observation (SA3 audit).
 *
 * <p>Writes: plan with {@link ShulkerPlanner}, check conservation and limits, write the box, the parent slots and the
 * cursor, then read every written place back. On any failure the previous stacks are restored and read back; if that
 * is proven, the answer is {@code UNAVAILABLE}; if not, the player gets a full menu resync, the session is disabled
 * ({@code FAULT}) and the failure is logged with the feature id.
 */
public final class ShulkerEngine implements ShulkerDesk.Backend<ServerPlayer> {
    public static final String FEATURE = "shulker_access";

    /** Development fault injection only; production never sets it. */
    public enum Fault {
        NONE,
        /** An exception between the box write and the cursor write. */
        BETWEEN_WRITES,
        /** The written state is reported as reading back wrong (as if a listener changed it). */
        READ_BACK,
        /** First source restore throws before changing it. */
        RESTORE_BEFORE,
        /** First source restore throws after changing it. */
        RESTORE_AFTER,
        /** As BETWEEN_WRITES, and the restored state is reported as reading back wrong too. */
        ROLLBACK
    }

    private static volatile Fault fault = Fault.NONE;

    /** Development game tests only. */
    public static void faultForDevelopment(Fault value) {
        fault = value == null ? Fault.NONE : value;
    }

    /** What a token stands for. */
    private record Binding(AbstractContainerMenu menu, Slot slot, int slotIndex, ItemStack source,
            List<ItemStack> slots, ItemStack cursor, int issued) {
        static Binding capture(ServerPlayer player, AbstractContainerMenu menu, Slot slot, int index) {
            return new Binding(menu, slot, index, slot.getItem(),
                    menu.slots.stream().map(s -> s.getItem().copy()).toList(),
                    menu.getCarried().copy(), player.level().getServer().getTickCount());
        }

        boolean unchanged() {
            if (menu.slots.size() != slots.size() || slot.getItem() != source
                    || !ItemStack.matches(menu.getCarried(), cursor)) return false;
            for (int i = 0; i < slots.size(); i++) {
                if (!ItemStack.matches(menu.getSlot(i).getItem(), slots.get(i))) return false;
            }
            return true;
        }
    }

    private final Predicate<ServerPlayer> allowed;
    private final Logger log;
    private final ShulkerPlanner<ItemStack> planner = new ShulkerPlanner<>(Stacks.INSTANCE);

    /**
     * @param allowed who may use Shulker Access now; the integrated host passes "the owner, not spectating"
     */
    public ShulkerEngine(Predicate<ServerPlayer> allowed, Logger log) {
        this.allowed = allowed;
        this.log = log;
    }

    @Override
    public boolean allowed(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isRemoved() && allowed.test(player);
    }

    // ---- Token requests ----

    @Override
    public ShulkerDesk.Issue issue(ServerPlayer player, SaStateRequest request) {
        AbstractContainerMenu menu = player.containerMenu;
        menu.broadcastChanges(); // flush pending changes before comparing the counter
        int stateId = menu.getStateId();
        if (menu.containerId != request.containerId() || !menu.stillValid(player)) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.STALE, 0, stateId);
        }
        if (!supportedParent(menu, player)) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.INVALID, ShulkerDetail.PARENT, stateId);
        }
        if (request.stateId() != stateId) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.STALE, 0, stateId);
        }
        Slot slot = boxSlot(menu, request.slot(), player);
        if (slot == null) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.INVALID, ShulkerDetail.SOURCE, stateId);
        }
        return new ShulkerDesk.Issue(ShulkerStatus.OK, 0, stateId,
                Binding.capture(player, menu, slot, request.slot()));
    }

    /** Parents in SA2: the player inventory and generic chest menus (chests, double chests, barrels, ender chests). */
    private static boolean supportedParent(AbstractContainerMenu menu, ServerPlayer player) {
        if (menu instanceof InventoryMenu) return menu == player.inventoryMenu;
        if (!(menu instanceof ChestMenu chest) || menu.getClass() != ChestMenu.class) return false;
        var container = chest.getContainer();
        if (chest.getRowCount() == 6) {
            return container.getClass() == CompoundContainer.class && container.getContainerSize() == 54;
        }
        return chest.getRowCount() == 3 && container.getContainerSize() == 27
                && (container == player.getEnderChestInventory() || container.getClass() == BarrelBlockEntity.class
                        || container.getClass() == ChestBlockEntity.class
                        || container.getClass() == TrappedChestBlockEntity.class);
    }

    /** The slot at {@code index} if it holds one accessible box the player may change, else null. */
    private static Slot boxSlot(AbstractContainerMenu menu, int index, ServerPlayer player) {
        if (index < 0 || index >= menu.slots.size()) {
            return null;
        }
        Slot slot = menu.getSlot(index);
        ItemStack stack = slot.getItem();
        if (!isBox(stack) || stack.getCount() != 1 || stack.has(DataComponents.CONTAINER_LOOT)
                || stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).size()
                        > ShulkerAccessLimits.SLOTS
                || !storageSlot(menu, slot) || !slot.mayPickup(player) || !slot.mayPlace(stack)
                || !slot.allowModification(player)) {
            return null;
        }
        return slot;
    }

    public static boolean isBox(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ShulkerBoxBlock;
    }

    /** Storage slots only: the player's inventory and a chest menu's container; never crafting, armor or results. */
    private static boolean storageSlot(AbstractContainerMenu menu, Slot slot) {
        if (slot.container instanceof Inventory) {
            int i = slot.getContainerSlot();
            return i >= 0 && i < Inventory.INVENTORY_SIZE || i == Inventory.SLOT_OFFHAND;
        }
        return menu instanceof ChestMenu chest && slot.container == chest.getContainer();
    }

    // ---- Actions ----

    @Override
    public ShulkerDesk.Outcome apply(ServerPlayer player, Object token, SaAction action) {
        Binding binding = (Binding) token;
        AbstractContainerMenu menu = player.containerMenu;
        menu.broadcastChanges();
        int stateId = menu.getStateId();
        if (ShulkerAccessLimits.expired(binding.issued(), player.level().getServer().getTickCount())
                || menu != binding.menu() || !supportedParent(menu, player) || menu.containerId != action.containerId()
                || action.slot() != binding.slotIndex() || action.slot() >= menu.slots.size()
                || menu.getSlot(action.slot()) != binding.slot()
                || !menu.stillValid(player)) {
            return refuse(ShulkerStatus.STALE, 0, stateId);
        }
        if (action.stateId() != stateId
                || action.cursor() != CursorDigest.of(menu.getCarried(), CursorDigest.server(player))) {
            return refuse(ShulkerStatus.STALE, 0, stateId);
        }
        Slot slot = boxSlot(menu, action.slot(), player);
        if (slot == null || !binding.unchanged()) {
            return refuse(ShulkerStatus.STALE, 0, stateId);
        }
        ItemStack box = slot.getItem();
        List<ItemStack> inner = contents(box);
        ItemStack cursor = menu.getCarried();
        Plan<ItemStack> plan;
        List<ItemStack> parentBefore = new ArrayList<>();
        switch (action.op()) {
            case EXTRACT, INSERT, SWAP -> plan = planner.cursorOp(action.op(), inner, cursor, action.inner(),
                    action.amount());
            case QUICK_MOVE_OUT -> {
                List<Destination> destinations = destinations(menu, slot, player);
                destinations.forEach(d -> parentBefore.add(d.stack()));
                plan = planner.quickMoveOut(inner, cursor, action.inner(), destinations);
            }
            case QUICK_MOVE_IN -> {
                Slot from = action.other() >= 0 && action.other() < menu.slots.size() ? menu.getSlot(action.other()) : null;
                if (from == null || from == slot || !storageSlot(menu, from) || !from.mayPickup(player)
                        || !from.allowModification(player) || action.inner() != ShulkerAccessLimits.AUTO_SLOT) {
                    return refuse(ShulkerStatus.INVALID, ShulkerDetail.SLOT, stateId);
                }
                parentBefore.add(from.getItem());
                plan = planner.quickMoveIn(inner, cursor, action.other(), from.getItem());
            }
            default -> {
                return refuse(ShulkerStatus.INVALID, ShulkerDetail.OP, stateId);
            }
        }
        if (!plan.ok()) {
            return refuse(ShulkerStatus.INVALID, plan.detail(), stateId);
        }
        // Conservation and limits over every place the plan touches, before anything is written.
        List<ItemStack> before = new ArrayList<>(inner);
        before.add(cursor);
        List<ItemStack> after = new ArrayList<>(plan.inner());
        after.add(plan.cursor());
        if (action.op() == ShulkerOp.QUICK_MOVE_OUT) {
            before.addAll(plan.parent().stream().map(ShulkerPlanner.ParentChange::before).toList());
        } else if (action.op() == ShulkerOp.QUICK_MOVE_IN) {
            before.addAll(parentBefore);
        }
        after.addAll(plan.parent().stream().map(ShulkerPlanner.ParentChange::after).toList());
        if (!planner.conserves(before, after) || !planner.withinLimits(plan)) {
            log.error("[{}] refused a plan that does not conserve items or respects no limit ({})", FEATURE,
                    action.op());
            return refuse(ShulkerStatus.INVALID, ShulkerDetail.OP, stateId);
        }
        ItemStack newBox = box.copy();
        newBox.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(plan.inner()));
        return write(player, menu, slot, binding, box, newBox, cursor, plan);
    }

    private ShulkerDesk.Outcome write(ServerPlayer player, AbstractContainerMenu menu, Slot slot, Binding binding,
            ItemStack box, ItemStack newBox, ItemStack cursor, Plan<ItemStack> plan) {
        List<Slot> parentSlots = new ArrayList<>();
        List<ItemStack> parentOld = new ArrayList<>();
        for (ShulkerPlanner.ParentChange<ItemStack> change : plan.parent()) {
            Slot target = menu.getSlot(change.index());
            ItemStack proposed = change.after();
            if (!ItemStack.matches(target.getItem(), change.before())
                    || !proposed.isEmpty() && (!target.mayPlace(proposed)
                            || proposed.getCount() > Math.min(proposed.getMaxStackSize(), target.getMaxStackSize(proposed)))) {
                return refuse(ShulkerStatus.INVALID, ShulkerDetail.SLOT, menu.getStateId());
            }
            parentSlots.add(target);
            parentOld.add(target.getItem().copy());
        }
        if (!binding.unchanged()) return refuse(ShulkerStatus.STALE, 0, menu.getStateId());
        ItemStack oldBox = box.copy();
        ItemStack oldCursor = cursor.copy();
        Fault injected = fault;
        boolean written;
        try {
            slot.set(newBox.copy());
            for (int i = 0; i < parentSlots.size(); i++) {
                parentSlots.get(i).set(plan.parent().get(i).after().copy());
            }
            if (injected == Fault.BETWEEN_WRITES || injected == Fault.ROLLBACK) {
                throw new IllegalStateException("injected fault between writes");
            }
            menu.setCarried(plan.cursor().copy());
            written = injected != Fault.READ_BACK && injected != Fault.RESTORE_BEFORE
                    && injected != Fault.RESTORE_AFTER && readBack(menu, slot, newBox, parentSlots, plan.parent().stream()
                    .map(ShulkerPlanner.ParentChange::after).toList(), plan.cursor());
        } catch (RuntimeException e) {
            log.warn("[{}] a write failed, restoring the previous state", FEATURE);
            written = false;
        }
        if (written) {
            menu.broadcastChanges();
            return new ShulkerDesk.Outcome(ShulkerStatus.OK, 0, menu.getStateId(),
                    Binding.capture(player, menu, slot, binding.slotIndex()));
        }
        boolean restored = false;
        for (int attempt = 0; attempt < 2 && !restored; attempt++) {
            restoreSlot(slot, oldBox, attempt == 0 ? injected : Fault.NONE);
            for (int i = 0; i < parentSlots.size(); i++) {
                restoreSlot(parentSlots.get(i), parentOld.get(i), Fault.NONE);
            }
            try {
                menu.setCarried(oldCursor.copy());
            } catch (RuntimeException failure) {
                log.error("[{}] cursor restoration threw", FEATURE);
            }
            try {
                restored = readBack(menu, slot, oldBox, parentSlots, parentOld, oldCursor);
            } catch (RuntimeException failure) {
                log.error("[{}] restoration read-back threw", FEATURE);
            }
        }
        if (injected == Fault.ROLLBACK) restored = false;
        if (restored) {
            menu.broadcastChanges();
            return refuse(ShulkerStatus.UNAVAILABLE, 0, menu.getStateId());
        }
        // Not proven: the server state stays authoritative; send it all and stop for this session.
        log.error("[{}] restoration unproven, disabling access for this session and requesting full sync", FEATURE);
        try {
            menu.sendAllDataToRemote();
        } catch (RuntimeException failure) {
            log.error("[{}] full resynchronization failed", FEATURE);
        }
        return refuse(ShulkerStatus.FAULT, 0, menu.getStateId());
    }

    private void restoreSlot(Slot slot, ItemStack original, Fault injected) {
        try {
            try {
                if (ItemStack.matches(slot.getItem(), original)) return;
            } catch (RuntimeException failure) {
                log.warn("[{}] could not inspect slot before restoration", FEATURE);
            }
            if (injected == Fault.RESTORE_BEFORE) throw new IllegalStateException();
            slot.set(original.copy());
            if (injected == Fault.RESTORE_AFTER) throw new IllegalStateException();
        } catch (RuntimeException failure) {
            log.error("[{}] slot restoration threw, checking all affected locations", FEATURE);
        }
    }

    private static boolean readBack(AbstractContainerMenu menu, Slot slot, ItemStack box, List<Slot> parentSlots,
            List<ItemStack> parent, ItemStack cursor) {
        if (!ItemStack.matches(slot.getItem(), box) || !ItemStack.matches(menu.getCarried(), cursor)) {
            return false;
        }
        for (int i = 0; i < parentSlots.size(); i++) {
            if (!ItemStack.matches(parentSlots.get(i).getItem(), parent.get(i))) {
                return false;
            }
        }
        return true;
    }

    private static ShulkerDesk.Outcome refuse(ShulkerStatus status, int detail, int stateId) {
        return ShulkerDesk.Outcome.refuse(status, detail, stateId);
    }

    /** The box's 27 inner stacks (copies). */
    static List<ItemStack> contents(ItemStack box) {
        NonNullList<ItemStack> list = NonNullList.withSize(ShulkerAccessLimits.SLOTS, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
        return new ArrayList<>(list);
    }

    /** A parent destination slot for QUICK_MOVE_OUT. */
    record Destination(int index, Slot slot) implements ShulkerPlanner.Destination<ItemStack> {
        @Override
        public ItemStack stack() {
            return slot.getItem();
        }

        @Override
        public int limit(ItemStack stack) {
            return slot.getMaxStackSize(stack);
        }

        @Override
        public boolean accepts(ItemStack stack) {
            return slot.mayPlace(stack);
        }
    }

    /**
     * QUICK_MOVE_OUT destinations: the player's main inventory and hotbar in the menu, in vanilla's container-to-player
     * quick-move order (last slot first), never the box's own slot.
     */
    private static List<Destination> destinations(AbstractContainerMenu menu, Slot box, ServerPlayer player) {
        List<Destination> list = new ArrayList<>();
        for (int i = menu.slots.size() - 1; i >= 0; i--) {
            Slot slot = menu.getSlot(i);
            if (slot != box && slot.container instanceof Inventory && slot.getContainerSlot() >= 0
                    && slot.getContainerSlot() < Inventory.INVENTORY_SIZE && slot.allowModification(player)) {
                list.add(new Destination(i, slot));
            }
        }
        return list;
    }

    /** {@link ShulkerPlanner.Items} for vanilla stacks: semantic equality by item and full components. */
    enum Stacks implements ShulkerPlanner.Items<ItemStack> {
        INSTANCE;

        @Override
        public ItemStack empty() {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isEmpty(ItemStack stack) {
            return stack.isEmpty();
        }

        @Override
        public int count(ItemStack stack) {
            return stack.getCount();
        }

        @Override
        public int maxStackSize(ItemStack stack) {
            return stack.getMaxStackSize();
        }

        @Override
        public boolean same(ItemStack a, ItemStack b) {
            return ItemStack.isSameItemSameComponents(a, b);
        }

        @Override
        public ItemStack withCount(ItemStack stack, int count) {
            return count <= 0 ? ItemStack.EMPTY : stack.copyWithCount(count);
        }

        @Override
        public boolean mayEnterBox(ItemStack stack) {
            return stack.getItem().canFitInsideContainerItems();
        }
    }
}
