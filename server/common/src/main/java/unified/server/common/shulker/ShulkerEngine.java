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
 * <p>Publication uses the verified physical cells of VanillaStorage. Once observers can run, no path compensates.
 */
public final class ShulkerEngine implements ShulkerDesk.Backend<ServerPlayer> {
    public static final String FEATURE = "shulker_access";

    /** Development fault injection only; production never sets it. */
    public enum Fault {
        NONE,
        /** Abort after the source reference store. */
        BETWEEN_WRITES,
        /** The written state is reported as reading back wrong (as if a listener changed it). */
        READ_BACK,
        /** Legacy SA2 probe, now aborts before exposing any reference. */
        RESTORE_BEFORE,
        /** Legacy SA2 probe, now exercises the callback-free restoration path. */
        RESTORE_AFTER,
        /** As BETWEEN_WRITES, and the restored state is reported as reading back wrong too. */
        ROLLBACK, NOTIFICATION, BEFORE, SECOND, THIRD, CURSOR
    }

    private static volatile Fault fault = Fault.NONE;

    /** Development game tests only. */
    public static void faultForDevelopment(Fault value) {
        fault = value == null ? Fault.NONE : value;
    }

    /** Dedicated Fabric lifecycle hooks. Integrated SA2 continues to use its local binding. */
    public interface ObservedMenu {
        long unified$observationGeneration();
    }

    private static long generation(AbstractContainerMenu menu) {
        return menu instanceof ObservedMenu observed ? observed.unified$observationGeneration() : 0;
    }

    /** What a token stands for. */
    private record Binding(AbstractContainerMenu menu, Slot slot, int slotIndex, ItemStack source,
            List<ItemStack> slots, ItemStack cursor, int issued, VanillaStorage storage, Object connection, long epoch) {
        static Binding capture(ServerPlayer player, AbstractContainerMenu menu, Slot slot, int index) {
            return new Binding(menu, slot, index, slot.getItem(),
                    menu.slots.stream().map(s -> s.getItem().copy()).toList(),
                    menu.getCarried().copy(), player.level().getServer().getTickCount(), VanillaStorage.resolve(player),
                    player.connection, generation(menu));
        }

        boolean unchanged() {
            if (epoch != generation(menu) || menu.slots.size() != slots.size() || slot.getItem() != source
                    || !ItemStack.matches(menu.getCarried(), cursor)) return false;
            for (int i = 0; i < slots.size(); i++) {
                if (!ItemStack.matches(menu.getSlot(i).getItem(), slots.get(i))) return false;
            }
            return true;
        }
    }

    private final Predicate<ServerPlayer> allowed;
    private final Logger log;
    private final boolean remote;
    private final ShulkerPlanner<ItemStack> planner = new ShulkerPlanner<>(Stacks.INSTANCE);

    /**
     * @param allowed who may use Shulker Access now; the integrated host passes "the owner, not spectating"
     */
    public ShulkerEngine(Predicate<ServerPlayer> allowed, Logger log) {
        this(allowed, log, false);
    }

    public ShulkerEngine(Predicate<ServerPlayer> allowed, Logger log, boolean remote) {
        this.remote = remote;
        this.allowed = allowed;
        this.log = log;
    }

    @Override
    public boolean allowed(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isRemoved() && allowed.test(player);
    }

    @Override
    public boolean observations() {
        return remote;
    }

    /** SA3.4: both the integrated host (schema 1) and dedicated Fabric (schema 2) apply single-item transfers. */
    @Override
    public boolean singleTransfers() {
        return true;
    }

    @Override
    public boolean current(ServerPlayer player, Object token) {
        try {
            return valid(player, (Binding) token);
        } catch (RuntimeException incompatible) {
            log.warn("[{}] storage changed while observing", FEATURE, incompatible);
            return false;
        }
    }

    private boolean valid(ServerPlayer player, Binding binding) {
        return player.connection == binding.connection() && player.containerMenu == binding.menu()
                && !ShulkerAccessLimits.expired(binding.issued(), player.level().getServer().getTickCount())
                && binding.menu().getSlot(binding.slotIndex()) == binding.slot()
                && binding.unchanged() && binding.storage().sameStorage(VanillaStorage.resolve(player));
    }

    // ---- Token requests ----

