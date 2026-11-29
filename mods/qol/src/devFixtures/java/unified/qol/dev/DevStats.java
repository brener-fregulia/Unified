package unified.qol.dev;

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Item;

/**
 * Development-only statistics standing in for a mod's (Enhanced Statistics game test, Q-ES5): a custom statistic with
 * its own formatter and a whole new statistic type over items. Registered only in the "enhancedstats" scenario, so no
 * other run sees them.
 */
public final class DevStats implements ModInitializer {
    public static final Identifier POINTS = Identifier.fromNamespaceAndPath("qol_unified_dev", "test_points");
    public static StatType<Item> POLISHED;

    @Override
    public void onInitialize() {
        if (!"enhancedstats".equals(System.getProperty(DevFixtures.SCENARIO_PROPERTY))) {
            return;
        }
        Registry.register(BuiltInRegistries.CUSTOM_STAT, POINTS, POINTS);
        Stats.CUSTOM.get(POINTS, value -> value + " pts");
        POLISHED = Registry.register(BuiltInRegistries.STAT_TYPE,
                Identifier.fromNamespaceAndPath("qol_unified_dev", "polished"),
                new StatType<>(BuiltInRegistries.ITEM, Component.literal("Dev Polished")));
    }
}
