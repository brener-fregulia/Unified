package unified.qol.core.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ItemDurabilityTest {
    @Test
    void remainingIsMaxMinusDamageBounded() {
        assertEquals(2031, ItemDurability.remaining(2031, 0), "undamaged netherite");
        assertEquals(2030, ItemDurability.remaining(2031, 1));
        assertEquals(1, ItemDurability.remaining(432, 431), "nearly broken Elytra");
        assertEquals(0, ItemDurability.remaining(432, 432));
        assertEquals(0, ItemDurability.remaining(432, 9999), "damage above the maximum");
        assertEquals(432, ItemDurability.remaining(432, -5), "negative damage");
        assertEquals(0, ItemDurability.remaining(0, 0), "no maximum: nothing");
    }
}
