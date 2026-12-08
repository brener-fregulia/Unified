package unified.qol.feature.enhancedstats;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatFormatter;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import unified.qol.mixin.StatAccessor;
import unified.qol.mixin.StatsCounterAccessor;

/**
 * Builds the screen's rows from the client's statistics counter (enhanced-statistics-v1.md §2.3, §6). Only what the
 * server already sent is read; nothing is requested, written or read from disk. Runs on the render thread, when the
 * screen opens and after each statistics packet, never per frame.
 *
 * <ul>
 *   <li>General: every custom statistic vanilla lists ({@code Stats.CUSTOM}, zeros included, as on the vanilla screen)
 *   plus any other recorded custom one, and every recorded statistic of a type the vanilla screen has no tab for
 *   (Q-ES5), in the "Other" group with its own formatter.</li>
 *   <li>Items: vanilla's rows (items with a recorded item counter above 0, blocks mined through their own item), and a
 *   block-only row for each mined block the vanilla screen cannot show (Q-ES3): blocks without an item (air) and blocks
 *   whose item places another block, such as wall torches.</li>
 *   <li>Mobs: entity types killed or killed by, as vanilla.</li>
 * </ul>
 */
final class StatsReader {
    private static final List<StatType<Item>> ITEM_TYPES = List.of(Stats.ITEM_BROKEN, Stats.ITEM_CRAFTED,
            Stats.ITEM_USED, Stats.ITEM_PICKED_UP, Stats.ITEM_DROPPED);
    private static final List<ItemColumn> ITEM_COLUMNS = List.of(ItemColumn.BROKEN, ItemColumn.CRAFTED,
            ItemColumn.USED, ItemColumn.PICKED_UP, ItemColumn.DROPPED);
    private static final int NOT_APPLICABLE = -1;

    private StatsReader() {
    }

    static StatsData read(StatsCounter counter, StatFormat format) {
        Map<Stat<?>, Integer> recorded = new LinkedHashMap<>();
        var map = ((StatsCounterAccessor) counter).qolUnified$stats();
        synchronized (map) { // vanilla's map is Object2IntMaps.synchronize; iterate under its lock
            for (var entry : map.object2IntEntrySet()) {
                recorded.put(entry.getKey(), entry.getIntValue());
            }
        }
        IntFunction<String> count = v -> format.count(v);

        // ---- General ----
        Set<Stat<?>> customs = new LinkedHashSet<>();
        Stats.CUSTOM.iterator().forEachRemaining(customs::add);
        var general = new ArrayList<GeneralStat>();
        var movement = new ArrayList<Integer>();
        for (Stat<?> stat : recorded.keySet()) {
            if (stat.getType() == Stats.CUSTOM) {
                customs.add(stat);
            }
        }
        for (Stat<?> stat : customs) {
            int value = counter.getValue(stat);
            Identifier id = (Identifier) stat.getValue();
            StatUnit unit = unit(stat);
            String formatted = unit == StatUnit.OTHER ? stat.format(value) : format.format(unit, value);
            general.add(new GeneralStat(id.toString(),
                    Component.translatable("stat." + id.toString().replace(':', '.')).getString(), unit, value,
                    formatted));
            if (StatsData.MOVEMENT_IDS.contains(id.toString())) {
                movement.add(value);
            }
        }
        for (var entry : recorded.entrySet()) {
            Stat<?> stat = entry.getKey();
            if (!isVanillaType(stat.getType())) {
                general.add(otherType(stat, entry.getValue()));
            }
        }

        // ---- Items ----
        Set<Item> itemRows = new LinkedHashSet<>();
        Map<Block, Integer> mined = new LinkedHashMap<>();
        var killed = new HashMap<EntityType<?>, Integer>();
        var killedBy = new HashMap<EntityType<?>, Integer>();
        for (var entry : recorded.entrySet()) {
            Stat<?> stat = entry.getKey();
            int value = entry.getValue();
            StatType<?> type = stat.getType();
            if (type == Stats.BLOCK_MINED) {
                mined.put((Block) stat.getValue(), value);
            } else if (type == Stats.ENTITY_KILLED) {
                killed.put((EntityType<?>) stat.getValue(), value);
            } else if (type == Stats.ENTITY_KILLED_BY) {
                killedBy.put((EntityType<?>) stat.getValue(), value);
            } else if (ITEM_TYPES.contains(type) && value > 0) {
                itemRows.add((Item) stat.getValue());
            }
        }
        itemRows.remove(Items.AIR);
        var plan = ItemRowRules.plan(itemRows, mined, block -> block.asItem() == Items.AIR ? null : block.asItem(),
                item -> item instanceof BlockItem blockItem ? blockItem.getBlock() : null);
        var items = new ArrayList<ItemStat>();
        for (Item item : plan.items()) {
            if (item == Items.AIR) {
                continue;
            }
            int[] values = new int[ItemColumn.getEntries().size()];
            values[ItemColumn.MINED.ordinal()] = item instanceof BlockItem blockItem
                    ? mined.getOrDefault(blockItem.getBlock(), 0) : NOT_APPLICABLE;
            for (int i = 0; i < ITEM_TYPES.size(); i++) {
                values[ITEM_COLUMNS.get(i).ordinal()] = counter.getValue(ITEM_TYPES.get(i), item);
            }
            ItemStack stack = item.getDefaultInstance();
            items.add(new ItemStat(BuiltInRegistries.ITEM.getKey(item).toString(), stack.getHoverName().getString(),
                    values, texts(values, count), false, stack));
        }
        for (Block block : plan.blocksOnly()) {
            int[] values = new int[ItemColumn.getEntries().size()];
            Arrays.fill(values, NOT_APPLICABLE);
            values[ItemColumn.MINED.ordinal()] = mined.get(block);
            Item icon = block.asItem();
            items.add(new ItemStat(BuiltInRegistries.BLOCK.getKey(block).toString(), blockName(block),
                    values, texts(values, count), true, icon == Items.AIR ? ItemStack.EMPTY : icon.getDefaultInstance()));
        }

        // ---- Mobs ----
        Set<EntityType<?>> types = new LinkedHashSet<>(killed.keySet());
        types.addAll(killedBy.keySet());
        var mobs = new ArrayList<MobStat>();
        for (EntityType<?> type : types) {
            int k = killed.getOrDefault(type, 0);
            int kb = killedBy.getOrDefault(type, 0);
            if (k > 0 || kb > 0) {
                mobs.add(new MobStat(EntityType.getKey(type).toString(), type.getDescription().getString(), k, kb,
                        format.count(k), format.count(kb)));
            }
        }

        // ---- Totals (exact, §4.1) ----
        var columnTotals = new ArrayList<StatTotal>();
        StatTotal blocksMined = StatTotal.of(mined.values());
        for (ItemColumn column : ItemColumn.getEntries()) {
            columnTotals.add(column == ItemColumn.MINED ? blocksMined
                    : StatTotal.of(items.stream().map(r -> r.value(column)).toList()));
        }
        return new StatsData(general, items, mobs, blocksMined, StatTotal.of(movement), columnTotals,
                StatTotal.of(killed.values()), StatTotal.of(killedBy.values()));
    }

