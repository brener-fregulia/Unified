package unified.qol.feature.unifiedsearch;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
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
 * Language data and the resource generation (unified-search-v1.md §6.2, §8, §9).
 *
 * <p>Every client resource reload (game start, F3+T, resource pack and language changes) advances the resource
 * generation, which makes every snapshot stale, and, while the feature is on, loads the English names and the alias
 * catalog for the language just selected; switched off, nothing is loaded. If the feature is turned on later, the
 * data is loaded on the first search. Switching the feature also advances the generation and drops the data.
 *
 * <p>English names come from {@code ClientLanguage.loadFrom(resourceManager, ["en_us"], false)}: vanilla, mods and
 * resource packs in the game's own order. Aliases are bundled data, read from this mod's own JAR (class path), not
 * through the resource manager, so a resource pack cannot replace them: resource-pack alias overrides are not part of
 * V1 (§2). A file that fails validation is logged once per load with what was rejected; its valid entries are kept.
 *
 * <p>Render thread only: the reload listener applies there, as the game's own language manager does.
 */
public final class UnifiedSearchResources {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    static final Identifier RELOADER = Identifier.fromNamespaceAndPath("qol_unified", "unified_search");
    private static final String ALIASES = "/assets/qol_unified/search/aliases/";
    private static final Pattern LANGUAGE_CODE = Pattern.compile("[a-z0-9_]{1,32}");

    private static volatile long generation = 1;
    private static volatile @Nullable SearchLanguage language;
    private static boolean registered;
    // Set by register(), in the game only: drops the current connection's snapshots.
    private static @Nullable Runnable dropSnapshots;

    private UnifiedSearchResources() {
    }

    /** Registers the reload listener once, at client start; it runs after the game's language manager. */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ResourceLoader loader = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        loader.registerReloadListener(RELOADER, (ResourceManagerReloadListener) UnifiedSearchResources::reloaded);
        loader.addListenerOrdering(ResourceReloaderKeys.Client.LANGUAGES, RELOADER);
        dropSnapshots = () -> {
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            if (connection != null) {
                ((UnifiedSearchTrees) connection.searchTrees()).qolUnified$searchHosts().drop();
            }
        };
    }

    private static void reloaded(ResourceManager resourceManager) {
        generation++;
        language = null;
        if (UnifiedSearchFeature.isActive()) {
            language = load(Minecraft.getInstance(), resourceManager);
        }
    }

    /** Advances the generation and drops the language data and the current connection's snapshots. */
    static void invalidate() {
        generation++;
        language = null;
        Runnable drop = dropSnapshots;
        if (drop != null) {
            drop.run();
        }
    }

    static long generation() {
        return generation;
    }

    /** The language data of the current generation, loaded now if the reload did not (feature turned on since). */
    static SearchLanguage language() {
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
                        UnifiedSearchSettings.ID, code, e);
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
            try (InputStream in = UnifiedSearchResources.class.getResourceAsStream(ALIASES + file)) {
                if (in == null) {
                    continue;
                }
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    AliasParser.Result result = AliasParser.parse(file, reader);
                    if (!result.problems().isEmpty()) {
                        LOGGER.warn("Feature {}: {} alias problem(s) in {}, those entries are ignored: {}",
                                UnifiedSearchSettings.ID, result.problems().size(), file, result.problems());
                    }
                    entries.put(language, result.entries());
                }
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Feature {}: alias file {} could not be read; no aliases from it",
                        UnifiedSearchSettings.ID, file, e);
            }
        }
        return AliasCatalog.of(entries);
    }
}
