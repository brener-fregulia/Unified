package unified.qol.feature.enhancedstats

import unified.qol.search.SearchQuery

/** What a list can be sorted by. Each tab accepts a subset ([StatsTab.sorts]). */
enum class SortKey(@get:JvmName("id") val id: String) {
    NAME("name"),
    VALUE("value"),
    MINED("mined"),
    BROKEN("broken"),
    CRAFTED("crafted"),
    USED("used"),
    PICKED_UP("picked_up"),
    DROPPED("dropped"),
    KILLED("killed"),
    KILLED_BY("killed_by");

    /** The Items column this key sorts by, or null. */
    fun column(): ItemColumn? = ItemColumn.entries.firstOrNull { it.id == id }

    companion object {
        @JvmStatic
        fun byId(id: String?): SortKey? = entries.firstOrNull { it.id == id }
    }
}

/** The three vanilla tabs, with the sorts each one offers (Q-ES1 persists the choice per tab). */
enum class StatsTab(@get:JvmName("id") val id: String, sorts: List<SortKey>) {
    GENERAL("general", listOf(SortKey.NAME, SortKey.VALUE)),
    ITEMS("items", listOf(SortKey.NAME, SortKey.MINED, SortKey.BROKEN, SortKey.CRAFTED, SortKey.USED,
        SortKey.PICKED_UP, SortKey.DROPPED)),
    MOBS("mobs", listOf(SortKey.NAME, SortKey.KILLED, SortKey.KILLED_BY));

    @get:JvmName("sorts")
    val sorts: List<SortKey> = sorts

    companion object {
        @JvmStatic
        fun byId(id: String?): StatsTab? = entries.firstOrNull { it.id == id }
    }
}

/** A General-tab filter: every unit group, or one of them. */
enum class UnitGroup(@get:JvmName("id") val id: String, @get:JvmName("unit") val unit: StatUnit?) {
    ALL("all", null),
    TIME("time", StatUnit.TIME),
    DISTANCE("distance", StatUnit.DISTANCE),
    DAMAGE("damage", StatUnit.DAMAGE),
    COUNT("count", StatUnit.COUNT),
    OTHER("other", StatUnit.OTHER);

    companion object {
        @JvmStatic
        fun byId(id: String?): UnitGroup? = entries.firstOrNull { it.id == id }
    }
}

/** A General-tab section: one unit group's rows, under its header. */
class GeneralSection(@get:JvmName("unit") val unit: StatUnit, rows: List<GeneralStat>) {
    @get:JvmName("rows")
    val rows: List<GeneralStat> = rows.toList()
}

/**
 * Search, filters and sorting over prepared rows (enhanced-statistics-v1.md §4). Pure: the same inputs always give the
 * same list, independent of drawing; nothing is formatted or folded here.
 *
 * - Search: the shared core's AND of words over each row's prepared name and id.
 * - Sorting is total and stable: the chosen key in the chosen direction, then the folded name ascending, then the id
 *   ascending, whatever the direction, so equal values never swap between two sorts. A "not applicable" value (-1,
 *   Items tab) always sorts last.
 * - Units are never compared across groups: General sorts inside each unit section.
 * - Hide zeros is explicit: General drops rows whose value is 0; Items and Mobs, sorted by a counter, drop rows whose
 *   counter is 0 or not applicable (sorted by name, rows are only the ones vanilla lists: some counter above 0).
 */
object StatsView {
    @JvmStatic
    fun general(rows: List<GeneralStat>, query: SearchQuery, sort: SortKey, descending: Boolean, hideZeros: Boolean,
            group: UnitGroup): List<GeneralSection> {
        val comparator = generalComparator(sort, descending)
        return StatUnit.entries
            .filter { group.unit == null || group.unit == it }
            .map { unit ->
                GeneralSection(unit, rows.filter {
                    it.unit == unit && (!hideZeros || it.value != 0) && query.matchesAll(it.text)
                }.sortedWith(comparator))
            }
            .filter { it.rows.isNotEmpty() }
    }

    @JvmStatic
    fun items(rows: List<ItemStat>, query: SearchQuery, sort: SortKey, descending: Boolean, hideZeros: Boolean):
            List<ItemStat> {
        val column = sort.column()
        return rows.filter { row ->
            (!hideZeros || column == null || row.value(column) > 0) && query.matchesAll(row.text)
        }.sortedWith(itemComparator(column, descending))
    }

    @JvmStatic
    fun mobs(rows: List<MobStat>, query: SearchQuery, sort: SortKey, descending: Boolean, hideZeros: Boolean):
            List<MobStat> {
        val value: ((MobStat) -> Int)? = when (sort) {
            SortKey.KILLED -> { m -> m.killed }
            SortKey.KILLED_BY -> { m -> m.killedBy }
            else -> null
        }
        return rows.filter { row ->
            (!hideZeros || value == null || value(row) > 0) && query.matchesAll(row.text)
        }.sortedWith(valueComparator(value, descending, MobStat::sortName, MobStat::id))
    }

    private fun generalComparator(sort: SortKey, descending: Boolean): Comparator<GeneralStat> =
        valueComparator(if (sort == SortKey.VALUE) GeneralStat::value else null, descending, GeneralStat::sortName,
            GeneralStat::id)

    private fun itemComparator(column: ItemColumn?, descending: Boolean): Comparator<ItemStat> {
        val byName = compareBy<ItemStat>({ it.sortName }, { it.id })
        if (column == null) {
            return if (descending) compareByDescending<ItemStat> { it.sortName }.thenBy { it.id } else byName
        }
        return Comparator<ItemStat> { a, b ->
            val va = a.value(column)
            val vb = b.value(column)
            when {
                va < 0 && vb < 0 -> 0
                va < 0 -> 1 // not applicable: always last
                vb < 0 -> -1
                else -> if (descending) vb.compareTo(va) else va.compareTo(vb)
            }
        }.then(byName)
    }

    private fun <T> valueComparator(value: ((T) -> Int)?, descending: Boolean, name: (T) -> String,
            id: (T) -> String): Comparator<T> {
        val byName = compareBy(name, id)
        if (value == null) {
            return if (descending) compareByDescending(name).thenBy(id) else byName
        }
        val byValue = if (descending) compareByDescending(value) else compareBy(value)
        return byValue.then(byName)
    }
}