    private static List<String> texts(int[] values, IntFunction<String> count) {
        var out = new ArrayList<String>(values.length);
        for (int v : values) {
            out.add(v < 0 ? "-" : count.apply(v));
        }
        return out;
    }

    /** The unit group of a statistic, from vanilla's formatter instances; a mod's own formatter is "Other". */
    static StatUnit unit(Stat<?> stat) {
        StatFormatter formatter = ((StatAccessor) stat).qolUnified$formatter();
        if (formatter == StatFormatter.TIME) {
            return StatUnit.TIME;
        }
        if (formatter == StatFormatter.DISTANCE) {
            return StatUnit.DISTANCE;
        }
        if (formatter == StatFormatter.DIVIDE_BY_TEN) {
            return StatUnit.DAMAGE;
        }
        if (formatter == StatFormatter.DEFAULT) {
            return StatUnit.COUNT;
        }
        return StatUnit.OTHER;
    }

    private static boolean isVanillaType(StatType<?> type) {
        return type == Stats.CUSTOM || type == Stats.BLOCK_MINED || ITEM_TYPES.contains(type)
                || type == Stats.ENTITY_KILLED || type == Stats.ENTITY_KILLED_BY;
    }

    /** A statistic of a type added by a mod: "Type: value", in Other, formatted by its own formatter. */
    private static <T> GeneralStat otherType(Stat<T> stat, int value) {
        StatType<T> type = stat.getType();
        T key = stat.getValue();
        Identifier keyId = type.getRegistry().getKey(key);
        String name = switch (key) {
            case Item item -> item.getDefaultInstance().getHoverName().getString();
            case Block block -> block.getName().getString();
            case EntityType<?> entity -> entity.getDescription().getString();
            default -> keyId == null ? String.valueOf(key) : keyId.toString();
        };
        Identifier typeId = BuiltInRegistries.STAT_TYPE.getKey(type);
        return new GeneralStat((typeId == null ? "?" : typeId.toString()) + "/" + (keyId == null ? key : keyId),
                type.getDisplayName().getString() + ": " + name, StatUnit.OTHER, value, stat.format(value));
    }

    /**
     * A block-only row's name. Wall variants borrow their standing block's name in 26.3 (a wall torch is "Torch"), which
     * would show two identical rows; the block's own translation ({@code block.minecraft.wall_torch}, "Wall Torch") is
     * used when it exists.
     */
    private static String blockName(Block block) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        String key = "block." + id.getNamespace() + "." + id.getPath();
        return Language.getInstance().has(key) ? I18n.get(key) : block.getName().getString();
    }
}
