package unified.qol.feature.targetinfo;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Title of a non-player entity (BUG-TI-02, BUG-TI-02.1; target-info-v1.md §29). A custom name with visible text wins.
 * Otherwise the vanilla entity-type text in the active language and resource packs. Only when that text is itself
 * blank (a pack or language file that defines an empty string) the en_us entry of the same key is used, then,
 * as a last resort, the registry path; each such case is logged once per type with the evidence.
 */
final class EntityTitles {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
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
        return unresolved(type, description, custom);
    }

    private static Component unresolved(EntityType<?> type, Component description, Component custom) {
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        String english = english(type.getDescriptionId());
        if (REPORTED.add(path)) {
            LOGGER.warn("Feature {}: the active language gives entity type {} a blank name (description {}, custom"
                    + " name {}); showing {}", TargetInfoSettings.ID, path, description, custom,
                    english == null ? "the identifier" : "the en_us text");
        }
        return Component.literal(english != null ? english : path);
    }

    /** The en_us text of a key from the loaded resources (every pack, highest priority first), or null. */
    private static String english(String key) {
        Minecraft mc = Minecraft.getInstance();
        Identifier lang = Identifier.fromNamespaceAndPath("minecraft", "lang/en_us.json");
        for (var resource : mc.getResourceManager().getResourceStack(lang)) {
            try (var in = resource.open(); var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                if (json.has(key) && EntityDetails.hasVisibleText(json.get(key).getAsString())) {
                    return json.get(key).getAsString();
                }
            } catch (Exception e) {
                // A broken pack file: try the next one.
            }
        }
        return null;
    }
}
