package unified.qol.search.alias;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import unified.client.text.SearchFold;

/**
 * Reads and validates one alias file (unified-search-v1.md §8), schema version 1:
 *
 * <pre>{@code
 * {"schemaVersion": 1,
 *  "aliases": {"minecraft:flint_and_steel": [
 *      {"alias": "isqueiro", "category": "historical", "source": "..."}]}}
 * }</pre>
 *
 * <p>Policy for bad data, every rejection reported as an {@link AliasProblem}, nothing dropped silently:
 * <ul>
 *   <li>The whole file is rejected (no entries) when it is not strict JSON (a repeated key included), not an object, has another or no
 *       {@code schemaVersion}, has no {@code aliases} object or has an unknown top-level key.</li>
 *   <li>An item key is rejected with all its entries when it is not an identifier ({@code namespace:path}, the
 *       characters Minecraft allows) or its value is not an array.</li>
 *   <li>An entry is rejected when it is not an object, has an unknown key, a missing or non-string {@code alias}
 *       or {@code category}, an unknown category, a blank alias or one with surrounding spaces or control
 *       characters, an alias the host's own syntax would take ({@code :} or a leading {@code #}), a blank
 *       {@code source}, a {@code historical} alias without a source, or an alias equal (folded) to an earlier one of
 *       the same item.</li>
 * </ul>
 * Valid entries of the same file are kept. An identifier of a mod that is not installed is valid: it is never looked
 * up. Checks that need game data (current names, the vanilla item list) are in {@link #check}, which takes that data
 * as plain maps so tests can run without the game.
 */
public final class AliasParser {
    public static final int SCHEMA_VERSION = 1;
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Set<String> ENTRY_KEYS = Set.of("alias", "category", "source");
    private static final Set<String> FILE_KEYS = Set.of("schemaVersion", "aliases");

    private AliasParser() {
    }

    /** The valid entries of a file and the problems found; {@code file} names it in problem locations. */
    public record Result(List<AliasEntry> entries, List<AliasProblem> problems) {
        public Result {
            entries = List.copyOf(entries);
            problems = List.copyOf(problems);
        }
    }

