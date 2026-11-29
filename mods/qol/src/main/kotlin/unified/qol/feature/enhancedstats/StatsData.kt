package unified.qol.feature.enhancedstats

/**
 * Everything the screen shows, built once from the client's statistics counter when the screen opens and whenever the
 * server sends statistics (enhanced-statistics-v1.md §6). Immutable; owned by one screen.
 *
 * Totals are exact sums of existing counters (§4.1):
 * - [blocksMined]: every block's `minecraft:mined` counter, each block once.
 * - [movement]: the 16 movement distances Minecraft awards one at a time per tick (walking, sprinting, crouching,
 *   climbing, swimming, on and under water, flying, elytra and the seven ridden ones), without falling (Q-ES4).
 * - [itemColumns]: each Items column's sum over all items (the mined column uses [blocksMined], so a block shared by
 *   two items is counted once).
 * - [killed], [killedBy]: the Mobs columns over every entity type (players included, as Minecraft records them).
 */
class StatsData(
    general: List<GeneralStat>,
    items: List<ItemStat>,
    mobs: List<MobStat>,
    @get:JvmName("blocksMined") val blocksMined: StatTotal,
    @get:JvmName("movement") val movement: StatTotal,
    itemColumns: List<StatTotal>,
    @get:JvmName("killed") val killed: StatTotal,
    @get:JvmName("killedBy") val killedBy: StatTotal,
) {
    @get:JvmName("general")
    val general: List<GeneralStat> = general.toList()
    @get:JvmName("items")
    val items: List<ItemStat> = items.toList()
    @get:JvmName("mobs")
    val mobs: List<MobStat> = mobs.toList()
    private val itemColumns: List<StatTotal> = itemColumns.toList()

    fun itemTotal(column: ItemColumn): StatTotal = itemColumns[column.ordinal]

    companion object {
        /** The movement distances summed by [movement]: every vanilla `*_one_cm` statistic except `fall_one_cm`. */
        @JvmField
        val MOVEMENT_IDS: List<String> = listOf("walk_one_cm", "crouch_one_cm", "sprint_one_cm", "walk_on_water_one_cm",
            "climb_one_cm", "fly_one_cm", "walk_under_water_one_cm", "minecart_one_cm", "boat_one_cm", "pig_one_cm",
            "happy_ghast_one_cm", "horse_one_cm", "aviate_one_cm", "swim_one_cm", "strider_one_cm",
            "nautilus_one_cm").map { "minecraft:$it" }
    }
}
