package unified.server.runtimetest.sa2;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * SA5: why dropping from a shown Shulker Box stays at its safety gate, as executable counterexamples on a real Fabric
 * server (docs/qa/sa5.md). Nothing here is product code: it runs vanilla's own drop with a third-party listener on
 * Fabric's public {@code ENTITY_LOAD} event, and records what a caller could observe.
 */
final class DropBoundary {
    private static final int COUNT = 7;
    private static Consumer<ItemEntity> listener;
    private static boolean registered;

    /** What the caller of a drop can see, and the items that really exists afterwards. */
    private record Seen(String caller, int total) {
    }

    private DropBoundary() {
    }

    static List<String> failures(ServerPlayer p, Consumer<String> log) {
        if (!registered) {
            registered = true;
            ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
                if (listener != null && entity instanceof ItemEntity item && item.getItem().is(Items.HEART_OF_THE_SEA)) {
                    listener.accept(item);
                }
            });
        }
        List<String> failed = new ArrayList<>();
        // Removal first, then vanilla's own drop.
        Seen plain = drop(p, null);
        Seen discarded = drop(p, ItemEntity::discard);
        Seen moved = drop(p, item -> {
            p.getInventory().add(item.getItem().copy());
            item.discard();
        });
        log.accept("SA5 drop plain " + plain + " discarded " + discarded + " moved " + moved);
        if (plain.total() != COUNT) failed.add("control: a plain drop conserves");
        if (discarded.total() != 0) failed.add("a listener that discards the entity loses the stack");
        if (moved.total() != COUNT) failed.add("a listener that moves the stack conserves it");
        if (!discarded.caller().equals(moved.caller())) {
            failed.add("the caller cannot tell lost from moved: " + discarded.caller() + " / " + moved.caller());
        }
        // So one answer to "removed" is wrong either way: giving the stack back after "moved" duplicates it.
        if (moved.total() + COUNT != 2 * COUNT) failed.add("give-back duplicates");

        // Spawn first, then removal: listeners see the items twice, and can keep both.
        int[] during = new int[1];
        p.containerMenu.setCarried(new ItemStack(Items.HEART_OF_THE_SEA, COUNT));
        listener = item -> during[0] = total(p) + (contains(p, item) ? 0 : item.getItem().getCount());
        ItemEntity early = p.drop(p.containerMenu.getCarried().copy(), true, Prediction.SERVER_ONLY);
        listener = null;
        log.accept("SA5 spawn first: a listener observed " + during[0] + " of " + COUNT);
        if (during[0] != 2 * COUNT) failed.add("spawn first shows the items twice: " + during[0]);
        clean(p, early);

        // A refused spawn: vanilla's drop ignores the result, which is only visible to who calls addFreshEntity.
        ItemEntity first = new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), new ItemStack(Items.HEART_OF_THE_SEA, 1));
        ItemEntity twin = new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), new ItemStack(Items.HEART_OF_THE_SEA, COUNT));
        twin.setUUID(first.getUUID());
        boolean added = p.level().addFreshEntity(first);
        boolean refused = !p.level().addFreshEntity(twin);
        log.accept("SA5 refused spawn: first " + added + ", twin refused " + refused + ", twin removed "
                + twin.isRemoved());
        if (!added || !refused || twin.isRemoved()) failed.add("a refused spawn leaves an ordinary-looking entity");
        clean(p, first);

        // The composite: vanilla's own click outside the window drops the cursor. Same loss, vanilla's own.
        for (boolean discard : new boolean[] {false, true}) {
            p.containerMenu.setCarried(new ItemStack(Items.HEART_OF_THE_SEA, COUNT));
            listener = discard ? ItemEntity::discard : null;
            p.containerMenu.clicked(AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, 0, ContainerInput.PICKUP, p);
            listener = null;
            int left = total(p);
            log.accept("SA5 vanilla click outside, discarding listener " + discard + ": " + left + " left");
            if (left != (discard ? 0 : COUNT)) failed.add("vanilla cursor drop, discard " + discard + ": " + left);
            clean(p, null);
        }
        return failed;
    }

    private static Seen drop(ServerPlayer p, Consumer<ItemEntity> on) {
        ItemStack stack = new ItemStack(Items.HEART_OF_THE_SEA, COUNT); // already removed from its cell
        listener = on;
        ItemEntity entity = p.drop(stack, true, Prediction.SERVER_ONLY);
        listener = null;
        Seen seen = new Seen(entity == null ? "null" : "entity removed=" + entity.isRemoved() + " item="
                + entity.getItem(), total(p));
        clean(p, entity);
        return seen;
    }

    private static List<ItemEntity> entities(ServerPlayer p) {
        return p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(16),
                e -> e.getItem().is(Items.HEART_OF_THE_SEA));
    }

    private static boolean contains(ServerPlayer p, ItemEntity item) {
        return entities(p).contains(item);
    }

    private static int total(ServerPlayer p) {
        int n = p.containerMenu.getCarried().is(Items.HEART_OF_THE_SEA) ? p.containerMenu.getCarried().getCount() : 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.HEART_OF_THE_SEA)) n += s.getCount();
        }
        for (ItemEntity e : entities(p)) n += e.getItem().getCount();
        return n;
    }

    private static void clean(ServerPlayer p, ItemEntity entity) {
        if (entity != null) entity.discard();
        entities(p).forEach(ItemEntity::discard);
        p.containerMenu.setCarried(ItemStack.EMPTY);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(Items.HEART_OF_THE_SEA)) p.getInventory().setItem(i, ItemStack.EMPTY);
        }
    }
}
