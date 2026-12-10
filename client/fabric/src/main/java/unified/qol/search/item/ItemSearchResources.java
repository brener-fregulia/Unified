package unified.qol.search.item;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.client.resources.language.LanguageManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.search.alias.AliasCatalog;
import unified.qol.search.alias.AliasEntry;
import unified.qol.search.alias.AliasParser;

/**
 * The item search data shared by Unified Search and Inventory Search (unified-search-v1.md §6.2, §8, §9; US2.1): the
 * English names and alias catalog of the active language, and the generation that makes prepared search data stale.
 * Owned by no feature: each feature that searches items {@link #retain retains} it while enabled and
 * {@link #release releases} it when disabled, so either works without the other.
 *
 * <p>Every client resource reload (game start, F3+T, resource pack and language changes) advances the generation and,
 * while any feature retains the data, loads the English names and the alias catalog for the language just selected;
 * with no user nothing is loaded or kept. A retained feature that turns on later loads the data on its first search.
 * Tags synchronised to the client (joining a world, a data-pack reload) also advance the generation, so prepared tag
 * memberships are read again.
 *
 * <p>English names come from {@code ClientLanguage.loadFrom(resourceManager, ["en_us"], false)}: vanilla, mods and
 * resource packs in the game's own order. Aliases are bundled data, read from this mod's own JAR (class path), not
 * through the resource manager, so a resource pack cannot replace them: resource-pack alias overrides are not part of
 * V1 (§2). A file that fails validation is logged once per load with what was rejected; its valid entries are kept.
 *
 * <p>Render thread only: the reload listener applies there, as the game's own language manager does, and the client's
 * tag event is dispatched there.
 */
public final class ItemSearchResources {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    /** Who the log lines name: the shared data serves two features. */
    static final String OWNERS = "unified_search/inventory_search (shared item search)";
    static final Identifier RELOADER = Identifier.fromNamespaceAndPath("qol_unified", "item_search");
    private static final String ALIASES = "/assets/qol_unified/search/aliases/";
    private static final Pattern LANGUAGE_CODE = Pattern.compile("[a-z0-9_]{1,32}");

    private static volatile long generation = 1;
    private static volatile @Nullable SearchLanguage language;
    private static int users;
    private static boolean registered;

    private ItemSearchResources() {
    }

    /** Registers the reload listener (after the game's language manager) and the tag event once, at client start. */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ResourceLoader loader = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        loader.registerReloadListener(RELOADER, (ResourceManagerReloadListener) ItemSearchResources::reloaded);
        loader.addListenerOrdering(ResourceReloaderKeys.Client.LANGUAGES, RELOADER);
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
            if (client) {
                generation++;
            }
        });
    }

    /** A feature that searches items was enabled: the data is kept and reloaded for it. */
    public static synchronized void retain() {
        users++;
        generation++;
    }

    /** A feature that searches items was disabled; the last one to go drops the data. */
    public static synchronized void release() {
        if (users > 0) {
            users--;
        }
        generation++;
        if (users == 0) {
            language = null;
        }
    }

    /** How many enabled features use the data (tests and diagnostics). */
    public static synchronized int users() {
        return users;
    }

    private static void reloaded(ResourceManager resourceManager) {
        generation++;
        language = null;
        if (users() > 0) {
            language = load(Minecraft.getInstance(), resourceManager);
        }
    }

    /** Prepared search data built with an older generation is stale. */
    public static long generation() {
        return generation;
    }

    /** The language data of the current generation, loaded now if the reload did not (a feature turned on since). */
    public static SearchLanguage language() {
        SearchLanguage current = language;
        if (current == null) {
            Minecraft minecraft = Minecraft.getInstance();
            current = load(minecraft, minecraft.getResourceManager());
            language = current;
        }
        return current;
    }

    private static SearchLanguage load(Minecraft minecraft, ResourceManager resourceManager) {
        LanguageManager languages = minecraft.getLanguageManager();
        String code = languages.getSelected();
        // The game shows English when English is selected or the selected language does not exist.
        boolean englishShown = "en_us".equals(code) || languages.getLanguage(code) == null;
        EnglishNames english = null;
        if (!englishShown) {
            try {
                english = EnglishNames.of(ClientLanguage.loadFrom(resourceManager, List.of("en_us"), false));
            } catch (RuntimeException e) {
                LOGGER.warn("Feature {}: English names could not be loaded; searching {} names only",
                        OWNERS, code, e);
            }
        }
        return new SearchLanguage(code, english, aliases(code));
    }

    /** The bundled catalog for {@code code} plus language-neutral aliases; empty when there is none. */
    static AliasCatalog aliases(String code) {
        Map<String, List<AliasEntry>> entries = new LinkedHashMap<>();
        for (String language : List.of(code, AliasCatalog.NEUTRAL)) {
            if (!LANGUAGE_CODE.matcher(language).matches()) {
                continue;
            }
            String file = language + ".json";
            try (InputStream in = ItemSearchResources.class.getResourceAsStream(ALIASES + file)) {
                if (in == null) {
                    continue;
                }
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    AliasParser.Result result = AliasParser.parse(file, reader);
                    if (!result.problems().isEmpty()) {
                        LOGGER.warn("Feature {}: {} alias problem(s) in {}, those entries are ignored: {}",
                                OWNERS, result.problems().size(), file, result.problems());
                    }
                    entries.put(language, result.entries());
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Feature {}: alias file {} could not be read; no aliases from it",
                        OWNERS, file, e);
            }
        }
        return AliasCatalog.of(entries);
    }
}
