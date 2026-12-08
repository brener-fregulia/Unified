package unified.qol.feature.enhancedstats;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/**
 * Localized formatting of statistic values (Q-ES2). Numbers use the game language's grouping and decimal marks; unit
 * words come from translation templates through {@code unit} ({@code (unitKey, number) -> text}, for example
 * {@code ("km", "1,50")} → {@code "1,50 km"}). The thresholds are vanilla's ({@code StatFormatter}), so the same unit
 * is chosen as on the vanilla screen: the next larger unit once the value exceeds half of it. Values are read as
 * {@code long}, so sums of saturated counters cannot overflow. Not thread-safe (the JDK formats are not); one instance
 * per screen, on the render thread.
 */
public final class StatFormat {
    private final BiFunction<String, String, String> unit;
    private final NumberFormat integer;
    private final DecimalFormat twoDecimals;
    private final DecimalFormat oneDecimal;

    public StatFormat(Locale locale, BiFunction<String, String, String> unit) {
        this.unit = unit;
        this.integer = NumberFormat.getIntegerInstance(locale);
        this.twoDecimals = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(locale));
        this.oneDecimal = new DecimalFormat("#,##0.0", DecimalFormatSymbols.getInstance(locale));
    }

    public String format(StatUnit statUnit, long value) {
        return switch (statUnit) {
            case TIME -> time(value);
            case DISTANCE -> distance(value);
            case DAMAGE -> damage(value);
            case COUNT, OTHER -> count(value);
        };
    }

    public String count(long value) {
        return integer.format(value);
    }

    /** Ticks (20 per second) as s, min, h, d or y; a year is 365 days, as in vanilla. */
    public String time(long ticks) {
        double seconds = ticks / 20.0;
        double minutes = seconds / 60.0;
        double hours = minutes / 60.0;
        double days = hours / 24.0;
        double years = days / 365.0;
        if (years > 0.5) {
            return unit.apply("y", twoDecimals.format(years));
        }
        if (days > 0.5) {
            return unit.apply("d", twoDecimals.format(days));
        }
        if (hours > 0.5) {
            return unit.apply("h", twoDecimals.format(hours));
        }
        if (minutes > 0.5) {
            return unit.apply("min", twoDecimals.format(minutes));
        }
        return unit.apply("s", twoDecimals.format(seconds));
    }

    /** Centimeters as cm, m or km. */
    public String distance(long cm) {
        double meters = cm / 100.0;
        double kilometers = meters / 1000.0;
        if (kilometers > 0.5) {
            return unit.apply("km", twoDecimals.format(kilometers));
        }
        if (meters > 0.5) {
            return unit.apply("m", twoDecimals.format(meters));
        }
        return unit.apply("cm", integer.format(cm));
    }

    /** Tenths of a health point, exactly: one decimal (vanilla shows two, the second always 0). */
    public String damage(long tenths) {
        return oneDecimal.format(tenths / 10.0);
    }

    /** The JDK locale for a Minecraft language code ({@code pt_br} → pt-BR); unknown codes fall back to English. */
    public static Locale locale(@Nullable String languageCode) {
        if (languageCode == null || languageCode.isBlank()) {
            return Locale.US;
        }
        Locale locale = Locale.forLanguageTag(languageCode.replace('_', '-'));
        return locale.getLanguage().isEmpty() ? Locale.US : locale;
    }
}