    @Override
    public ShulkerDesk.Issue issue(ServerPlayer player, SaStateRequest request) {
        if (active) return ShulkerDesk.Issue.refuse(ShulkerStatus.DENIED, 0, 0);
        active = true;
        try {
            if (!allowed(player)) return ShulkerDesk.Issue.refuse(ShulkerStatus.DENIED, 0, 0);
            return issueChecked(player, request);
        } catch (RuntimeException failure) {
            log.warn("[{}] observation failed", FEATURE, failure);
            return ShulkerDesk.Issue.refuse(ShulkerStatus.UNAVAILABLE, 0, 0);
        } finally {
            active = false;
        }
    }

    private ShulkerDesk.Issue issueChecked(ServerPlayer player, SaStateRequest request) {
        AbstractContainerMenu menu = player.containerMenu;
        menu.broadcastChanges(); // flush pending changes before comparing the counter
        int stateId = menu.getStateId();
        if (menu.containerId != request.containerId() || !menu.stillValid(player)) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.STALE, 0, stateId);
        }
        if (!supportedParent(menu, player) || remote && !(menu instanceof ObservedMenu)) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.INVALID, ShulkerDetail.PARENT, stateId);
        }
        if (request.stateId() != stateId) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.STALE, 0, stateId);
        }
        Slot slot = boxSlot(menu, request.slot(), player);
        if (slot == null) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.INVALID, ShulkerDetail.SOURCE, stateId);
        }
        if (remote) {
            if (VanillaStorage.resolve(player) == null) {
                return ShulkerDesk.Issue.refuse(ShulkerStatus.INVALID, ShulkerDetail.PARENT, stateId);
            }
            menu.sendAllDataToRemote();
            stateId = menu.getStateId();
        }
        Binding binding = Binding.capture(player, menu, slot, request.slot());
        if (binding.storage() == null || !binding.storage().supports(request.slot())) {
            return ShulkerDesk.Issue.refuse(ShulkerStatus.INVALID, ShulkerDetail.PARENT, stateId);
        }
        if (!allowed(player) || !current(player, binding)) return ShulkerDesk.Issue.refuse(ShulkerStatus.STALE, 0, stateId);
        return new ShulkerDesk.Issue(ShulkerStatus.OK, 0, stateId, binding);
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

    /** One of the player's 36 storage slots (main inventory and hotbar), whatever the menu. */
    private static boolean playerStorage(Slot slot) {
        int i = slot.getContainerSlot();
        return slot.container instanceof Inventory && i >= 0 && i < Inventory.INVENTORY_SIZE;
    }

    /** Storage slots only: the player's inventory and a chest menu's container; never crafting, armor or results. */
    private static boolean storageSlot(AbstractContainerMenu menu, Slot slot) {
        if (slot.container instanceof Inventory) {
            int i = slot.getContainerSlot();
            return i >= 0 && i < Inventory.INVENTORY_SIZE;
        }
        return menu instanceof ChestMenu chest && slot.container == chest.getContainer();
    }

    private boolean active;

    @Override
    public ShulkerDesk.Outcome apply(ServerPlayer player, Object token, SaAction action) {
        if (active) return refuse(ShulkerStatus.DENIED, 0, 0);
        active = true;
        try {
            if (!allowed(player)) return refuse(ShulkerStatus.DENIED, 0, 0);
            return applyChecked(player, (Binding) token, action);
        } catch (RuntimeException failure) {
            log.warn("[{}] preflight failed", FEATURE, failure);
            return refuse(ShulkerStatus.UNAVAILABLE, 0, 0);
        } finally {
            active = false;
        }
    }

    private ShulkerDesk.Outcome applyChecked(ServerPlayer player, Binding binding, SaAction action) {
        AbstractContainerMenu menu = player.containerMenu;
        menu.broadcastChanges();
        int stateId = menu.getStateId();
        if (ShulkerAccessLimits.expired(binding.issued(), player.level().getServer().getTickCount())
                || player.connection != binding.connection() || menu != binding.menu() || !supportedParent(menu, player) || menu.containerId != action.containerId()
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
        if (ShulkerDesk.single(action)) {
            // SA3.4 single-item transfer (Q-SA33-1): the client names both endpoints; the player end must be one of
            // the player's own 36 storage slots in this menu (never the parent container, never the box).
            Slot end = action.other() < menu.slots.size() ? menu.getSlot(action.other()) : null;
            boolean out = action.op() == ShulkerOp.QUICK_MOVE_OUT;
            if (end == null || end == slot || !playerStorage(end) || !end.allowModification(player)
                    || !out && !end.mayPickup(player)) {
                return refuse(ShulkerStatus.INVALID, ShulkerDetail.SLOT, stateId);
            }
            if (!out) parentBefore.add(end.getItem());
            plan = planner.transferOne(inner, cursor, action.inner(), out, new Destination(action.other(), end));
        } else switch (action.op()) {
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
            // Also a single-item transfer out: its one change names the destination's stack before.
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
        return write(player, menu, slot, binding, newBox, plan);
    }

    private ShulkerDesk.Outcome write(ServerPlayer player, AbstractContainerMenu menu, Slot slot, Binding binding,
            ItemStack newBox, Plan<ItemStack> plan) {
        int[] indices = new int[1 + plan.parent().size()];
        ItemStack[] values = new ItemStack[indices.length];
        indices[0] = binding.slotIndex();
        values[0] = newBox;
        if (!slot.mayPlace(newBox) || slot.getMaxStackSize(newBox) < 1 || !slot.allowModification(player)) {
            return refuse(ShulkerStatus.INVALID, ShulkerDetail.SOURCE, menu.getStateId());
        }
        int n = 1;
        for (var change : plan.parent()) {
            Slot target = menu.getSlot(change.index());
            ItemStack proposed = change.after();
            if (!binding.storage().supports(change.index()) || !target.allowModification(player)
                    || !target.mayPickup(player) || !ItemStack.matches(target.getItem(), change.before())
                    || !proposed.isEmpty() && (!target.mayPlace(proposed)
                            || proposed.getCount() > Math.min(proposed.getMaxStackSize(), target.getMaxStackSize(proposed)))) {
                return refuse(ShulkerStatus.INVALID, ShulkerDetail.SLOT, menu.getStateId());
            }
            indices[n] = change.index();
            values[n++] = proposed.copy();
        }
        ItemStack carried = plan.cursor().copy();
        ItemStack[] expected = new ItemStack[n];
        for (int i = 0; i < n; i++) expected[i] = values[i].copy();
        ItemStack expectedCursor = carried.copy();
        binding.storage().prepareSave(player, indices);
        if (!menu.stillValid(player) || !allowed(player)) return refuse(ShulkerStatus.DENIED, 0, menu.getStateId());
        VanillaStorage current = VanillaStorage.resolve(player);
        if (!binding.storage().sameStorage(current) || !binding.unchanged() || player.containerMenu != menu) {
            return refuse(ShulkerStatus.STALE, 0, menu.getStateId());
        }
        Fault injected = fault;
        int abortAt = switch (injected) {
            case NONE, NOTIFICATION -> -1;
            case BEFORE -> 0;
            case BETWEEN_WRITES, ROLLBACK -> 1;
            case SECOND -> 2;
            case THIRD -> 3;
            case CURSOR -> n;
            case READ_BACK, RESTORE_BEFORE, RESTORE_AFTER -> n + 1;
        };
        if (!current.publish(indices, values, carried, abortAt)) {
            if (injected == Fault.ROLLBACK) return fault(menu);
            return refuse(ShulkerStatus.UNAVAILABLE, 0, menu.getStateId());
        }
        // Commit point. Never restore after a dirty hook, listener or packet can have observed the state.
        try {
            current.changed(indices);
            menu.broadcastChanges();
            if (remote) menu.sendAllDataToRemote();
            Binding next = Binding.capture(player, menu, slot, binding.slotIndex());
            if (!current.sameStorage(next.storage()) || player.containerMenu != menu || !allowed(player)
                    || !ItemStack.matches(menu.getCarried(), expectedCursor)) return fault(menu);
            for (int i = 0; i < indices.length; i++) {
                ItemStack actual = menu.getSlot(indices[i]).getItem();
                if (actual != values[i] || !ItemStack.matches(actual, expected[i])) return fault(menu);
            }
            return new ShulkerDesk.Outcome(ShulkerStatus.OK, 0, menu.getStateId(), next);
        } catch (RuntimeException failure) {
            log.error("[{}] notification after commit failed", FEATURE, failure);
            return fault(menu);
        }
    }

    private ShulkerDesk.Outcome fault(AbstractContainerMenu menu) {
        try {
            menu.sendAllDataToRemote();
        } catch (RuntimeException failure) {
            log.error("[{}] full resynchronization failed", FEATURE);
        }
        return refuse(ShulkerStatus.FAULT, 0, menu.getStateId());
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
