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
import unified.protocol.message.Message.SaSpread;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.server.SaProfile;
import unified.protocol.server.ShulkerDesk;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerDetail;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerPlanner;
import unified.protocol.shulker.ShulkerPlanner.Plan;
import unified.protocol.shulker.ShulkerStatus;
import unified.server.common.era.ContainerSlots;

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

    /**
     * SA4: what differs between the server platforms that run this one engine. The engine itself (validation,
     * planning, conservation, callback-free publication) never changes per platform.
     */
    public interface Host {
        /** The menu's observation generation: it advances on every change the client could observe. */
        long generation(AbstractContainerMenu menu);

        /** Whether {@link #generation} is tracked for {@code menu}; schema 2 never issues a revision otherwise. */
        boolean observed(AbstractContainerMenu menu);

        /** Platform-specific parent conditions, checked with the vanilla whitelist (Paper: a menu the player opened). */
        default boolean parent(ServerPlayer player, AbstractContainerMenu menu) {
            return true;
        }

        /**
         * Asks the platform's listeners before anything is written (Q-SA6: Paper's cancellable event). False refuses
         * with {@code DENIED}. Whatever listeners do, the engine revalidates every relevant state afterwards.
         */
        default boolean permit(ServerPlayer player, java.util.function.Supplier<Proposal> proposal) {
            return true;
        }
    }

    /**
     * SA4: one planned write, offered to {@link Host#permit}: the source box's raw slot, the operation ({@code null}
     * for an even split), each affected slot (the offhand as {@code offhandIndex}) with copies of its stack before and
     * after, and copies of the cursor before and after. Never the live stacks.
     */
    public record Proposal(AbstractContainerMenu menu, int source, ShulkerOp op, int[] slots, List<ItemStack> before,
            List<ItemStack> after, ItemStack cursorBefore, ItemStack cursorAfter, int offhandIndex) {
    }

    /** Fabric: the Mixin-maintained generation ({@link ObservedMenu}), no extra parent rule, no event. */
    public static final Host FABRIC = new Host() {
        @Override
        public long generation(AbstractContainerMenu menu) {
            return menu instanceof ObservedMenu observed ? observed.unified$observationGeneration() : 0;
        }

        @Override
        public boolean observed(AbstractContainerMenu menu) {
            return menu instanceof ObservedMenu;
        }
    };

    /** SA4: whether every storage primitive this engine publishes through resolved on this runtime. */
    public static boolean storageAvailable() {
        return VanillaStorage.available();
    }

    /** What a token stands for. */
    private record Binding(AbstractContainerMenu menu, Slot slot, int slotIndex, ItemStack source,
            List<ItemStack> slots, ItemStack cursor, int issued, VanillaStorage storage, Object connection, long epoch,
            Inventory inventory, ItemStack offhand, Host host) {
        static Binding capture(Host host, ServerPlayer player, AbstractContainerMenu menu, Slot slot, int index) {
            return new Binding(menu, slot, index, slot.getItem(),
                    menu.slots.stream().map(s -> s.getItem().copy()).toList(),
                    menu.getCarried().copy(), player.level().getServer().getTickCount(), VanillaStorage.resolve(player),
                    player.connection, host.generation(menu), player.getInventory(),
                    player.getInventory().getItem(Inventory.SLOT_OFFHAND).copy(), host);
        }

        /** The menu's slots, the cursor and (SA3.5) the offhand, which a chest menu does not show, as observed. */
        boolean unchanged() {
            if (epoch != host.generation(menu) || menu.slots.size() != slots.size() || slot.getItem() != source
                    || !ItemStack.matches(menu.getCarried(), cursor)
                    || !ItemStack.matches(inventory.getItem(Inventory.SLOT_OFFHAND), offhand)) return false;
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
    /** SA4.1 development profile: when the current write's planning began (0 when the profile is off). */
    private long planStarted;
    private final Host host;

    /**
     * @param allowed who may use Shulker Access now; the integrated host passes "the owner, not spectating"
     */
    public ShulkerEngine(Predicate<ServerPlayer> allowed, Logger log) {
        this(allowed, log, false);
    }

    public ShulkerEngine(Predicate<ServerPlayer> allowed, Logger log, boolean remote) {
        this(allowed, log, remote, FABRIC);
    }

    /** SA4: the same engine on another server platform ({@link Host}). */
    public ShulkerEngine(Predicate<ServerPlayer> allowed, Logger log, boolean remote, Host host) {
        this.host = host;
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

    /** SA3.5: hotbar and offhand swaps (Q-SA34-2), on both hosts. */
    @Override
    public boolean playerSwaps() {
        return true;
    }

    /** SA3.5: the atomic even split (Q-SA34-2), on both hosts. */
    @Override
    public boolean spreads() {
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
            long observing = SaProfile.start();
            ShulkerDesk.Issue issue = issueChecked(player, request);
            SaProfile.end(SaProfile.Section.OBSERVE, observing);
            return issue;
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
        if (!supportedParent(menu, player) || !host.parent(player, menu) || remote && !host.observed(menu)) {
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
        Binding binding = Binding.capture(host, player, menu, slot, request.slot());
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
                || ContainerSlots.count(stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY))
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

    /**
     * The checks every write shares: the token's menu, slot, connection and lifetime; the observed state id and cursor;
     * an accessible box; nothing changed since the observation. Null when they pass, else the refusal.
     */
    private ShulkerDesk.Outcome preflight(ServerPlayer player, Binding binding, int containerId, int slotIndex,
            int observedState, int observedCursor) {
        long started = SaProfile.start();
        ShulkerDesk.Outcome refused = preflightChecked(player, binding, containerId, slotIndex, observedState,
                observedCursor);
        SaProfile.end(SaProfile.Section.PREFLIGHT, started);
        planStarted = SaProfile.start();
        return refused;
    }

    private ShulkerDesk.Outcome preflightChecked(ServerPlayer player, Binding binding, int containerId, int slotIndex,
            int observedState, int observedCursor) {
        AbstractContainerMenu menu = player.containerMenu;
        menu.broadcastChanges();
        int stateId = menu.getStateId();
        if (ShulkerAccessLimits.expired(binding.issued(), player.level().getServer().getTickCount())
                || player.connection != binding.connection() || menu != binding.menu() || !supportedParent(menu, player)
                || !host.parent(player, menu)
                || menu.containerId != containerId
                || slotIndex != binding.slotIndex() || slotIndex >= menu.slots.size()
                || menu.getSlot(slotIndex) != binding.slot()
                || !menu.stillValid(player)) {
            return refuse(ShulkerStatus.STALE, 0, stateId);
        }
        if (observedState != stateId
                || observedCursor != CursorDigest.of(menu.getCarried(), CursorDigest.server(player))) {
            return refuse(ShulkerStatus.STALE, 0, stateId);
        }
        Slot slot = boxSlot(menu, slotIndex, player);
        if (slot == null || !binding.unchanged()) {
            return refuse(ShulkerStatus.STALE, 0, stateId);
        }
        return null;
    }

    private ShulkerDesk.Outcome applyChecked(ServerPlayer player, Binding binding, SaAction action) {
        ShulkerDesk.Outcome refused = preflight(player, binding, action.containerId(), action.slot(), action.stateId(),
                action.cursor());
        if (refused != null) return refused;
        AbstractContainerMenu menu = player.containerMenu;
        int stateId = menu.getStateId();
        Slot slot = menu.getSlot(action.slot());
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
        } else if (action.op() == ShulkerOp.SWAP_PLAYER) {
            // SA3.5 (Q-SA34-2): vanilla's number-key or offhand-key swap. The player end is the hotbar slot the button
            // names, found in this menu, or the offhand (no menu slot in a chest menu): never the box's own slot.
            Destination end = swapEnd(menu, slot, binding, action.other(), player);
            if (end == null) {
                return refuse(ShulkerStatus.INVALID, ShulkerDetail.SLOT, stateId);
            }
            plan = planner.swapPlayer(inner, cursor, action.inner(), end);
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
        if (action.op() == ShulkerOp.QUICK_MOVE_OUT || action.op() == ShulkerOp.SWAP_PLAYER) {
            // Also a single-item transfer out and a swap: each change names its slot's stack before, which write()
            // checks against the live slot.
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
        return write(player, menu, slot, binding, newBox, plan, action.op());
    }

    /**
     * SA3.5 hotbar or offhand end of a swap: button 0-8 names the hotbar slot (the player's container slot of that
     * index, which must be one of the menu's storage slots and supported by the storage), 40 the offhand (the storage's
     * virtual offhand cell, with the inventory menu's slot rules). Null when it cannot be used.
     */
    private static Destination swapEnd(AbstractContainerMenu menu, Slot box, Binding binding, int button,
            ServerPlayer player) {
        Inventory inventory = player.getInventory();
        if (button == ShulkerAccessLimits.OFFHAND_BUTTON) {
            int index = binding.storage().offhandIndex();
            Slot offhand = player.inventoryMenu.getSlot(InventoryMenu.SHIELD_SLOT);
            return binding.storage().supports(index) && offhand.container == inventory
                    && offhand.getContainerSlot() == Inventory.SLOT_OFFHAND && offhand.allowModification(player)
                    && offhand.mayPickup(player) ? new Destination(index, offhand) : null;
        }
        if (button < 0 || button >= ShulkerAccessLimits.HOTBAR) return null;
        for (int i = 0; i < menu.slots.size(); i++) {
            Slot s = menu.getSlot(i);
            if (s.container == inventory && s.getContainerSlot() == button) {
                return s == box || !playerStorage(s) || !binding.storage().supports(i) || !s.allowModification(player)
                        || !s.mayPickup(player) ? null : new Destination(i, s);
            }
        }
        return null;
    }

    @Override
    public ShulkerDesk.Outcome spread(ServerPlayer player, Object token, SaSpread spread) {
        if (active) return refuse(ShulkerStatus.DENIED, 0, 0);
        active = true;
        try {
            if (!allowed(player)) return refuse(ShulkerStatus.DENIED, 0, 0);
            return spreadChecked(player, (Binding) token, spread);
        } catch (RuntimeException failure) {
            log.warn("[{}] preflight failed", FEATURE, failure);
            return refuse(ShulkerStatus.UNAVAILABLE, 0, 0);
        } finally {
            active = false;
        }
    }

    /**
     * SA3.5 even split (Q-SA34-2): one plan over the named cells and player slots, checked for conservation and
     * limits, then the same single publication as every other write: all of it or nothing, never a sequence of
     * vanilla clicks and never a partial placement.
     */
    private ShulkerDesk.Outcome spreadChecked(ServerPlayer player, Binding binding, SaSpread spread) {
        ShulkerDesk.Outcome refused = preflight(player, binding, spread.containerId(), spread.slot(), spread.stateId(),
                spread.cursor());
        if (refused != null) return refused;
        AbstractContainerMenu menu = player.containerMenu;
        int stateId = menu.getStateId();
        Slot slot = menu.getSlot(spread.slot());
        List<Integer> cells = new ArrayList<>();
        for (int i = 0; i < ShulkerAccessLimits.SLOTS; i++) {
            if ((spread.cellMask() & 1 << i) != 0) cells.add(i);
        }
        List<Destination> players = new ArrayList<>();
        for (int index : spread.players()) {
            Slot end = index < menu.slots.size() ? menu.getSlot(index) : null;
            // Only the player's own 36 storage slots of this menu: never the parent container, the box or a hidden slot.
            if (end == null || end == slot || !playerStorage(end) || !binding.storage().supports(index)
                    || !end.allowModification(player) || !end.isActive()) {
                return refuse(ShulkerStatus.INVALID, ShulkerDetail.SLOT, stateId);
            }
            players.add(new Destination(index, end));
        }
        ItemStack box = slot.getItem();
        List<ItemStack> inner = contents(box);
        ItemStack cursor = menu.getCarried();
        Plan<ItemStack> plan = planner.spread(inner, cursor, cells, players);
        if (!plan.ok()) {
            return refuse(ShulkerStatus.INVALID, plan.detail(), stateId);
        }
        List<ItemStack> before = new ArrayList<>(inner);
        before.add(cursor);
        before.addAll(plan.parent().stream().map(ShulkerPlanner.ParentChange::before).toList());
        List<ItemStack> after = new ArrayList<>(plan.inner());
        after.add(plan.cursor());
        after.addAll(plan.parent().stream().map(ShulkerPlanner.ParentChange::after).toList());
        if (!planner.conserves(before, after) || !planner.withinLimits(plan)) {
            log.error("[{}] refused a spread that does not conserve items or respects no limit", FEATURE);
            return refuse(ShulkerStatus.INVALID, ShulkerDetail.OP, stateId);
        }
        ItemStack newBox = box.copy();
        newBox.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(plan.inner()));
        return write(player, menu, slot, binding, newBox, plan, null);
    }

    private ShulkerDesk.Outcome write(ServerPlayer player, AbstractContainerMenu menu, Slot slot, Binding binding,
            ItemStack newBox, Plan<ItemStack> plan, ShulkerOp op) {
        int[] indices = new int[1 + plan.parent().size()];
        ItemStack[] values = new ItemStack[indices.length];
        indices[0] = binding.slotIndex();
        values[0] = newBox;
        if (!slot.mayPlace(newBox) || slot.getMaxStackSize(newBox) < 1 || !slot.allowModification(player)) {
            return refuse(ShulkerStatus.INVALID, ShulkerDetail.SOURCE, menu.getStateId());
        }
        int n = 1;
        int offhand = binding.storage().offhandIndex();
        boolean offhandChanged = false;
        for (var change : plan.parent()) {
            boolean virtual = change.index() == offhand;
            offhandChanged |= virtual;
            // The offhand has no slot in a chest menu: the inventory menu's slot rules over the player's inventory apply.
            Slot target = virtual ? player.inventoryMenu.getSlot(InventoryMenu.SHIELD_SLOT)
                    : menu.getSlot(change.index());
            ItemStack proposed = change.after();
            ItemStack live = virtual ? binding.storage().stack(offhand) : target.getItem();
            if (!binding.storage().supports(change.index()) || live == null || !target.allowModification(player)
                    || !target.mayPickup(player) || !ItemStack.matches(live, change.before())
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
        // Q-SA6 (SA4): the platform's listeners see copies of the planned change before anything is written. Whatever
        // they do, everything below is checked again against the live state, so their changes refuse the write.
        // Built only when a host asks for it (Paper with listeners): no copies on Fabric's path.
        java.util.function.Supplier<Proposal> proposal = () -> {
            List<ItemStack> proposedBefore = new ArrayList<>();
            for (int index : indices) {
                ItemStack live = index == offhand ? binding.storage().stack(offhand) : menu.getSlot(index).getItem();
                proposedBefore.add(live == null ? ItemStack.EMPTY : live.copy());
            }
            return new Proposal(menu, binding.slotIndex(), op, indices.clone(), proposedBefore,
                    java.util.Arrays.stream(expected).map(ItemStack::copy).toList(), menu.getCarried().copy(),
                    expectedCursor.copy(), offhand);
        };
        SaProfile.end(SaProfile.Section.PLAN, planStarted);
        long phase = SaProfile.start();
        boolean permitted = host.permit(player, proposal);
        SaProfile.end(SaProfile.Section.PERMIT, phase);
        if (!permitted) return refuse(ShulkerStatus.DENIED, 0, menu.getStateId());
        phase = SaProfile.start();
        if (player.containerMenu != menu) return refuse(ShulkerStatus.STALE, 0, menu.getStateId());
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
        SaProfile.end(SaProfile.Section.REVALIDATE, phase);
        phase = SaProfile.start();
        boolean published = current.publish(indices, values, carried, abortAt);
        SaProfile.end(SaProfile.Section.PUBLISH, phase);
        if (!published) {
            if (injected == Fault.ROLLBACK) return fault(menu);
            return refuse(ShulkerStatus.UNAVAILABLE, 0, menu.getStateId());
        }
        // Commit point. Never restore after a dirty hook, listener or packet can have observed the state.
        try {
            phase = SaProfile.start();
            current.changed(indices);
            menu.broadcastChanges();
            SaProfile.end(SaProfile.Section.NOTIFY, phase);
            phase = SaProfile.start();
            if (remote) menu.sendAllDataToRemote();
            SaProfile.end(SaProfile.Section.RESYNC, phase);
            phase = SaProfile.start();
            Binding next = Binding.capture(host, player, menu, slot, binding.slotIndex());
            if (!current.sameStorage(next.storage()) || player.containerMenu != menu || !allowed(player)
                    || !ItemStack.matches(menu.getCarried(), expectedCursor)) return fault(menu);
            for (int i = 0; i < indices.length; i++) {
                ItemStack actual = indices[i] == offhand ? player.getInventory().getItem(Inventory.SLOT_OFFHAND)
                        : menu.getSlot(indices[i]).getItem();
                if (actual != values[i] || !ItemStack.matches(actual, expected[i])) return fault(menu);
            }
            if (offhandChanged && menu != player.inventoryMenu) {
                // A chest menu never synchronizes the offhand (vanilla broadcasts only the open menu): tell the owner,
                // as vanilla's own inventory slot packet does. The inventory menu's offhand slot syncs by itself.
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket(
                        Inventory.SLOT_OFFHAND, player.getInventory().getItem(Inventory.SLOT_OFFHAND).copy()));
            }
            SaProfile.end(SaProfile.Section.READBACK, phase);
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
