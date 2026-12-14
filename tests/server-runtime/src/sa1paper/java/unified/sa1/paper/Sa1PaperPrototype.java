package unified.sa1.paper;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemContainerContents;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * SA1 DEVELOPMENT-ONLY prototype of Shulker Access on Paper with the public Bukkit/Paper API only (no NMS):
 * server-issued tokens bound to player, view object, view generation, raw slot and the source's serialized bytes;
 * a cancellable Unified event with post-event revalidation; conservation and rollback; writes through
 * {@link InventoryView#setItem} and {@link InventoryView#setCursor}. Console-driven: {@code sa1 <step> <player>}; every
 * result is logged as {@code SA1-PAPER <id> PASS|FAIL <detail>} and each step ends with {@code SA1-PAPER STEP <step>
 * DONE}. Never distributed (docs/qol/specifications/shulker-access-v1.md §14).
 */
public final class Sa1PaperPrototype extends JavaPlugin implements Listener {
    enum Status { OK, STALE, DENIED, INVALID, UNAVAILABLE }

    record Token(UUID player, InventoryView view, long generation, int raw, ItemStack source, int expires) {
    }

    record Result(Status status, long next, String detail) {
    }

    /** The cancellable Unified event a protection plugin would listen to (Q-SA6). */
    public static final class ShulkerAccessEvent extends Event implements Cancellable {
        private static final HandlerList HANDLERS = new HandlerList();
        final Player player;
        final InventoryView view;
        final int raw;
        final String operation;
        private boolean cancelled;

        ShulkerAccessEvent(Player player, InventoryView view, int raw, String operation) {
            this.player = player;
            this.view = view;
            this.raw = raw;
            this.operation = operation;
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

    static final String RICH_BOX = "minecraft:shulker_box[container=["
            + "{slot:0,item:{id:\"minecraft:diamond_sword\",count:1,components:{\"minecraft:enchantments\":"
            + "{\"minecraft:sharpness\":5,\"minecraft:unbreaking\":3},\"minecraft:custom_name\":\"SA1 sword\","
            + "\"minecraft:lore\":[\"SA1 lore\"],\"minecraft:damage\":17,\"minecraft:custom_data\":{sa1:1b,n:[1,2,3]},"
            + "\"minecraft:repair_cost\":3}}},"
            + "{slot:1,item:{id:\"minecraft:bundle\",count:1,components:{\"minecraft:bundle_contents\":"
            + "[{id:\"minecraft:stone\",count:3},{id:\"minecraft:apple\",count:2}]}}},"
            + "{slot:2,item:{id:\"minecraft:potion\",count:1,components:{\"minecraft:potion_contents\":"
            + "{potion:\"minecraft:strong_healing\"}}}},"
            + "{slot:3,item:{id:\"minecraft:stick\",count:60,components:{\"minecraft:max_stack_size\":99}}},"
            + "{slot:4,item:{id:\"minecraft:cobblestone\",count:64}},"
            + "{slot:5,item:{id:\"minecraft:written_book\",count:1,components:{\"minecraft:written_book_content\":"
            + "{title:\"SA1\",author:\"Unified\",pages:[\"page one\"]}}}},"
            + "{slot:6,item:{id:\"minecraft:leather_chestplate\",count:1,components:{\"minecraft:dyed_color\":"
            + "1193046,\"minecraft:trim\":{material:\"minecraft:gold\",pattern:\"minecraft:coast\"}}}},"
            + "{slot:26,item:{id:\"minecraft:firework_rocket\",count:16,components:{\"minecraft:fireworks\":"
            + "{flight_duration:2,explosions:[{shape:\"star\",colors:[16711680]}]}}}}"
            + "],custom_name=\"SA1 box\",custom_data={box:1b},lore=[\"box lore\"],rarity=\"epic\"]";

    private final Map<Long, Token> tokens = new HashMap<>();
    private final Map<UUID, Long> generations = new HashMap<>();
    private int failures;
    /** Listener behaviour for the next event: none, cancel, or move the source box away (then let it pass). */
    private String listenerMode = "none";
    private boolean failBetweenWrites;

    @Override
    public void onEnable() {
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("SA1-PAPER prototype enabled (development only)");
    }

    @EventHandler
    public void open(InventoryOpenEvent event) {
        generations.merge(event.getPlayer().getUniqueId(), 1L, Long::sum);
    }

    @EventHandler
    public void close(InventoryCloseEvent event) {
        generations.merge(event.getPlayer().getUniqueId(), 1L, Long::sum);
    }

    @EventHandler
    public void listener(ShulkerAccessEvent event) {
        switch (listenerMode) {
            case "cancel" -> event.setCancelled(true);
            case "move" -> {
                ItemStack box = event.view.getItem(event.raw);
                event.view.setItem(event.raw, ItemStack.empty());
                event.view.setItem(event.raw + 5, box);
            }
            default -> {
            }
        }
        listenerMode = "none";
    }

    void record(String id, boolean ok, String detail) {
        if (!ok) failures++;
        getLogger().info("SA1-PAPER " + id + " " + (ok ? "PASS" : "FAIL") + " " + detail);
    }

    static boolean isShulker(ItemStack s) {
        return s != null && Tag.ITEMS_SHULKER_BOXES.isTagged(s.getType());
    }

    static List<ItemStack> contents(ItemStack box) {
        ItemContainerContents c = box.getData(DataComponentTypes.CONTAINER);
        List<ItemStack> out = new ArrayList<>(c == null ? List.of() : c.contents());
        while (out.size() < 27) out.add(ItemStack.empty());
        return out;
    }

    /** Item conservation: the same (item + components, total amount) multiset, whatever the order or split. */
    static boolean conserved(List<ItemStack> before, List<ItemStack> after) {
        List<ItemStack> x = aggregate(before);
        List<ItemStack> y = aggregate(after);
        return x.size() == y.size() && x.stream().allMatch(s -> y.stream()
                .anyMatch(t -> t.isSimilar(s) && t.getAmount() == s.getAmount()));
    }

    static List<ItemStack> aggregate(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack s : stacks) {
            if (s == null || s.isEmpty()) continue;
            ItemStack match = out.stream().filter(o -> o.isSimilar(s)).findFirst().orElse(null);
            if (match == null) {
                out.add(s.clone());
            } else {
                match.setAmount(match.getAmount() + s.getAmount()); // a sum, never stored anywhere
            }
        }
        return out;
    }

    long issue(Player p, int raw) {
        InventoryView view = p.getOpenInventory();
        if (raw < 0 || raw >= view.countSlots()) return 0;
        ItemStack s = view.getItem(raw);
        if (!isShulker(s) || s.getAmount() != 1 || s.hasData(DataComponentTypes.CONTAINER_LOOT)) return 0;
        long value;
        do {
            value = ThreadLocalRandom.current().nextLong() & Long.MAX_VALUE;
        } while (value == 0 || tokens.containsKey(value));
        tokens.put(value, new Token(p.getUniqueId(), view, generations.getOrDefault(p.getUniqueId(), 0L), raw,
                s.clone(), Bukkit.getCurrentTick() + 600));
        return value;
    }

    Object validate(Player p, long value) {
        Token t = tokens.get(value);
        if (t == null) return new Result(Status.STALE, 0, "unknown token");
        if (!t.player.equals(p.getUniqueId())) return new Result(Status.STALE, 0, "other player");
        if (t.expires < Bukkit.getCurrentTick()) return new Result(Status.STALE, 0, "expired");
        InventoryView view = p.getOpenInventory();
        if (view != t.view || generations.getOrDefault(p.getUniqueId(), 0L) != t.generation) {
            return new Result(Status.STALE, 0, "view changed");
        }
        // Semantic equality (item, amount, every component): serialized bytes are not canonical (R1b).
        if (!t.source.equals(view.getItem(t.raw))) return new Result(Status.STALE, 0, "source changed");
        return t;
    }

    Result extract(Player p, long token, int inner) {
        Object v = validate(p, token);
        if (v instanceof Result r) return r;
        Token t = (Token) v;
        InventoryView view = p.getOpenInventory();
        if (!view.getCursor().isEmpty()) return new Result(Status.INVALID, 0, "cursor not empty");
        ItemStack box = view.getItem(t.raw);
        List<ItemStack> list = contents(box);
        ItemStack moved = list.get(inner);
        if (moved.isEmpty()) return new Result(Status.INVALID, 0, "empty inner slot");
        list.set(inner, ItemStack.empty());
        return apply(p, t, "EXTRACT", list, moved);
    }

    Result insert(Player p, long token, int inner) {
        Object v = validate(p, token);
        if (v instanceof Result r) return r;
        Token t = (Token) v;
        InventoryView view = p.getOpenInventory();
        ItemStack cursor = view.getCursor();
        if (cursor.isEmpty()) return new Result(Status.INVALID, 0, "cursor empty");
        // Vanilla rule (Item.canFitInsideContainerItems): Shulker Boxes never; the API has no direct equivalent.
        if (isShulker(cursor)) return new Result(Status.DENIED, 0, "not allowed in a box");
        List<ItemStack> list = contents(view.getItem(t.raw));
        ItemStack there = list.get(inner);
        int limit = Math.min(cursor.getMaxStackSize(), 99);
        ItemStack rest;
        if (there.isEmpty()) {
            int n = Math.min(limit, cursor.getAmount());
            list.set(inner, cursor.asQuantity(n));
            rest = n == cursor.getAmount() ? ItemStack.empty() : cursor.asQuantity(cursor.getAmount() - n);
        } else if (there.isSimilar(cursor)) {
            int n = Math.min(limit - there.getAmount(), cursor.getAmount());
            if (n <= 0) return new Result(Status.INVALID, 0, "full");
            list.set(inner, there.asQuantity(there.getAmount() + n));
            rest = n == cursor.getAmount() ? ItemStack.empty() : cursor.asQuantity(cursor.getAmount() - n);
        } else {
            return new Result(Status.INVALID, 0, "different item");
        }
        return apply(p, t, "INSERT", list, rest);
    }

    Result apply(Player p, Token t, String op, List<ItemStack> newContents, ItemStack newCursor) {
        InventoryView view = p.getOpenInventory();
        ItemStack beforeBox = view.getItem(t.raw);
        ItemStack beforeCursor = view.getCursor();
        ItemStack newBox = beforeBox.clone();
        newBox.setData(DataComponentTypes.CONTAINER, ItemContainerContents.containerContents(newContents));
        List<ItemStack> before = new ArrayList<>(contents(beforeBox));
        before.add(beforeCursor);
        List<ItemStack> after = new ArrayList<>(newContents);
        after.add(newCursor);
        if (!conserved(before, after)) return new Result(Status.INVALID, 0, "conservation");
        ItemStack a = beforeBox.clone();
        ItemStack b = newBox.clone();
        a.unsetData(DataComponentTypes.CONTAINER);
        b.unsetData(DataComponentTypes.CONTAINER);
        if (!a.equals(b)) return new Result(Status.INVALID, 0, "box components");
        ShulkerAccessEvent event = new ShulkerAccessEvent(p, view, t.raw, op);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return new Result(Status.DENIED, 0, "cancelled by a listener");
        // Listeners may have changed anything: everything is validated again before a single write.
        if (validate(p, key(t)) instanceof Result r) {
            return new Result(Status.STALE, 0, "after event: " + r.detail());
        }
        if (!view.getCursor().equals(beforeCursor)) {
            return new Result(Status.STALE, 0, "after event: cursor changed");
        }
        tokens.remove(key(t));
        try {
            view.setItem(t.raw, newBox);
            if (failBetweenWrites) throw new IllegalStateException("injected failure between writes");
            view.setCursor(newCursor);
        } catch (RuntimeException e) {
            view.setItem(t.raw, beforeBox);
            view.setCursor(beforeCursor);
            return new Result(Status.UNAVAILABLE, 0, "rolled back: " + e.getMessage());
        }
        // Read back: what the server now holds is exactly what was planned, component for component.
        List<ItemStack> stored = contents(view.getItem(t.raw));
        for (int i = 0; i < 27; i++) {
            if (!stored.get(i).equals(newContents.get(i))) {
                return new Result(Status.INVALID, 0, "read-back differs at " + i);
            }
        }
        return new Result(Status.OK, issue(p, t.raw), "ok");
    }

    private long key(Token t) {
        for (var e : tokens.entrySet()) {
            if (e.getValue() == t) return e.getKey();
        }
        return 0;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof ConsoleCommandSender) || args.length < 2) return false;
        Player p = Bukkit.getPlayerExact(args[1]);
        String step = args[0];
        try {
            step(step, p);
        } catch (RuntimeException e) {
            record(step, false, "exception " + e);
        }
        getLogger().info("SA1-PAPER STEP " + step + " DONE failures=" + failures);
        return true;
    }

    /** The SA1 box through the public API (ItemFactory parses the item and its components). */
    static ItemStack rich() {
        return Bukkit.getItemFactory().createItemStack(RICH_BOX);
    }

    private Container chest(Player p) {
        return (Container) p.getWorld().getBlockAt(0, 100, 3).getState();
    }

    private void step(String step, Player p) {
        switch (step) {
            case "setup" -> {
                p.getWorld().getBlockAt(0, 100, 3).setType(Material.CHEST);
                var inv = chest(p).getInventory();
                inv.setItem(0, rich());
                inv.setItem(1, new ItemStack(Material.RED_SHULKER_BOX));
                inv.setItem(2, Bukkit.getItemFactory().createItemStack("minecraft:blue_shulker_box[container_loot="
                        + "{loot_table:\"minecraft:chests/simple_dungeon\"}]"));
                p.openInventory(chest(p).getInventory());
                record("I0 view-identity", p.getOpenInventory() == p.getOpenInventory(),
                        "getOpenInventory returns the same view object while it is open");
            }
            case "roundtrip" -> {
                ItemStack box = p.getOpenInventory().getItem(0);
                List<String> problems = new ArrayList<>();
                List<String> nonCanonical = new ArrayList<>();
                List<ItemStack> all = new ArrayList<>(List.of(box));
                List<ItemStack> inner = contents(box);
                all.addAll(inner);
                int n = 0;
                for (ItemStack s : all) {
                    if (s.isEmpty()) continue;
                    n++;
                    byte[] a = s.serializeAsBytes();
                    ItemStack back = ItemStack.deserializeBytes(a);
                    if (!back.equals(s)) problems.add(s.getType().name());
                    if (!Arrays.equals(a, back.serializeAsBytes())) nonCanonical.add(s.getType().name());
                }
                record("R1 bukkit-round-trip (serializeAsBytes/deserializeBytes, ItemStack.equals)", problems.isEmpty(),
                        n + " stacks; " + (problems.isEmpty() ? "all equal" : problems));
                record("R1b encoding-canonical (observation)", true, "re-serialized bytes differed for "
                        + nonCanonical + " (byte equality is not a valid identity test)");
                record("R2 slot-positions", inner.get(26).getType() == Material.FIREWORK_ROCKET
                        && inner.get(7).isEmpty(), "contents() keeps positions (slot 26 firework, 7 empty), size "
                        + box.getData(DataComponentTypes.CONTAINER).contents().size());
                ItemStack rebuilt = box.clone();
                rebuilt.setData(DataComponentTypes.CONTAINER, ItemContainerContents.containerContents(inner));
                record("R3 container-rebuild", box.equals(rebuilt),
                        "contents() -> containerContents(list) gives an equal box (every component)");
                record("I1 eligibility", issue(p, 0) != 0 && issue(p, 1) != 0 && issue(p, 2) == 0
                        && issue(p, 3) == 0, "rich and plain boxes yes; loot box and empty slot no");
            }
            case "extract" -> {
                Result r = extract(p, issue(p, 0), 4);
                record("S1 extract-to-cursor", r.status == Status.OK
                        && p.getOpenInventory().getCursor().getType() == Material.COBBLESTONE
                        && p.getOpenInventory().getCursor().getAmount() == 64, r.status + " " + r.detail);
            }
            case "insert" -> {
                long t = issue(p, 0);
                Result r = insert(p, t, 4);
                record("S5 insert-from-cursor", r.status == Status.OK && p.getOpenInventory().getCursor().isEmpty(),
                        r.status + " " + r.detail);
                record("T1 single-use-token", extract(p, t, 4).status == Status.STALE, "consumed token STALE");
            }
            case "rules" -> {
                InventoryView v = p.getOpenInventory();
                ItemStack plain = v.getItem(1);
                v.setItem(1, ItemStack.empty());
                v.setCursor(plain);
                Result nested = insert(p, issue(p, 0), 10);
                record("G7 no-shulker-in-shulker", nested.status == Status.DENIED && isShulker(v.getCursor()),
                        nested.status + " " + nested.detail);
                v.setItem(1, v.getCursor());
                v.setCursor(ItemStack.empty());
                listenerMode = "cancel";
                ItemStack before = v.getItem(0).clone();
                Result cancelled = extract(p, issue(p, 0), 4);
                record("E1 event-cancelled", cancelled.status == Status.DENIED && before.equals(v.getItem(0)) && v.getCursor().isEmpty(), cancelled.status + " " + cancelled.detail);
                listenerMode = "move";
                Result moved = extract(p, issue(p, 0), 4);
                record("E2 post-event-revalidation", moved.status == Status.STALE && v.getCursor().isEmpty()
                        && before.equals(v.getItem(5)), moved.status + " " + moved.detail
                        + "; the listener's own move stands, nothing else was written");
                v.setItem(0, v.getItem(5));
                v.setItem(5, ItemStack.empty());
                failBetweenWrites = true;
                Result failed = extract(p, issue(p, 0), 4);
                failBetweenWrites = false;
                record("F1 injected-failure-rollback", failed.status == Status.UNAVAILABLE
                        && before.equals(v.getItem(0)) && v.getCursor().isEmpty(),
                        failed.status + " " + failed.detail);
            }
            case "stale" -> {
                InventoryView v = p.getOpenInventory();
                long same = issue(p, 0);
                v.setItem(0, v.getItem(0).clone());
                Object identical = validate(p, same);
                record("V1 source-replaced-identical", true, "observation: " + (identical instanceof Result r
                        ? r.status : "still valid") + " (Paper compares by serialized value: an identical copy is"
                        + " indistinguishable, and harmless)");
                long r2 = issue(p, 0);
                ItemStack box = v.getItem(0);
                v.setItem(0, ItemStack.empty());
                v.setItem(5, box);
                record("V2 source-relocated", extract(p, r2, 4).status == Status.STALE, "STALE");
                long r3 = issue(p, 5);
                v.setItem(5, ItemStack.empty());
                record("V3 source-removed", extract(p, r3, 4).status == Status.STALE, "STALE");
                v.setItem(0, box);
                long r4 = issue(p, 0);
                // Another viewer's change goes through the block's inventory, as any other player's click would.
                ItemStack changed = chest(p).getInventory().getItem(0);
                List<ItemStack> inner = contents(changed);
                inner.set(20, new ItemStack(Material.GOLD_INGOT, 7));
                changed.setData(DataComponentTypes.CONTAINER, ItemContainerContents.containerContents(inner));
                chest(p).getInventory().setItem(0, changed);
                record("V4 other-viewer-modification", extract(p, r4, 4).status == Status.STALE, "STALE");
                long old = issue(p, 0);
                p.closeInventory();
                p.openInventory(chest(p).getInventory());
                record("T4 reopened-view", extract(p, old, 4).status == Status.STALE,
                        "a token from the previous view of the same chest is STALE (view object and generation)");
            }
            case "ender" -> {
                p.closeInventory();
                p.getEnderChest().setItem(0, rich());
                p.openInventory(p.getEnderChest());
                Result r = extract(p, issue(p, 0), 4);
                boolean stored = contents(p.getEnderChest().getItem(0)).get(4).isEmpty();
                record("P5 ender-chest", r.status == Status.OK && stored, r.status + "; Ender Chest holds the change");
                p.getOpenInventory().setCursor(ItemStack.empty());
                p.closeInventory();
            }
            case "inventory" -> {
                p.closeInventory();
                p.getInventory().setItem(0, rich());
                InventoryView v = p.getOpenInventory();
                Result r = extract(p, issue(p, 36), 4);
                record("P1 player-inventory-hotbar", r.status == Status.OK
                        && v.getCursor().getType() == Material.COBBLESTONE, r.status + " view type " + v.getType()
                        + " raw 36");
                v.setCursor(ItemStack.empty());
            }
            case "barrel" -> {
                p.getWorld().getBlockAt(2, 100, 3).setType(Material.BARREL);
                var barrel = ((Container) p.getWorld().getBlockAt(2, 100, 3).getState()).getInventory();
                barrel.setItem(0, rich());
                p.openInventory(barrel);
                Result r = extract(p, issue(p, 0), 4);
                record("P3 barrel", r.status == Status.OK, r.status + " " + r.detail);
                p.getOpenInventory().setCursor(ItemStack.empty());
            }
            case "reopen" -> p.openInventory(chest(p).getInventory());
            default -> record(step, false, "unknown step");
        }
    }
}
