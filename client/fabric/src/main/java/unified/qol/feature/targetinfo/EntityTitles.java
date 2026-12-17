package unified.qol.feature.targetinfo;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Title of a non-player entity (BUG-TI-02, BUG-TI-02.1, BUG-TI-02.2; target-info-v1.md §29). In order:
 * <ol>
 *   <li>a custom name with visible text (identifier-like names included);</li>
 *   <li>the entity-type text the game resolves (active language, resource packs, mods), kept as a translatable
 *       component so it follows the language;</li>
 *   <li>when that text is blank (a pack that blanks the name, as some GUI packs do to hide container titles), the
 *       highest-priority entry with visible text in the active language: a lower-priority pack, a mod, and at the
 *       bottom of the stack the vanilla file of that language;</li>
 *   <li>then the en_us entry the same way;</li>
 *   <li>the registry path only when no layer has readable text.</li>
 * </ol>
 * Steps 3 to 5 are read by {@link TranslationRecovery}, cached per language load; the game's language is never
 * changed, so vanilla nameplates and every other screen keep the pack's text. Each recovered type is logged once
 * per language with the pack that blanked it.
 */
final class EntityTitles {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    /** Bound on the diagnostics: one line per type and language, never more than this many in a session. */
    private static final int MAX_REPORTS = 256;
    private static final Set<String> REPORTED = new HashSet<>();

    private EntityTitles() {
    }

    static Component of(Entity entity) {
        Component custom = entity.getCustomName();
        if (custom != null && EntityDetails.hasVisibleText(custom.getString())) {
            return entity.getName();
        }
        EntityType<?> type = entity.getType();
        Component description = type.getDescription();
        if (EntityDetails.hasVisibleText(description.getString())) {
            return description;
        }
        return recovered(type);
    }

    private static Component recovered(EntityType<?> type) {
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        unified.qol.core.text.TranslationRecovery.Result result =
                unified.qol.core.text.TranslationRecovery.resolve(type.getDescriptionId());
        String text = result.text() != null ? result.text() : path;
        if (REPORTED.size() < MAX_REPORTS && REPORTED.add(path + "/" + result.language())) {
            LOGGER.warn("Feature {}: entity type {} has a blank name in {} (blank entry from pack {}); showing {}",
                    TargetInfoSettings.ID, path, result.language(), result.blankPack(), switch (result.step()) {
                        case ACTIVE_LANGUAGE -> "the " + result.language() + " text from pack " + result.textPack();
                        case ENGLISH -> "the en_us text from pack " + result.textPack();
                        case NONE -> "the identifier: no language layer has text for it";
                    });
        }
        return Component.literal(text);
    }
}
