package unified.qol.dev;

import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Development-only search fixtures for the Unified Search game test (unified-search-v1.md §13, C38), registered only
 * in the "unifiedsearch" scenario so no other run sees them: a modded item with its own English and Portuguese names
 * ("Test Gem", "Gema de Teste", from this fixture mod's language files), and a paper whose lore line "elitrso" lets
 * vanilla's tooltip search find something that Unified's fuzzy fallback would otherwise match to Elytra.
 */
public final class DevSearchItems implements ModInitializer {
    public static final ResourceKey<Item> TEST_GEM = ResourceKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath("qol_unified_dev", "test_gem"));
    public static final String PROBE_LORE = "elitrso";

    @Override
    public void onInitialize() {
        if (!"unifiedsearch".equals(System.getProperty(DevFixtures.SCENARIO_PROPERTY))) {
            return;
        }
        Item gem = Registry.register(BuiltInRegistries.ITEM, TEST_GEM, new Item(new Item.Properties().setId(TEST_GEM)));
        ResourceKey<net.minecraft.world.item.CreativeModeTab> ingredients = ResourceKey.create(
                Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("ingredients"));
        CreativeModeTabEvents.modifyOutputEvent(ingredients).register(output -> {
            output.accept(new ItemStack(gem));
            ItemStack probe = new ItemStack(Items.PAPER);
            probe.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(PROBE_LORE))));
            output.accept(probe);
        });
    }
}
