package unified.qol.core.text;

import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * Readable text for a translation key whose effective text is blank (BUG-TI-02.2; target-info-v1.md §29.3), read from
 * the same language files the game loaded, without touching the game's {@link Language}: the highest-priority entry
 * with visible text in the active language (a lower-priority resource pack, a mod, then the vanilla file at the
 * bottom of the stack), else in en_us. Nothing is hardcoded and every namespace is read, so modded keys work too.
 *
 * <p>Cost: nothing at all while every title has text. The first blank key after a load reads the active language's
 * and en_us's files once, keeping only the keys that are blank in the game's language; every later lookup is a map
 * read. The data is tied to the {@link Language} instance the game installs on each language reload (language
 * change, resource pack change, F3+T), so a reload makes it stale and the next blank key reads the files again.
 *
 * <p>Render thread only. Shared through the Core (SA3.3): Target Info's entity titles and Inventory Tabs' container
 * and Shulker Box titles use it, never changing the game's translations.
 */
public final class TranslationRecovery {
    /** Where a title came from, for diagnostics and tests. */
    public enum Step {
        ACTIVE_LANGUAGE,
        ENGLISH,
        NONE
    }

    /** The text to show ({@code null} for {@link Step#NONE}) and the evidence for the log line. */
    public record Result(@Nullable String text, Step step, String language, @Nullable String textPack,
            @Nullable String blankPack) {
    }

    private record Tables(String language, Map<String, TranslationLayers.Recovery> active,
            Map<String, TranslationLayers.Recovery> english) {
    }

    private static final String ENGLISH = "en_us";
    private static WeakReference<Language> builtFor = new WeakReference<>(null);
    private static @Nullable Tables tables;
    private static int builds;

    private TranslationRecovery() {
    }

    /** How many times the language files were read since start (game tests check the cache with it). */
    public static int builds() {
        return builds;
    }

    /**
     * Whether a text shows anything: some code point that is not whitespace, a space character or a control
     * character (a resource pack may blank a title with spaces or invisible characters).
     */
    public static boolean visible(@Nullable String text) {
        return text != null && text.codePoints().anyMatch(c -> !Character.isWhitespace(c)
                && !Character.isSpaceChar(c) && !Character.isISOControl(c));
    }

    public static Result resolve(String key) {
        Tables t = current();
        TranslationLayers.Recovery active = t.active.get(key);
        TranslationLayers.Recovery english = t.english.get(key);
        String blankPack = active != null && active.blankPack() != null ? active.blankPack()
                : english != null ? english.blankPack() : null;
        if (active != null && active.text() != null) {
            return new Result(active.text(), Step.ACTIVE_LANGUAGE, t.language, active.textPack(), blankPack);
        }
        if (english != null && english.text() != null) {
            return new Result(english.text(), Step.ENGLISH, t.language, english.textPack(), blankPack);
        }
        return new Result(null, Step.NONE, t.language, null, blankPack);
    }

    private static Tables current() {
        Language language = Language.getInstance();
        Tables t = tables;
        if (t == null || builtFor.get() != language) {
            t = load(language);
            tables = t;
            builtFor = new WeakReference<>(language);
            builds++;
        }
        return t;
    }

    private static Tables load(Language language) {
        Minecraft minecraft = Minecraft.getInstance();
        ResourceManager resources = minecraft.getResourceManager();
        LanguageManager languages = minecraft.getLanguageManager();
        String code = languages.getSelected();
        // The game shows English when English is selected or the selected language does not exist.
        boolean englishShown = ENGLISH.equals(code) || languages.getLanguage(code) == null;
        Predicate<String> blank = key -> !visible(language.getOrDefault(key));
        Map<String, TranslationLayers.Recovery> english = read(resources, ENGLISH, blank);
        Map<String, TranslationLayers.Recovery> active = englishShown ? Map.of() : read(resources, code, blank);
        return new Tables(englishShown ? ENGLISH : code, active, english);
    }

    /** The layers of one language, in {@code ClientLanguage.loadFrom}'s order; an unreadable file is skipped. */
    private static Map<String, TranslationLayers.Recovery> read(ResourceManager resources, String code,
            Predicate<String> keep) {
        TranslationLayers layers = new TranslationLayers(keep);
        String path = "lang/" + code + ".json";
        for (String namespace : resources.getNamespaces()) {
            Identifier id = Identifier.tryBuild(namespace, path);
            if (id == null) {
                continue;
            }
            List<Resource> stack = resources.getResourceStack(id);
            for (Resource resource : stack) {
                String pack = resource.sourcePackId();
                try (InputStream in = resource.open()) {
                    Language.loadFromJson(in, (key, value) -> layers.add(pack, key, value));
                } catch (Exception e) {
                    // The game already logged this file when it loaded the language; the other layers still count.
                }
            }
        }
        return layers.build();
    }
}
