package unified.qol.feature.unifiedsearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** §6.2 English names without the game's language: what resolves, and the safe fallback for the rest. */
class EnglishNamesTest {
    private final EnglishNames english = new EnglishNames(Map.of(
            "item.minecraft.elytra", "Elytra",
            "item.minecraft.potion.effect.swiftness", "Potion of Swiftness",
            "block.minecraft.player_head.named", "%s's Head",
            "item.minecraft.percent", "100% Wool")::get);

    @Test
    void plainItemAndComponentBuiltKeys() {
        assertEquals("Elytra", english.resolve(Component.translatable("item.minecraft.elytra")));
        assertEquals("Potion of Swiftness",
                english.resolve(Component.translatable("item.minecraft.potion.effect.swiftness")));
        assertEquals("Elytra!", english.resolve(Component.translatable("item.minecraft.elytra").append("!")));
        assertEquals("Ominous", english.resolve(Component.literal("Ominous")), "literal text is kept as is");
    }

    @Test
    void unsafeNamesGiveNoEnglishName() {
        assertNull(english.resolve(Component.translatable("block.minecraft.player_head.named", "Steve")),
                "arguments: not rebuilt in English");
        assertNull(english.resolve(Component.translatable("item.unknown.thing")), "missing key, no fallback");
        assertEquals("Thing", english.resolve(Component.translatableWithFallback("item.unknown.thing", "Thing")));
        assertNull(english.resolve(Component.translatable("item.minecraft.percent")), "format characters");
        assertNull(english.resolve(Component.keybind("key.jump")), "other contents");
        assertNull(english.resolve(
                Component.translatable("item.minecraft.elytra").append(Component.keybind("key.jump"))));
    }
}