    public static Result parse(String file, Reader reader) {
        List<AliasProblem> problems = new ArrayList<>();
        JsonObject root = readObject(file, reader, problems);
        if (root == null) {
            return new Result(List.of(), problems);
        }
        for (String key : root.keySet()) {
            if (!FILE_KEYS.contains(key)) {
                problems.add(new AliasProblem(file, "unknown key '" + key + "'; file rejected"));
            }
        }
        JsonElement version = root.get("schemaVersion");
        if (!isInt(version, SCHEMA_VERSION)) {
            problems.add(new AliasProblem(file, "schemaVersion must be " + SCHEMA_VERSION + ", found " + version
                    + "; file rejected"));
        }
        JsonElement aliases = root.get("aliases");
        if (aliases == null || !aliases.isJsonObject()) {
            problems.add(new AliasProblem(file, "'aliases' must be an object; file rejected"));
        }
        if (!problems.isEmpty()) {
            return new Result(List.of(), problems);
        }
        List<AliasEntry> entries = new ArrayList<>();
        for (Map.Entry<String, JsonElement> item : aliases.getAsJsonObject().entrySet()) {
            String itemId = item.getKey();
            String where = file + " " + itemId;
            if (!IDENTIFIER.matcher(itemId).matches()) {
                problems.add(new AliasProblem(where, "not an item identifier (namespace:path); item rejected"));
                continue;
            }
            if (!item.getValue().isJsonArray()) {
                problems.add(new AliasProblem(where, "must be an array of alias objects; item rejected"));
                continue;
            }
            JsonArray list = item.getValue().getAsJsonArray();
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < list.size(); i++) {
                AliasEntry entry = entry(itemId, list.get(i), where + "[" + i + "]", problems);
                if (entry != null && !seen.add(SearchFold.fold(entry.alias()))) {
                    problems.add(new AliasProblem(where + "[" + i + "]",
                            "duplicate alias '" + entry.alias() + "'; entry rejected"));
                } else if (entry != null) {
                    entries.add(entry);
                }
            }
        }
        return new Result(entries, problems);
    }

    /**
     * Checks that need game data: an alias equal (folded) to the item's current name in that language
     * ({@code currentNames}: item id to name) and a {@code minecraft:} id that is not a vanilla item
     * ({@code vanillaItems}). Other namespaces are not checked (their mod may be absent).
     */
    public static List<AliasProblem> check(String file, List<AliasEntry> entries, Map<String, String> currentNames,
            Set<String> vanillaItems) {
        List<AliasProblem> problems = new ArrayList<>();
        for (AliasEntry entry : entries) {
            String where = file + " " + entry.itemId();
            if (entry.itemId().startsWith("minecraft:") && !vanillaItems.contains(entry.itemId())) {
                problems.add(new AliasProblem(where, "unknown vanilla item"));
            }
            String current = currentNames.get(entry.itemId());
            if (current != null && SearchFold.fold(current).equals(SearchFold.fold(entry.alias()))) {
                problems.add(new AliasProblem(where, "alias '" + entry.alias() + "' is the current name"));
            }
        }
        return problems;
    }

    private static @Nullable AliasEntry entry(String itemId, JsonElement element, String where,
            List<AliasProblem> problems) {
        if (!element.isJsonObject()) {
            return reject(problems, where, "must be an object");
        }
        JsonObject object = element.getAsJsonObject();
        for (String key : object.keySet()) {
            if (!ENTRY_KEYS.contains(key)) {
                return reject(problems, where, "unknown key '" + key + "'");
            }
        }
        String alias = string(object.get("alias"));
        if (alias == null) {
            return reject(problems, where, "'alias' must be a string");
        }
        if (alias.isBlank() || !alias.strip().equals(alias) || alias.chars().anyMatch(Character::isISOControl)) {
            return reject(problems, where, "alias '" + alias + "' is blank, padded or has control characters");
        }
        if (alias.indexOf(':') >= 0 || alias.startsWith("#")) {
            return reject(problems, where, "alias '" + alias + "' uses the host's identifier or tag syntax");
        }
        String categoryId = string(object.get("category"));
        AliasCategory category = categoryId == null ? null : AliasCategory.fromId(categoryId);
        if (category == null) {
            return reject(problems, where, "'category' must be one of historical, regional, community, "
                    + "abbreviation; found " + object.get("category"));
        }
        JsonElement sourceElement = object.get("source");
        String source = string(sourceElement);
        if (sourceElement != null && (source == null || source.isBlank())) {
            return reject(problems, where, "'source' must be a non-blank string");
        }
        if (category == AliasCategory.HISTORICAL && source == null) {
            return reject(problems, where, "a historical alias needs a 'source'");
        }
        return new AliasEntry(itemId, alias, category, source);
    }

    private static @Nullable AliasEntry reject(List<AliasProblem> problems, String where, String message) {
        problems.add(new AliasProblem(where, message + "; entry rejected"));
        return null;
    }

    private static @Nullable JsonObject readObject(String file, Reader text, List<AliasProblem> problems) {
        try (JsonReader reader = new JsonReader(text)) {
            reader.setStrictness(Strictness.STRICT);
            JsonElement element = read(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT || !element.isJsonObject()) {
                problems.add(new AliasProblem(file, "not a single JSON object; file rejected"));
                return null;
            }
            return element.getAsJsonObject();
        } catch (JsonParseException | IOException | IllegalStateException e) {
            problems.add(new AliasProblem(file, "invalid JSON (" + e.getMessage() + "); file rejected"));
            return null;
        }
    }

    /** Strict JSON into a tree, like {@code JsonParser}, but a repeated object key is an error, not "last wins". */
    private static JsonElement read(JsonReader reader) throws IOException {
        switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                JsonObject object = new JsonObject();
                reader.beginObject();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if (object.has(name)) {
                        throw new JsonParseException("duplicate key '" + name + "' at " + reader.getPath());
                    }
                    object.add(name, read(reader));
                }
                reader.endObject();
                return object;
            }
            case BEGIN_ARRAY -> {
                JsonArray array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) {
                    array.add(read(reader));
                }
                reader.endArray();
                return array;
            }
            case STRING -> {
                return new JsonPrimitive(reader.nextString());
            }
            case NUMBER -> {
                return new JsonPrimitive(new BigDecimal(reader.nextString()));
            }
            case BOOLEAN -> {
                return new JsonPrimitive(reader.nextBoolean());
            }
            case NULL -> {
                reader.nextNull();
                return JsonNull.INSTANCE;
            }
            default -> throw new JsonParseException("unexpected " + reader.peek() + " at " + reader.getPath());
        }
    }

    private static @Nullable String string(@Nullable JsonElement element) {
        return element instanceof JsonPrimitive primitive && primitive.isString() ? primitive.getAsString() : null;
    }

    private static boolean isInt(@Nullable JsonElement element, int expected) {
        return element instanceof JsonPrimitive primitive && primitive.isNumber()
                && primitive.getAsString().equals(Integer.toString(expected));
    }
}
