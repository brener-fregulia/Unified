package unified.qol.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import unified.qol.Features;
import unified.qol.core.Feature;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor;
import unified.qol.feature.foodhud.FoodHudSettings;
import unified.qol.feature.keyboardmap.KeyboardMapTexts;
import unified.qol.feature.soundcontrol.SoundControlTexts;
import unified.qol.feature.shulkerpreview.ShulkerPreviewTexts;
import unified.qol.feature.targetinfo.TargetInfoTexts;
import java.io.InputStreamReader;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** AC-12: every translation key used by the UI and by registered features exists in both languages. */
class LocalizationTest {
    private static JsonObject load(String language) throws Exception {
        String path = "/assets/qol_unified/lang/" + language + ".json";
        try (var stream = LocalizationTest.class.getResourceAsStream(path)) {
            assertTrue(stream != null, "missing " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<String> requiredKeys() throws Exception {
        var keys = new ArrayList<String>();
        for (var field : UiKeys.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                keys.add((String) field.get(null));
            }
        }
        for (FeatureCategory category : FeatureCategory.values()) {
            keys.add(UiKeys.category(category));
        }
        for (Feature feature : Features.createRegistry().features()) {
            FeatureDescriptor d = feature.descriptor();
            keys.add(d.nameKey());
            keys.add(d.descriptionKey());
            d.conflicts().forEach(c -> keys.add(c.reasonKey()));
            for (SettingDescriptor setting : d.settings()) {
                keys.add(setting.nameKey(d.id()));
                if (setting instanceof SettingDescriptor.EnumSetting e) {
                    e.values().forEach(v -> keys.add(UiKeys.enumValue(d.id(), e.key(), v)));
                }
            }
        }
        keys.add(FoodHudSettings.DEBUG_LINE_KEY);
        for (var field : ShulkerPreviewTexts.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                keys.add((String) field.get(null));
            }
        }
        for (var field : TargetInfoTexts.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                keys.add((String) field.get(null));
            }
        }
        for (var field : SoundControlTexts.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                keys.add((String) field.get(null));
            }
        }
        for (var field : KeyboardMapTexts.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                keys.add((String) field.get(null));
            }
        }
        return keys;
    }

    @Test
    void keyboardInspectionTextAndPlaceholders() throws Exception {
        var en = load("en_us");
        var pt = load("pt_br");
        for (var lang : List.of(en, pt)) {
            assertTrue(!lang.get(KeyboardMapTexts.RESET).equals(lang.get("qol_unified.keyboard_map.clear_filters")));
        }
        for (String suffix : List.of("mod", "all_mods", "unknown", "clear_filters", "ctrl", "shift", "alt", "super",
                "modifiers", "uncertain", "gesture", "quick_take", "quick_transfer", "panel", "quick_move", "quick_insert", "mouse_hint",
                "disjoint", "free_help", "overlap_explanation")) {
            String key = "qol_unified.keyboard_map." + suffix;
            String english = en.get(key).getAsString();
            String portuguese = pt.get(key).getAsString();
            assertTrue(!english.isBlank() && !portuguese.isBlank(), key);
            assertEquals(english.split("%s", -1).length, portuguese.split("%s", -1).length, key);
        }
    }

    @Test
    void bothLanguagesHaveTheSameKeys() throws Exception {
        assertEquals(new TreeSet<>(load("en_us").keySet()), new TreeSet<>(load("pt_br").keySet()));
    }

    @Test
    void everyRequiredKeyIsTranslated() throws Exception {
        for (String language : List.of("en_us", "pt_br")) {
            Set<String> present = load(language).keySet();
            for (String key : requiredKeys()) {
                assertTrue(present.contains(key), language + " is missing " + key);
                assertTrue(!load(language).get(key).getAsString().isBlank(), language + " has blank " + key);
            }
        }
    }
}
