package unified.qol.search.item;

import java.util.Objects;
import java.util.function.Function;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.jspecify.annotations.Nullable;

/**
 * English item names without touching the game's language (unified-search-v1.md §6.2). The table is the one
 * {@code ClientLanguage.loadFrom(resourceManager, ["en_us"], false)} builds, so it has vanilla, mod and resource pack
 * translations with the game's own pack order; the active {@link Language} instance is never replaced.
 *
 * <p>A name resolves when it is built only from translation keys without arguments and literal text: every plain
 * item, block, potion, tipped arrow, shield colour and lodestone compass name. A translation with arguments (a named
 * player head, "%s's Head"), a template containing {@code %}, a missing key without fallback or any other content
 * (score, selector, key bind, NBT) gives no English name; the entry then keeps only its active-language names.
 */
public final class EnglishNames {
    private static final int MAX_DEPTH = 8;

    private final Function<String, @Nullable String> lookup;

    EnglishNames(Function<String, @Nullable String> lookup) {
        this.lookup = Objects.requireNonNull(lookup, "lookup");
    }

    public static EnglishNames of(Language english) {
        return new EnglishNames(key -> english.has(key) ? english.getOrDefault(key, key) : null);
    }

    /** The English text of {@code name}, or null when it cannot be resolved safely. */
    public @Nullable String resolve(Component name) {
        StringBuilder out = new StringBuilder();
        return append(out, name, 0) ? out.toString() : null;
    }

    private boolean append(StringBuilder out, Component component, int depth) {
        if (depth > MAX_DEPTH) {
            return false;
        }
        ComponentContents contents = component.getContents();
        if (contents instanceof TranslatableContents translatable) {
            if (translatable.getArgs().length != 0) {
                return false;
            }
            String text = lookup.apply(translatable.getKey());
            if (text == null) {
                text = translatable.getFallback();
            }
            if (text == null || text.indexOf('%') >= 0) {
                return false;
            }
            out.append(text);
        } else if (contents instanceof PlainTextContents plain) {
            out.append(plain.text());
        } else {
            return false;
        }
        for (Component sibling : component.getSiblings()) {
            if (!append(out, sibling, depth + 1)) {
                return false;
            }
        }
        return true;
    }
}
