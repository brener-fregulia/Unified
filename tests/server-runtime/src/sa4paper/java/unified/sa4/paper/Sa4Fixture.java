package unified.sa4.paper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * SA4 TEST FIXTURE, never distributed (docs/qa/sa4.md). Console command {@code sa4}:
 * <ul>
 * <li>{@code perm <player> grant|deny|unset}: the {@code unified.shulker_access} permission through an attachment.</li>
 * <li>{@code total}: every item (inside Shulker Boxes too) in the watched container, every online player's inventory,
 * cursor and ender chest, and item entities.</li>
 * <li>{@code physics <x> <y> <z>}: watch the comparator there; at each of its {@code BlockPhysicsEvent}s record the
 * total (a partial commit would show a different one); {@code physics report} lists them and resets.</li>
 * <li>{@code physics mutate <slot> <material>}: at the next such event (a callback inside Unified's notification after
 * commit) replace that slot of the watched container.</li>
 * <li>{@code event cancel|close|replace|restore|tamper|off}: the next Unified Shulker Access event is cancelled, closes
 * the player's menu, replaces an unrelated slot of the watched container, puts an equal copy into the source slot
 * (state looks unchanged), or tampers with the event's copies; {@code event report} lists what was seen.</li>
 * </ul>
 * <li>{@code count <material>}: as {@code total}, that material only.</li>
 * <li>{@code open <player> <x> <y> <z>}: a plugin opens that container's live inventory for the player (a menu the
 * player did not open by reach); {@code virtual <player>}: a plugin's own 27-slot inventory with an empty box.</li>
 * <li>{@code drop off|cancel|spawn}: the next {@code PlayerDropItemEvent} or {@code ItemSpawnEvent} is cancelled
 * (SA5); {@code drop report} lists the events seen.</li>
 * Replies start with {@code SA4 }.
 */
