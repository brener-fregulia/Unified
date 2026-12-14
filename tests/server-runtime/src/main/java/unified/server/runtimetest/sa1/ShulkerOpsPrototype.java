package unified.server.runtimetest.sa1;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/**
 * SA1 (docs/qol/specifications/shulker-access-v1.md): DEVELOPMENT-ONLY prototype of the Shulker Access operation engine
 * on a vanilla server menu. Never part of a distributed artifact (it lives in :tests:server-runtime). Runs on the server
 * thread only. It exists to verify the safety model at run time: opaque server-issued tokens bound to connection,
 * session, menu object and generation, source slot and the exact source stack; one-call validate-plan-check-apply with
 * conservation and rollback; vanilla synchronization through {@link AbstractContainerMenu#broadcastChanges()}.
 */
public final class ShulkerOpsPrototype {
    public enum Status { OK, STALE, DENIED, INVALID, UNAVAILABLE }

    /** Where an injected failure happens (tests only): after the box write, before the cursor write. */
    public static volatile boolean failBetweenWrites;

    private static final AtomicLong GENERATIONS = new AtomicLong();
    private static final Map<AbstractContainerMenu, Long> MENU_GENERATION = new WeakHashMap<>();
    private static final Map<Long, Token> TOKENS = new HashMap<>();
    private static final int MAX_TOKENS_PER_PLAYER = 8;
    /** Token lifetime in game ticks (30 s); tests shorten it to observe expiry. */
    public static volatile int tokenTicks = 600;

    /** Everything a token is bound to. The token value itself is random and carries no information. */
    record Token(long value, Object connection, long session, AbstractContainerMenu menu, long generation,
            int containerId, int slot, ItemStack sourceObject, ItemStack sourceCopy, int stateId, long expires) {
    }

    public record Result(Status status, long nextToken, String detail) {
        static Result of(Status status, String detail) {
            return new Result(status, 0, detail);
        }
    }

    private ShulkerOpsPrototype() {
    }

    static long generation(AbstractContainerMenu menu) {
        return MENU_GENERATION.computeIfAbsent(menu, m -> GENERATIONS.incrementAndGet());
    }

    public static boolean isShulker(ItemStack stack) {
        return stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock;
    }

    /** STATE: issues a token for the box at {@code slot} of the player's open menu, or 0 when not eligible. */
    public static long issue(ServerPlayer player, long session, int slot) {
        AbstractContainerMenu menu = player.containerMenu;
        if (slot < 0 || slot >= menu.slots.size() || !menu.stillValid(player)) return 0;
        ItemStack stack = menu.slots.get(slot).getItem();
        if (!isShulker(stack) || stack.getCount() != 1 || stack.has(DataComponents.CONTAINER_LOOT)) return 0;
        long now = player.level().getGameTime();
        TOKENS.values().removeIf(t -> t.expires < now);
        long owned = TOKENS.values().stream().filter(t -> t.connection == player.connection).count();
        if (owned >= MAX_TOKENS_PER_PLAYER) {
            TOKENS.values().stream().filter(t -> t.connection == player.connection)
                    .min((a, b) -> Long.compare(a.expires, b.expires)).ifPresent(t -> TOKENS.remove(t.value));
        }
        long value;
        do {
            value = ThreadLocalRandom.current().nextLong() & Long.MAX_VALUE;
        } while (value == 0 || TOKENS.containsKey(value));
        TOKENS.put(value, new Token(value, player.connection, session, menu, generation(menu), menu.containerId, slot,
                stack, stack.copy(), menu.getStateId(), now + tokenTicks));
        return value;
    }

    public static int liveTokens() {
        return TOKENS.size();
    }

    /** Every binding, in order; the first failure decides. Tokens are single-use: success consumes it. */
    static Object validate(ServerPlayer player, long session, long value) {
        Token t = TOKENS.get(value);
        if (t == null) return Result.of(Status.STALE, "unknown token");
        if (t.connection != player.connection || t.session != session) return Result.of(Status.STALE, "other session");
        if (t.expires < player.level().getGameTime()) return Result.of(Status.STALE, "expired");
        AbstractContainerMenu menu = player.containerMenu;
        if (menu != t.menu || generation(menu) != t.generation || menu.containerId != t.containerId) {
            return Result.of(Status.STALE, "menu changed");
        }
        if (!menu.stillValid(player)) return Result.of(Status.STALE, "menu no longer valid");
        ItemStack now = menu.slots.get(t.slot).getItem();
        if (now != t.sourceObject) return Result.of(Status.STALE, "source stack replaced or moved");
        if (!ItemStack.matches(now, t.sourceCopy)) return Result.of(Status.STALE, "source contents changed");
        return t;
    }

    /** EXTRACT inner slot → empty cursor (whole stack). */
    public static Result extractToCursor(ServerPlayer player, long session, long token, int inner) {
        Object v = validate(player, session, token);
        if (v instanceof Result r) return r;
        Token t = (Token) v;
        AbstractContainerMenu menu = player.containerMenu;
        if (inner < 0 || inner > 26) return Result.of(Status.INVALID, "inner slot");
        if (!menu.getCarried().isEmpty()) return Result.of(Status.INVALID, "cursor not empty");
        NonNullList<ItemStack> contents = contents(t.sourceObject);
        ItemStack moved = contents.get(inner);
        if (moved.isEmpty()) return Result.of(Status.INVALID, "empty inner slot");
        contents.set(inner, ItemStack.EMPTY);
        return apply(player, session, t, contents, moved.copy());
    }

