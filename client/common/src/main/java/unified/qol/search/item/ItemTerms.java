package unified.qol.search.item;

import java.util.Arrays;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import unified.qol.core.era.EraStacks;
import unified.qol.search.match.SearchEntry;

/**
 * Item stacks to searchable entries (unified-search-v1.md §5.1, §6.2). Local names: the name the game shows (a custom
 * name or written book title when there is one) and the item's own name when it differs. English: the item name
 * resolved in English ({@link EnglishNames}), never a custom name. Aliases: the catalog's, for the item id and the
 * active language, then neutral ones. Nothing is changed on the stack. Shared by Unified Search (creative stacks,
 * recipe results) and Inventory Search (slot stacks).
 */
public final class ItemTerms {
    private ItemTerms() {
    }

    public static <K> SearchEntry<K> entry(K host, ItemStack stack, SearchLanguage language) {
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        Component itemName = EraStacks.itemName(stack);
        EnglishNames english = language.english();
        String englishName = english == null ? null : english.resolve(itemName);
        return SearchEntry.of(host, itemId, Arrays.asList(plain(stack.getHoverName()), plain(itemName)), englishName,
                language.aliases().aliasesFor(itemId, language.code()));
    }

    private static @Nullable String plain(Component name) {
        return ChatFormatting.stripFormatting(name.getString());
    }
}
