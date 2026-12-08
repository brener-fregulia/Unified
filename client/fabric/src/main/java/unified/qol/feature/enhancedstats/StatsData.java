package unified.qol.feature.enhancedstats;

import java.util.List;

/**
 * Everything the screen shows, built once from the client's statistics counter when the screen opens and whenever the
 * server sends statistics (enhanced-statistics-v1.md §6). Immutable; owned by one screen.
 *
 * <p>Totals are exact sums of existing counters (§4.1):
 * <ul>
 * <li>{@link #blocksMined}: every block's {@code minecraft:mined} counter, each block once.
 * <li>{@link #movement}: the 16 movement distances Minecraft awards one at a time per tick (walking, sprinting,
 * crouching, climbing, swimming, on and under water, flying, elytra and the seven ridden ones), without falling
 * (Q-ES4).
 * <li>{@link #itemTotal}: each Items column's sum over all items (the mined column uses {@link #blocksMined}, so a
 * block shared by two items is counted once).
 * <li>{@link #killed}, {@link #killedBy}: the Mobs columns over every entity type (players included, as Minecraft
 * records them).
 * </ul>
 */
public final class StatsData {
    /** The movement distances summed by {@link #movement}: every vanilla {@code *_one_cm} statistic but falling. */
    public static final List<String> MOVEMENT_IDS = List.of("minecraft:walk_one_cm", "minecraft:crouch_one_cm",
            "minecraft:sprint_one_cm", "minecraft:walk_on_water_one_cm", "minecraft:climb_one_cm",
            "minecraft:fly_one_cm", "minecraft:walk_under_water_one_cm", "minecraft:minecart_one_cm",
            "minecraft:boat_one_cm", "minecraft:pig_one_cm", "minecraft:happy_ghast_one_cm", "minecraft:horse_one_cm",
            "minecraft:aviate_one_cm", "minecraft:swim_one_cm", "minecraft:strider_one_cm",
            "minecraft:nautilus_one_cm");

    private final List<GeneralStat> general;
    private final List<ItemStat> items;
    private final List<MobStat> mobs;
    private final StatTotal blocksMined;
    private final StatTotal movement;
    private final List<StatTotal> itemColumns;
    private final StatTotal killed;
    private final StatTotal killedBy;

    /** @param itemColumns one total per {@link ItemColumn}, in its order */
    public StatsData(List<GeneralStat> general, List<ItemStat> items, List<MobStat> mobs, StatTotal blocksMined,
            StatTotal movement, List<StatTotal> itemColumns, StatTotal killed, StatTotal killedBy) {
        this.general = List.copyOf(general);
        this.items = List.copyOf(items);
        this.mobs = List.copyOf(mobs);
        this.blocksMined = blocksMined;
        this.movement = movement;
        this.itemColumns = List.copyOf(itemColumns);
        this.killed = killed;
        this.killedBy = killedBy;
    }

    public List<GeneralStat> general() {
        return general;
    }

    public List<ItemStat> items() {
        return items;
    }

    public List<MobStat> mobs() {
        return mobs;
    }

    public StatTotal blocksMined() {
        return blocksMined;
    }

    public StatTotal movement() {
        return movement;
    }

    public StatTotal killed() {
        return killed;
    }

    public StatTotal killedBy() {
        return killedBy;
    }

    public StatTotal itemTotal(ItemColumn column) {
        return itemColumns.get(column.ordinal());
    }
}
