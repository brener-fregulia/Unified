package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** BUG-TI-02.2: which layer gives a blank entity name its text (target-info-v1.md §29.3). */
class TranslationLayersTest {
    private static final String HORSE = "entity.minecraft.horse";

    @Test
    void lowerLayerTextWinsOverABlankTopLayer() {
        TranslationLayers layers = new TranslationLayers(Set.of(HORSE)::contains);
        layers.add("vanilla", HORSE, "Cavalo");
        layers.add("file/gui.zip", HORSE, " ");
        TranslationLayers.Recovery r = layers.build().get(HORSE);
        assertEquals("Cavalo", r.text());
        assertEquals("vanilla", r.textPack());
        assertEquals("file/gui.zip", r.blankPack());
    }

    @Test
    void theHighestPriorityTextIsKeptNotTheVanillaOne() {
        TranslationLayers layers = new TranslationLayers(Set.of(HORSE)::contains);
        layers.add("vanilla", HORSE, "Cavalo");
        layers.add("file/names.zip", HORSE, "Corcel");
        layers.add("file/gui.zip", HORSE, "");
        layers.add("file/other.zip", HORSE, "   ");
        TranslationLayers.Recovery r = layers.build().get(HORSE);
        assertEquals("Corcel", r.text());
        assertEquals("file/names.zip", r.textPack());
        assertEquals("file/other.zip", r.blankPack());
    }

    @Test
    void aTopLayerWithTextHasNoBlankPack() {
        TranslationLayers layers = new TranslationLayers(Set.of(HORSE)::contains);
        layers.add("file/gui.zip", HORSE, "");
        layers.add("file/names.zip", HORSE, "Corcel");
        TranslationLayers.Recovery r = layers.build().get(HORSE);
        assertEquals("Corcel", r.text());
        assertNull(r.blankPack());
    }

    @Test
    void everyLayerBlankGivesNoText() {
        TranslationLayers layers = new TranslationLayers(Set.of(HORSE)::contains);
        layers.add("vanilla", HORSE, "");
        layers.add("file/gui.zip", HORSE, " ");
        TranslationLayers.Recovery r = layers.build().get(HORSE);
        assertNull(r.text());
        assertEquals("file/gui.zip", r.blankPack());
    }

    @Test
    void untrackedKeysAreNotStored() {
        TranslationLayers layers = new TranslationLayers(Set.of(HORSE)::contains);
        layers.add("vanilla", "entity.minecraft.pig", "Porco");
        layers.add("vanilla", HORSE, "Cavalo");
        Map<String, TranslationLayers.Recovery> built = layers.build();
        assertEquals(Set.of(HORSE), built.keySet());
        assertFalse(built.containsKey("entity.minecraft.pig"));
    }

    @Test
    void moddedKeysFromAnyNamespaceFileAreTracked() {
        String key = "entity.examplemod.glider";
        TranslationLayers layers = new TranslationLayers(Set.of(key)::contains);
        layers.add("examplemod", key, "Planador");
        layers.add("file/gui.zip", key, "");
        assertEquals("Planador", layers.build().get(key).text());
    }
}