public final class Sa4Fixture extends JavaPlugin implements Listener {
    private static final String PERMISSION = "unified.shulker_access";
    private final Map<UUID, PermissionAttachment> attachments = new HashMap<>();
    /** Attachments end with the player object; like a permission plugin, grants persist across reconnects by name. */
    private final Map<String, Boolean> decisions = new HashMap<>();
    private Location comparator;
    private Location watched;
    private final List<Integer> totals = new ArrayList<>();
    private String mutate;
    private String eventMode = "off";
    private final List<String> events = new ArrayList<>();

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("SA4 fixture enabled (test only)");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String reply;
        try {
            reply = run(args);
        } catch (RuntimeException e) {
            reply = "error " + e;
        }
        sender.sendMessage("SA4 " + reply);
        return true;
    }

    private String run(String[] args) {
        switch (args[0]) {
            case "perm" -> {
                Player player = Bukkit.getPlayerExact(args[1]);
                if (player == null) return "perm no player " + args[1];
                if (args[2].equals("unset")) decisions.remove(args[1]);
                else decisions.put(args[1], args[2].equals("grant"));
                apply(player);
                return "perm " + args[1] + " " + args[2] + " has=" + player.hasPermission(PERMISSION);
            }
            case "total" -> {
                return "total " + total(null);
            }
            case "count" -> {
                return "count " + args[1] + " " + total(Material.matchMaterial(args[1]));
            }
            case "open" -> {
                Player player = Bukkit.getPlayerExact(args[1]);
                Block block = Bukkit.getWorlds().getFirst().getBlockAt(Integer.parseInt(args[2]),
                        Integer.parseInt(args[3]), Integer.parseInt(args[4]));
                if (player == null || !(block.getState(false) instanceof Container container)) return "open refused";
                player.openInventory(container.getInventory());
                return "open " + block.getType();
            }
            case "virtual" -> {
                Player player = Bukkit.getPlayerExact(args[1]);
                if (player == null) return "virtual no player";
                Inventory inventory = Bukkit.createInventory(null, 27);
                inventory.setItem(0, new ItemStack(Material.SHULKER_BOX));
                player.openInventory(inventory);
                return "virtual opened";
            }
            case "physics" -> {
                if (args[1].equals("report")) {
                    String result = "physics events=" + totals.size() + " totals=" + totals;
                    totals.clear();
                    return result;
                }
                if (args[1].equals("mutate")) {
                    mutate = args[2] + " " + args[3];
                    return "physics mutate armed " + mutate;
                }
                World world = Bukkit.getWorlds().getFirst();
                comparator = new Location(world, Integer.parseInt(args[1]), Integer.parseInt(args[2]),
                        Integer.parseInt(args[3]));
                watched = new Location(world, Integer.parseInt(args[4]), Integer.parseInt(args[5]),
                        Integer.parseInt(args[6]));
                totals.clear();
                return "physics watching " + comparator.getBlock().getType() + " reading " + watched.getBlock().getType();
            }
            case "drop" -> {
                if (args[1].equals("report")) {
                    String result = "drop seen=" + drops;
                    drops.clear();
                    dropMode = "off";
                    return result;
                }
                dropMode = args[1];
                drops.clear();
                return "drop mode " + dropMode;
            }
            case "event" -> {
                if (args[1].equals("report")) {
                    String result = "event seen=" + events.size() + " " + events;
                    events.clear();
                    return result;
                }
                listen();
                eventMode = args[1];
                return "event mode " + eventMode;
            }
            default -> {
                return "unknown " + args[0];
            }
        }
    }

    private String dropMode = "off";
    private final List<String> drops = new ArrayList<>();

    @EventHandler
    public void onDrop(org.bukkit.event.player.PlayerDropItemEvent event) {
        drops.add("PlayerDropItemEvent " + event.getItemDrop().getItemStack().getType());
        if (dropMode.equals("cancel")) event.setCancelled(true);
    }

    @EventHandler
    public void onSpawn(org.bukkit.event.entity.ItemSpawnEvent event) {
        drops.add("ItemSpawnEvent " + event.getEntity().getItemStack().getType());
        if (dropMode.equals("spawn")) event.setCancelled(true);
    }

    private void apply(Player player) {
        PermissionAttachment old = attachments.remove(player.getUniqueId());
        if (old != null) player.removeAttachment(old);
        Boolean decision = decisions.get(player.getName());
        if (decision != null) {
            PermissionAttachment next = player.addAttachment(this);
            next.setPermission(PERMISSION, decision);
            attachments.put(player.getUniqueId(), next);
        }
        player.recalculatePermissions();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        attachments.remove(event.getPlayer().getUniqueId()); // it belonged to the previous player object
        apply(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        attachments.remove(event.getPlayer().getUniqueId());
    }

    /** Every item, counting the contents of Shulker Boxes, in the places a Shulker Access move can touch. */
    private int total(Material only) {
        int sum = 0;
        if (watched != null) {
            Block block = watched.getBlock();
            if (block.getState(false) instanceof Container container) sum += count(container.getInventory(), only);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            sum += count(player.getInventory(), only) + count(player.getEnderChest(), only);
            sum += count(player.getOpenInventory().getCursor(), only);
        }
        for (Item item : Bukkit.getWorlds().getFirst().getEntitiesByClass(Item.class)) {
            sum += count(item.getItemStack(), only);
        }
        return sum;
    }

    private static int count(Inventory inventory, Material only) {
        int sum = 0;
        for (ItemStack stack : inventory.getContents()) sum += count(stack, only);
        return sum;
    }

    private static int count(ItemStack stack, Material only) {
        if (stack == null || stack.getType().isAir()) return 0;
        int sum = only == null || stack.getType() == only ? stack.getAmount() : 0;
        if (stack.getItemMeta() instanceof BlockStateMeta meta && meta.hasBlockState()
                && meta.getBlockState() instanceof ShulkerBox box) {
            sum += count(box.getInventory(), only) * stack.getAmount();
        }
        return sum;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPhysics(BlockPhysicsEvent event) {
        if (comparator == null || !event.getBlock().getLocation().equals(comparator)
                || event.getBlock().getType() != Material.COMPARATOR) return;
        totals.add(total(null));
        if (mutate != null && watched.getBlock().getState(false) instanceof Container container) {
            String[] parts = mutate.split(" ");
            mutate = null;
            container.getInventory().setItem(Integer.parseInt(parts[0]),
                    new ItemStack(Material.matchMaterial(parts[1]), 1));
            getLogger().info("SA4 physics mutated slot " + parts[0]);
        }
    }

    private boolean listening;

    /** Unified's event is in the Unified Server plugin; reached by name so this fixture needs only the Bukkit API. */
    private void listen() {
        if (listening) return;
        Plugin unified = Bukkit.getPluginManager().getPlugin("UnifiedServer");
        if (unified == null) throw new IllegalStateException("UnifiedServer is not loaded");
        Class<? extends Event> type;
        try {
            type = Class.forName("unified.server.paper.shulker.UnifiedShulkerAccessEvent", true,
                    unified.getClass().getClassLoader()).asSubclass(Event.class);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
        getServer().getPluginManager().registerEvent(type, this, EventPriority.NORMAL, (listener, event) -> {
            if (type.isInstance(event)) onAccess(event);
        }, this, false);
        listening = true;
    }

    private static Object call(Object target, String name) {
        try {
            Method method = target.getClass().getMethod(name);
            return method.invoke(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private void onAccess(Event event) {
        Player player = ((PlayerEvent) event).getPlayer();
        List<Integer> slots = (List<Integer>) call(event, "getSlots");
        List<ItemStack> after = (List<ItemStack>) call(event, "getAfter");
        int source = (Integer) call(event, "getSourceSlot");
        events.add(player.getName() + ":" + call(event, "getOperation") + ":" + source + ":" + slots + ":" + eventMode);
        String mode = eventMode;
        eventMode = "off";
        Inventory top = player.getOpenInventory().getTopInventory();
        switch (mode) {
            case "cancel" -> ((Cancellable) event).setCancelled(true);
            case "close" -> player.closeInventory();
            case "replace" -> {
                for (int i = 0; i < top.getSize(); i++) {
                    if (!slots.contains(i) && (top.getItem(i) == null || top.getItem(i).getType().isAir())) {
                        top.setItem(i, new ItemStack(Material.EMERALD, 1));
                        return;
                    }
                }
            }
            case "restore" -> {
                // An equal copy: the state still looks the same, but it is no longer the stack that was planned.
                ItemStack copy = player.getOpenInventory().getItem(source);
                player.getOpenInventory().setItem(source, copy == null ? null : copy.clone());
            }
            case "tamper" -> {
                for (ItemStack stack : after) if (stack != null && !stack.getType().isAir()) stack.setAmount(1);
                try {
                    slots.set(0, 99);
                } catch (UnsupportedOperationException expected) {
                    // the slot list is immutable
                }
            }
            default -> {
            }
        }
    }
}
