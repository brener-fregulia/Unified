package unified.qol.feature.enhancedstats

import unified.qol.search.SearchText
import unified.qol.search.SearchableText

/** The Items tab's statistic columns, in vanilla's order. */
enum class ItemColumn(@get:JvmName("id") val id: String) {
    MINED("mined"),
    BROKEN("broken"),
    CRAFTED("crafted"),
    USED("used"),
    PICKED_UP("picked_up"),
    DROPPED("dropped"),
}

/**
 * One General-tab statistic. [value] is the client's counter value; the text fields are built once, when the rows are
 * built from the counter (on open and when the server sends statistics), never while drawing.
 */
class GeneralStat(
    @get:JvmName("id") val id: String,
    @get:JvmName("name") val name: String,
    @get:JvmName("unit") val unit: StatUnit,
    @get:JvmName("value") val value: Int,
    @get:JvmName("formatted") val formatted: String,
) {
    internal val sortName: String = SearchText.fold(name)
    @get:JvmName("text")
    val text: SearchableText = SearchableText.of(name, id)
}

/**
 * One Items-tab row: an item, or a block whose mined count the vanilla screen cannot show ([blockOnly], Q-ES3).
 * [values] holds one entry per [ItemColumn]; -1 means "not applicable" (an item that is not a block has no mined
 * count; a block-only row has only a mined count), which is drawn as vanilla's "-" and never counted as 0.
 * [payload] is the item stack drawn as the icon, opaque here.
 */
class ItemStat(
    @get:JvmName("id") val id: String,
    @get:JvmName("name") val name: String,
    values: IntArray,
    formatted: List<String>,
    @get:JvmName("blockOnly") val blockOnly: Boolean,
    @get:JvmName("payload") val payload: Any?,
) {
    private val values: IntArray = values.copyOf()
    private val formatted: List<String> = formatted.toList()
    internal val sortName: String = SearchText.fold(name)
    @get:JvmName("text")
    val text: SearchableText = SearchableText.of(name, id)

    init {
        require(this.values.size == ItemColumn.entries.size && this.formatted.size == this.values.size)
    }

    fun value(column: ItemColumn): Int = values[column.ordinal]

    fun formatted(column: ItemColumn): String = formatted[column.ordinal]
}

/** One Mobs-tab row: an entity type with its two counters. */
class MobStat(
    @get:JvmName("id") val id: String,
    @get:JvmName("name") val name: String,
    @get:JvmName("killed") val killed: Int,
    @get:JvmName("killedBy") val killedBy: Int,
    @get:JvmName("killedText") val killedText: String,
    @get:JvmName("killedByText") val killedByText: String,
) {
    internal val sortName: String = SearchText.fold(name)
    @get:JvmName("text")
    val text: SearchableText = SearchableText.of(name, id)
}

/**
 * An exact sum of counters (enhanced-statistics-v1.md §4.1). Each source is an `int` that Minecraft saturates at
 * `Integer.MAX_VALUE`; the sum is a `Long`, and [saturated] says a source hit the cap, so the true total is at least
 * [sum] ("≥" on screen). [sources] counts the contributing counters.
 */
class StatTotal(
    @get:JvmName("sum") val sum: Long,
    @get:JvmName("saturated") val saturated: Boolean,
    @get:JvmName("sources") val sources: Int,
) {
    companion object {
        /** Sums the non-negative values; negative values mean "not applicable" and are skipped, never read as 0. */
        @JvmStatic
        fun of(values: Iterable<Int>): StatTotal {
            var sum = 0L
            var saturated = false
            var sources = 0
            for (v in values) {
                if (v < 0) continue
                sum += v
                sources++
                if (v == Int.MAX_VALUE) saturated = true
            }
            return StatTotal(sum, saturated, sources)
        }
    }
}
