package unified.qol.search.item;

import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What kind of item query the player typed (unified-search-v1.md §4.4; US2.1), with the conventions of Minecraft
 * 26.3's creative search (verified in {@code CreativeModeInventoryScreen.refreshSearchResults}, {@code IdSearchTree}
 * and {@code IdentifierSearchTree}):
 * <ul>
 *   <li><b>Tag</b>: the first non-blank character is {@code #}. The rest is a tag identifier: {@code #minecraft:logs}
 *       matches tags whose namespace contains {@code minecraft} and whose path contains {@code logs};
 *       {@code #logs} (no colon) matches tags whose path contains {@code logs}, in any namespace.</li>
 *   <li><b>Identifier</b>: otherwise, any {@code :}. {@code minecraft:oak_log} matches items whose registry id has a
 *       namespace containing {@code minecraft} and a path containing {@code oak_log}. Never a tag query:
 *       {@code minecraft:logs} is not {@code #minecraft:logs}.</li>
 *   <li><b>Plain text</b>: everything else, for the name matcher.</li>
 * </ul>
 * Both structured kinds are strict: plain substring tests on identifiers, lower-cased with {@link Locale#ROOT} as
 * vanilla does, no folding, aliases or fuzzy matching. The two parts are trimmed; an empty part matches every
 * namespace or path, as in vanilla. One refinement over vanilla's tag search: namespace and path must belong to the
 * same tag (vanilla intersects the two searches over all of an item's tags).
 *
 * <p>Pure and immutable; Minecraft-free.
 *
 * @param namespace the lower-case namespace part; null when the query has no colon (any namespace)
 * @param path the path part (the whole text after {@code #} without a colon)
 */
public record ItemQuerySyntax(Kind kind, String text, @Nullable String namespace, String path) {
    public enum Kind { EMPTY, PLAIN, IDENTIFIER, TAG }

    public static final ItemQuerySyntax EMPTY = new ItemQuerySyntax(Kind.EMPTY, "", null, "");

    public ItemQuerySyntax {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(path, "path");
    }

    /** Classifies the raw search-box text. */
    public static ItemQuerySyntax of(@Nullable String raw) {
        String text = raw == null ? "" : raw.strip();
        if (text.isEmpty()) {
            return EMPTY;
        }
        if (text.charAt(0) == '#') {
            return structured(Kind.TAG, text, text.substring(1));
        }
        if (text.indexOf(':') >= 0) {
            return structured(Kind.IDENTIFIER, text, text);
        }
        return new ItemQuerySyntax(Kind.PLAIN, text, null, "");
    }

    private static ItemQuerySyntax structured(Kind kind, String text, String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        if (colon < 0) {
            return new ItemQuerySyntax(kind, text, null, lower.strip());
        }
        return new ItemQuerySyntax(kind, text, lower.substring(0, colon).strip(), lower.substring(colon + 1).strip());
    }

    /** Whether the text is for the name matcher (not empty, not a tag or identifier query). */
    public static boolean isPlainText(@Nullable String raw) {
        return of(raw).kind() == Kind.PLAIN;
    }

    /**
     * Whether an identifier ({@code namespace:path}, lower case as registries store them) satisfies this structured
     * query: an item id for an identifier query, a tag id for a tag query.
     */
    public boolean matchesId(String idNamespace, String idPath) {
        return (namespace == null || idNamespace.contains(namespace)) && idPath.contains(path);
    }
}
