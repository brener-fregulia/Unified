package unified.server.paper.shulker;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import unified.server.common.shulker.ShulkerEngine;

/**
 * The Paper {@link ShulkerEngine.Host} (SA4). Fabric advances a menu's observation generation from a Mixin; Paper has
 * no Mixins, so the same signal comes from what Paper itself offers:
 *
 * <ul>
 *   <li>a vanilla {@link ContainerListener} on each observed menu ({@code addSlotListener}): vanilla calls it exactly
 *       where the Fabric Mixin counts, when {@code broadcastChanges} finds a slot that differs from what it last sent;
 *   <li>Bukkit's click, drag, open and close events, which Paper fires for every serverbound click packet, including
 *       clicks the client predicted correctly (no state-id advance) and creative clicks.
 * </ul>
 *
 * <p>Carried-stack changes that are neither a click nor a slot change (a plugin calling {@code setItemOnCursor}) have
 * no Paper hook. The engine compares the cursor semantically at every tick ({@code ShulkerDesk.refresh}) and before
 * every write, so such a change still invalidates a revision unless it is undone within the same tick.
 *
 * <p>{@link #parent} adds Paper's own rule: the menu must be one the player opened through the game. A menu that a
 * plugin opened with {@code HumanEntity.openInventory} (remote chests, virtual or read-only viewers, {@code /invsee},
 * {@code /enderchest}) has {@code checkReachable == false} and is refused before any write.
 *
 * <p>{@link #permit} fires {@link UnifiedShulkerAccessEvent} (Q-SA6). Main thread only.
 */
final class PaperMenus implements ShulkerEngine.Host, Listener {
    /** Identity keys: menus do not override equals. Weak: a closed menu is forgotten with its last reference. */
    private final Map<AbstractContainerMenu, Counter> generations = new WeakHashMap<>();

    private static final class Counter implements ContainerListener {
        long value;

        @Override
        public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack) {
            value++;
        }

        @Override
        public void dataChanged(AbstractContainerMenu menu, int index, int value) {
            this.value++;
        }
    }

    @Override
    public long generation(AbstractContainerMenu menu) {
        Counter counter = generations.get(menu);
        return counter == null ? -1 : counter.value;
    }

    @Override
    public boolean observed(AbstractContainerMenu menu) {
        generations.computeIfAbsent(menu, m -> {
            Counter counter = new Counter();
            m.addSlotListener(counter);
            return counter;
        });
        return true;
    }

    @Override
    public boolean parent(ServerPlayer player, AbstractContainerMenu menu) {
        return menu.checkReachable;
    }

    @Override
    public boolean permit(ServerPlayer player, java.util.function.Supplier<ShulkerEngine.Proposal> planned) {
        // Without listeners the event could change nothing: skip building its copies.
        if (UnifiedShulkerAccessEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        ShulkerEngine.Proposal proposal = planned.get();
        List<Integer> slots = new ArrayList<>();
        for (int index : proposal.slots()) slots.add(index == proposal.offhandIndex() ? -1 : index);
        var event = new UnifiedShulkerAccessEvent(player.getBukkitEntity(), proposal.menu().getBukkitView(),
                proposal.source(), proposal.op() == null ? "SPREAD" : proposal.op().name(), slots,
                proposal.before().stream().map(CraftItemStack::asBukkitCopy).toList(),
                proposal.after().stream().map(CraftItemStack::asBukkitCopy).toList(),
                CraftItemStack.asBukkitCopy(proposal.cursorBefore()), CraftItemStack.asBukkitCopy(proposal.cursorAfter()));
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    private void advance(HumanEntity who) {
        if (!(who instanceof CraftPlayer player)) return;
        Counter counter = generations.get(player.getHandle().containerMenu);
        if (counter != null) counter.value++;
        counter = generations.get(player.getHandle().inventoryMenu);
        if (counter != null) counter.value++;
    }

    // Lowest priority and cancelled events too: the click packet arrived whatever another plugin decides about it.
    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        advance(event.getWhoClicked());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        advance(event.getWhoClicked());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onOpen(InventoryOpenEvent event) {
        advance(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        advance(event.getPlayer());
    }

    /** Detaching: removes every listener this host added, so nothing of it stays in a live menu. */
    void close() {
        generations.forEach((menu, counter) -> menu.removeSlotListener(counter));
        generations.clear();
    }
}
