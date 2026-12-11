package unified.qol.feature.shulkerpreview;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import unified.protocol.NamespacedId;
import unified.protocol.capability.ShulkerBoxSummary;

/**
 * SC8: the server's {@link ShulkerBoxSummary#of} and Shulker Preview's own {@link ShulkerSummary#of} agree on random
 * boxes (slots, items, first occupied, predominant, full), and the bars drawn from the summary's basis points differ
 * from Shulker Preview's by at most one pixel (only when the fraction sits within 0.01 % above a pixel boundary).
 */
class AuthoritativeSummaryParityTest {
    private static final String[] ITEMS = {"minecraft:dirt", "minecraft:stone", "minecraft:oak_sign",
            "minecraft:diamond_sword", "minecraft:ender_pearl"};
    private static final int[] LIMITS = {64, 64, 16, 1, 16};

    @Test
    void serverAndClientRulesAgree() {
        Random random = new Random(8);
        for (int round = 0; round < 5_000; round++) {
            List<ShulkerSummary.Slot<String>> client = new ArrayList<>();
            List<ShulkerBoxSummary.Slot> server = new ArrayList<>();
            int fill = random.nextInt(4);
            for (int i = 0; i < 27; i++) {
                if (random.nextInt(4) < fill) {
                    int kind = random.nextInt(ITEMS.length);
                    int count = 1 + random.nextInt(LIMITS[kind]);
                    if (random.nextInt(3) == 0) {
                        count = LIMITS[kind];
                    }
                    client.add(new ShulkerSummary.Slot<>(ITEMS[kind], ITEMS[kind], count, LIMITS[kind]));
                    server.add(new ShulkerBoxSummary.Slot(NamespacedId.parse(ITEMS[kind]), count, LIMITS[kind]));
                } else {
                    client.add(null);
                    server.add(ShulkerBoxSummary.Slot.EMPTY);
                }
            }
            ShulkerSummary<String> c = ShulkerSummary.of(client);
            ShulkerBoxSummary s = ShulkerBoxSummary.of(server);
            assertEquals(c.usedSlots(), s.usedSlots());
            assertEquals(c.totalItems(), s.totalItems());
            assertEquals(c.full(), s.full());
            assertEquals(c.isEmpty(), s.isEmpty());
            assertEquals(c.firstOccupied(), s.isEmpty() ? null : s.firstItem().toString());
            assertEquals(c.iconStack(ShulkerPreviewSettings.PREDOMINANT),
                    s.isEmpty() ? null : s.predominantItem().toString());
            assertEquals(c.slotBarWidth(), ShulkerSummary.barWidth(s.slotFraction(), ShulkerSummary.BAR_WIDTH));
            int bar = ShulkerSummary.barWidth(s.capacityFraction(), ShulkerSummary.BAR_WIDTH);
            assertTrue(Math.abs(c.barWidth() - bar) <= 1, c.fraction() + " vs " + s.capacityFraction());
        }
    }
}
