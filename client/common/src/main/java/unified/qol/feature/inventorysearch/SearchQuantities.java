package unified.qol.feature.inventorysearch;

import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** Locale of the active language, independent of the system locale. */
final class SearchQuantities {
    private static final String PREFIX = "qol_unified.inventory_search.";
    private final NumberFormat numbers;
    private final Locale locale;

    SearchQuantities(String language) {
        locale = Locale.forLanguageTag(language.replace('_', '-'));
        numbers = NumberFormat.getIntegerInstance(locale);
    }

    String format(long count, boolean partial) {
        return qualify(numbers.format(count), partial);
    }

    String compact(long count, boolean partial) {
        var compact = NumberFormat.getCompactNumberInstance(locale, NumberFormat.Style.SHORT);
        compact.setRoundingMode(RoundingMode.DOWN);
        return Component.translatable(PREFIX + (partial ? "lower_bound" : "approximate"),
                compact.format(count)).getString();
    }

    private static String qualify(String count, boolean partial) {
        return partial ? Component.translatable(PREFIX + "lower_bound", count).getString() : count;
    }

    Component label(long units, boolean partial) {
        return Component.translatable(PREFIX + "total", format(units, partial));
    }

    List<Component> breakdown(SlotMatches.Totals totals) {
        List<Component> lines = new ArrayList<>();
        lines.add(label(totals.units(), totals.partial()));
        lines.add(Component.translatable(PREFIX + "direct", numbers.format(totals.direct())));
        lines.add(Component.translatable(PREFIX + "inside", format(totals.nested(), totals.partial())));
        lines.add(Component.translatable(PREFIX + "stacks", format(totals.stacks(), totals.partial())));
        lines.add(Component.translatable(PREFIX + "containers", format(totals.containers(), totals.partial())));
        if (totals.partial()) lines.add(Component.translatable(PREFIX + "partial").withStyle(ChatFormatting.GOLD));
        return lines;
    }
}