    /** INSERT whole cursor → inner slot (empty or same item, within stack limits). */
    public static Result insertFromCursor(ServerPlayer player, long session, long token, int inner) {
        Object v = validate(player, session, token);
        if (v instanceof Result r) return r;
        Token t = (Token) v;
        AbstractContainerMenu menu = player.containerMenu;
        ItemStack cursor = menu.getCarried();
        if (inner < 0 || inner > 26 || cursor.isEmpty()) return Result.of(Status.INVALID, "inner slot or cursor");
        if (!cursor.getItem().canFitInsideContainerItems()) return Result.of(Status.DENIED, "not allowed in a box");
        NonNullList<ItemStack> contents = contents(t.sourceObject);
        ItemStack there = contents.get(inner);
        int limit = Math.min(cursor.getMaxStackSize(), 99);
        ItemStack newCursor;
        if (there.isEmpty()) {
            int n = Math.min(limit, cursor.getCount());
            contents.set(inner, cursor.copyWithCount(n));
            newCursor = cursor.copyWithCount(cursor.getCount() - n);
        } else if (ItemStack.isSameItemSameComponents(there, cursor)) {
            int n = Math.min(limit - there.getCount(), cursor.getCount());
            if (n <= 0) return Result.of(Status.INVALID, "inner slot full");
            contents.set(inner, there.copyWithCount(there.getCount() + n));
            newCursor = cursor.copyWithCount(cursor.getCount() - n);
        } else {
            return Result.of(Status.INVALID, "different item in inner slot");
        }
        return apply(player, session, t, contents, newCursor);
    }

    static NonNullList<ItemStack> contents(ItemStack box) {
        NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
        return list;
    }

    /** Conservation check, then two writes (box, cursor) with rollback on any failure, then vanilla broadcast. */
    private static Result apply(ServerPlayer player, long session, Token t, NonNullList<ItemStack> newContents,
            ItemStack newCursor) {
        AbstractContainerMenu menu = player.containerMenu;
        Slot slot = menu.slots.get(t.slot);
        ItemStack beforeBox = slot.getItem();
        ItemStack beforeCursor = menu.getCarried();
        ItemStack newBox = beforeBox.copy();
        newBox.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(newContents));
        List<ItemStack> before = new ArrayList<>(contents(beforeBox));
        before.add(beforeCursor);
        List<ItemStack> after = new ArrayList<>(newContents);
        after.add(newCursor);
        if (!Conservation.equal(before, after)) return Result.of(Status.INVALID, "conservation check failed");
        if (!Conservation.sameExceptContainer(beforeBox, newBox)) return Result.of(Status.INVALID, "box components");
        TOKENS.remove(t.value);
        try {
            slot.set(newBox);
            if (failBetweenWrites) throw new IllegalStateException("injected failure between writes");
            menu.setCarried(newCursor);
        } catch (RuntimeException e) {
            slot.set(beforeBox);
            menu.setCarried(beforeCursor);
            menu.broadcastChanges();
            return Result.of(Status.UNAVAILABLE, "rolled back: " + e.getMessage());
        }
        menu.broadcastChanges();
        return new Result(Status.OK, issue(player, session, t.slot), "ok");
    }

    /** Item totals keyed by item and full components; order-independent. */
    public static final class Conservation {
        private Conservation() {
        }

        /** Same multiset of (item + full components, total count), whatever the order or the stack split. */
        public static boolean equal(List<ItemStack> a, List<ItemStack> b) {
            List<ItemStack> x = aggregate(a);
            List<ItemStack> y = aggregate(b);
            if (x.size() != y.size()) return false;
            for (ItemStack s : x) {
                if (y.stream().noneMatch(t -> ItemStack.isSameItemSameComponents(s, t) && s.getCount() == t.getCount())) {
                    return false;
                }
            }
            return true;
        }

        /** One stack per distinct item + components, its count the total (may exceed the stack size). */
        static List<ItemStack> aggregate(List<ItemStack> stacks) {
            List<ItemStack> out = new ArrayList<>();
            for (ItemStack s : stacks) {
                if (s.isEmpty()) continue;
                ItemStack match = null;
                for (ItemStack o : out) {
                    if (ItemStack.isSameItemSameComponents(o, s)) {
                        match = o;
                        break;
                    }
                }
                if (match == null) {
                    out.add(s.copyWithCount(s.getCount()));
                } else {
                    match.setCount(match.getCount() + s.getCount());
                }
            }
            return out;
        }

        /** For reports: item id and total count per distinct stack, in first-seen order. */
        public static List<String> totals(List<ItemStack> stacks) {
            List<String> out = new ArrayList<>();
            for (ItemStack s : aggregate(stacks)) out.add(s.getItem() + "x" + s.getCount() + "#" + s.getComponents().hashCode());
            out.sort(null);
            return out;
        }

        static boolean sameExceptContainer(ItemStack a, ItemStack b) {
            ItemStack x = a.copy();
            ItemStack y = b.copy();
            x.remove(DataComponents.CONTAINER);
            y.remove(DataComponents.CONTAINER);
            return ItemStack.matches(x, y);
        }
    }
}
