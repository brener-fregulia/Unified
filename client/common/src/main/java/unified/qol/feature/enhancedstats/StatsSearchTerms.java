package unified.qol.feature.enhancedstats;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import unified.qol.core.era.EraCalls;
import unified.qol.search.item.EnglishNames;
import unified.qol.search.item.ItemTerms;
import unified.qol.search.item.SearchLanguage;
import unified.qol.search.match.SearchEntry;

/**
 * Prepares the Unified Search entries of Enhanced Statistics rows (enhanced-statistics-v1.md §4.2, ES2). Each row keeps
 * its stable registry identity as the adapter key:
 * <ul>
 * <li>General: the statistic's translation {@code stat.<namespace>.<path>} in the active language and in English.
 * There is no alias catalog for statistics, so none is consulted (the item aliases are never reused for a statistic).
 * A statistic of a mod's own type has only its composed name.
 * <li>Items: {@link ItemTerms#entry} for an item row (names, English name and the item's aliases, as Inventory
 * Search); a block-only row has its block's names and no aliases (an item alias is not a block alias).
 * Tags are the item's, or the block's for a block-only row.
 * <li>Mobs: the entity type's description in the active language and in English; no aliases.
 * </ul>
 * Runs on the render thread when the data or the shared search resources changed, never per keystroke.
 */
final class StatsSearchTerms {
    private StatsSearchTerms() {
    }

    static StatsSearchIndexes build(StatsData data, SearchLanguage language) {
        EnglishNames english = language.english();
        List<StatsSearchIndex.Prepared> general = new ArrayList<>(data.general().size());
        for (GeneralStat row : data.general()) {
            general.add(new StatsSearchIndex.Prepared(row, SearchEntry.of((Object) row, row.id(),
                    List.of(row.name()), englishOf(english, statComponent(row.id())), List.of()), List.of()));
        }
        List<StatsSearchIndex.Prepared> items = new ArrayList<>(data.items().size());
        for (ItemStat row : data.items()) {
            items.add(item(row, language, english));
        }
        List<StatsSearchIndex.Prepared> mobs = new ArrayList<>(data.mobs().size());
        for (MobStat row : data.mobs()) {
            Identifier id = Identifier.tryParse(row.id());
            EntityType<?> type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            mobs.add(new StatsSearchIndex.Prepared(row, SearchEntry.of((Object) row, row.id(), List.of(row.name()),
                    type == null ? null : englishOf(english, type.getDescription()), List.of()), List.of()));
        }
        return new StatsSearchIndexes(StatsSearchIndex.of(false, general), StatsSearchIndex.of(true, items),
                StatsSearchIndex.of(false, mobs));
    }

    private static StatsSearchIndex.Prepared item(ItemStat row, SearchLanguage language,
            @Nullable EnglishNames english) {
        if (!row.blockOnly() && row.payload() instanceof ItemStack stack && !stack.isEmpty()) {
            List<StatsSearchIndex.Tag> tags = EraCalls.tags(stack)
                    .map(tag -> new StatsSearchIndex.Tag(tag.location().getNamespace(), tag.location().getPath()))
                    .toList();
            return new StatsSearchIndex.Prepared(row, ItemTerms.entry((Object) row, stack, language), tags);
        }
        Identifier id = Identifier.tryParse(row.id());
        Block block = id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        String englishName = null;
        List<StatsSearchIndex.Tag> tags = List.of();
        if (block != null) {
            String key = "block." + id.getNamespace() + "." + id.getPath();
            Component name = Language.getInstance().has(key) ? Component.translatable(key) : block.getName();
            englishName = englishOf(english, name);
            tags = EraCalls.tags(block.defaultBlockState())
                    .map(tag -> new StatsSearchIndex.Tag(tag.location().getNamespace(), tag.location().getPath()))
                    .toList();
        }
        return new StatsSearchIndex.Prepared(row, SearchEntry.of((Object) row, row.id(), List.of(row.name()),
                englishName, List.of()), tags);
    }

    private static @Nullable Component statComponent(String id) {
        // Only custom statistics ("namespace:path"); a mod's own statistic type is "type/key" and has no translation.
        return id.indexOf('/') >= 0 || Identifier.tryParse(id) == null ? null
                : Component.translatable("stat." + id.replace(':', '.'));
    }

    private static @Nullable String englishOf(@Nullable EnglishNames english, @Nullable Component name) {
        return english == null || name == null ? null : english.resolve(name);
    }
}
