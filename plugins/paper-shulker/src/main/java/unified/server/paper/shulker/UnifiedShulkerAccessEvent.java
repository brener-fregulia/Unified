package unified.server.paper.shulker;

import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;

/**
 * Fired on the main thread before Unified Server Paper writes one Shulker Access operation (Q-SA6, SA4). It is not a
 * vanilla click and no {@code InventoryClickEvent} or {@code InventoryDragEvent} is synthesized for it: plugins that
 * protect inventories through those events must listen to this one to restrict Shulker Access.
 *
 * <p>Cancelling refuses the operation ({@code DENIED}); nothing is written. Every stack here is a copy: changing one
 * changes nothing. A listener that changes the live inventories instead makes the operation fail ({@code STALE}): the
 * engine checks the whole relevant state again after the listeners return.
 *
 * <p>Other plugins reach this class by declaring a dependency on {@code UnifiedServer} with {@code join-classpath}
 * (paper-plugin.yml).
 */
public final class UnifiedShulkerAccessEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final InventoryView view;
    private final int sourceSlot;
    private final String operation;
    private final List<Integer> slots;
    private final List<ItemStack> before;
    private final List<ItemStack> after;
    private final ItemStack cursorBefore;
    private final ItemStack cursorAfter;
    private boolean cancelled;

    UnifiedShulkerAccessEvent(Player player, InventoryView view, int sourceSlot, String operation, List<Integer> slots,
            List<ItemStack> before, List<ItemStack> after, ItemStack cursorBefore, ItemStack cursorAfter) {
        super(player);
        this.view = view;
        this.sourceSlot = sourceSlot;
        this.operation = operation;
        this.slots = List.copyOf(slots);
        this.before = before.stream().map(ItemStack::clone).toList();
        this.after = after.stream().map(ItemStack::clone).toList();
        this.cursorBefore = cursorBefore.clone();
        this.cursorAfter = cursorAfter.clone();
    }

    /** The open view the operation applies to (the player's own inventory view or a chest-like container). */
    public InventoryView getView() {
        return view;
    }

    /** The raw slot of the Shulker Box in {@link #getView()}. */
    public int getSourceSlot() {
        return sourceSlot;
    }

    /**
     * The operation: {@code EXTRACT}, {@code INSERT}, {@code SWAP}, {@code QUICK_MOVE_OUT}, {@code QUICK_MOVE_IN},
     * {@code SWAP_PLAYER} or {@code SPREAD}.
     */
    public String getOperation() {
        return operation;
    }

    /**
     * The raw slots of {@link #getView()} the operation writes, the box first. {@code -1} stands for the player's
     * offhand, which a chest view does not show.
     */
    public List<Integer> getSlots() {
        return slots;
    }

    /** Copies of the stacks in {@link #getSlots()} before the operation, in the same order. */
    public List<ItemStack> getBefore() {
        return before.stream().map(ItemStack::clone).toList();
    }

    /** Copies of the stacks in {@link #getSlots()} after the operation, in the same order. */
    public List<ItemStack> getAfter() {
        return after.stream().map(ItemStack::clone).toList();
    }

    public ItemStack getCursorBefore() {
        return cursorBefore.clone();
    }

    public ItemStack getCursorAfter() {
        return cursorAfter.clone();
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
