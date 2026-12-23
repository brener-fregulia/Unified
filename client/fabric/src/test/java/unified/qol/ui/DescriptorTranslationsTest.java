package unified.qol.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import unified.qol.Features;
import unified.qol.core.ApplyMode;
import unified.qol.core.Feature;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor;

/**
 * {@link DescriptorTranslations} (Kotlin until R2.2) lists the keys a descriptor needs: every production feature has
 * all of its settings texts in both languages.
 */
class DescriptorTranslationsTest {
    private Set<String> keys(String lang) throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/assets/qol_unified/lang/" + lang + ".json")) {
            return new Gson().fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), JsonObject.class)
                    .keySet();
        }
    }

    @Test
    void listsTheKeysOfADescriptor() {
        var descriptor = new FeatureDescriptor("demo", FeatureCategory.AUDIO, true, ApplyMode.LIVE,
                List.of(new SettingDescriptor.EnumSetting("mode", "a", List.of("a", "b"), ApplyMode.LIVE)),
                List.of());
        assertEquals(List.of("qol_unified.feature.demo.name", "qol_unified.feature.demo.description",
                "qol_unified.feature.demo.setting.mode", "qol_unified.feature.demo.setting.mode.a",
                "qol_unified.feature.demo.setting.mode.b"), DescriptorTranslations.requiredKeys(descriptor));
        assertEquals(List.of("qol_unified.feature.demo.setting.mode.b"),
                DescriptorTranslations.missing(descriptor, Set.copyOf(
                        DescriptorTranslations.requiredKeys(descriptor).subList(0, 4))));
    }

    @Test
    void everyProductionFeatureIsTranslatedInBothLanguages() throws Exception {
        Set<String> en = keys("en_us");
        Set<String> pt = keys("pt_br");
        var features = Features.createRegistry().features();
        // SA3.3: 16; ED0–ED2 adds Enhanced Debug: 17; Light1–3 adds Light Overlay: 18; CA1–3 adds Container Access: 19. Suspended Inventory Sort is no production feature
        // (src/suspended).
        assertEquals(19, features.size());
        assertTrue(features.stream().noneMatch(f -> f.descriptor().id().equals("inventory_sort")));
        for (Feature feature : features) {
            FeatureDescriptor d = feature.descriptor();
            assertTrue(DescriptorTranslations.missing(d, en).isEmpty(), d.id() + " en_us");
            assertTrue(DescriptorTranslations.missing(d, pt).isEmpty(), d.id() + " pt_br");
        }
    }

    /** Suspended Inventory Sort keeps its texts in both languages beside its sources, outside every client. */
    @Test
    void suspendedInventorySortIsTranslatedInBothLanguages() throws Exception {
        FeatureDescriptor d = new unified.qol.feature.inventorysort.InventorySort().descriptor();
        for (String lang : List.of("en_us", "pt_br")) {
            Set<String> keys = new java.util.HashSet<>(keys(lang));
            try (InputStream in = getClass().getResourceAsStream("/assets/qol_unified_suspended/lang/" + lang
                    + ".json")) {
                keys.addAll(new Gson().fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8),
                        JsonObject.class).keySet());
            }
            assertTrue(DescriptorTranslations.missing(d, keys).isEmpty(), "inventory_sort " + lang + ": "
                    + DescriptorTranslations.missing(d, keys));
            assertTrue(keys(lang).stream().noneMatch(k -> k.startsWith("qol_unified.feature.inventory_sort.")),
                    "no Inventory Sort text in the distributed " + lang);
        }
    }
}
