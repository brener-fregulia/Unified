package unified.qol.feature.enhancedstats

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale

/**
 * The unit groups of Minecraft 26.3's statistic formatters (enhanced-statistics-v1.md §2.2), in display order. A
 * statistic's group comes from its formatter: `TIME` (ticks), `DISTANCE` (centimeters), `DIVIDE_BY_TEN` (tenths of a
 * health point), `DEFAULT` (a plain count), anything else (a mod's own formatter).
 */
enum class StatUnit(@get:JvmName("id") val id: String) {
    TIME("time"),
    DISTANCE("distance"),
    DAMAGE("damage"),
    COUNT("count"),
    OTHER("other"),
}

/**
 * Localized formatting of statistic values (Q-ES2). Numbers use the game language's grouping and decimal marks; unit
 * words come from translation templates through [unit] (`(unitKey, number) -> text`, for example `("km", "1,50")` →
 * `"1,50 km"`). The thresholds are vanilla's (`StatFormatter`), so the same unit is chosen as on the vanilla screen:
 * the next larger unit once the value exceeds half of it. Values are read as `Long`, so sums of saturated counters
 * cannot overflow. Not thread-safe (the JDK formats are not); one instance per screen, on the render thread.
 */
class StatFormat(locale: Locale, private val unit: (String, String) -> String) {
    private val integer: NumberFormat = NumberFormat.getIntegerInstance(locale)
    private val twoDecimals = DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(locale))
    private val oneDecimal = DecimalFormat("#,##0.0", DecimalFormatSymbols.getInstance(locale))

    fun format(statUnit: StatUnit, value: Long): String = when (statUnit) {
        StatUnit.TIME -> time(value)
        StatUnit.DISTANCE -> distance(value)
        StatUnit.DAMAGE -> damage(value)
        StatUnit.COUNT, StatUnit.OTHER -> count(value)
    }

    fun count(value: Long): String = integer.format(value)

    /** Ticks (20 per second) as s, min, h, d or y; a year is 365 days, as in vanilla. */
    fun time(ticks: Long): String {
        val seconds = ticks / 20.0
        val minutes = seconds / 60.0
        val hours = minutes / 60.0
        val days = hours / 24.0
        val years = days / 365.0
        return when {
            years > 0.5 -> unit("y", twoDecimals.format(years))
            days > 0.5 -> unit("d", twoDecimals.format(days))
            hours > 0.5 -> unit("h", twoDecimals.format(hours))
            minutes > 0.5 -> unit("min", twoDecimals.format(minutes))
            else -> unit("s", twoDecimals.format(seconds))
        }
    }

    /** Centimeters as cm, m or km. */
    fun distance(cm: Long): String {
        val meters = cm / 100.0
        val kilometers = meters / 1000.0
        return when {
            kilometers > 0.5 -> unit("km", twoDecimals.format(kilometers))
            meters > 0.5 -> unit("m", twoDecimals.format(meters))
            else -> unit("cm", integer.format(cm))
        }
    }

    /** Tenths of a health point, exactly: one decimal (vanilla shows two, the second always 0). */
    fun damage(tenths: Long): String = oneDecimal.format(tenths / 10.0)

    companion object {
        /** The JDK locale for a Minecraft language code (`pt_br` → pt-BR); unknown codes fall back to English. */
        @JvmStatic
        fun locale(languageCode: String?): Locale {
            if (languageCode.isNullOrBlank()) return Locale.US
            val locale = Locale.forLanguageTag(languageCode.replace('_', '-'))
            return if (locale.language.isEmpty()) Locale.US else locale
        }
    }
}
