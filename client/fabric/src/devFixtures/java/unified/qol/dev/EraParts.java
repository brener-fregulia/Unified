package unified.qol.dev;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;

/** Small things the scenarios make or read whose Minecraft form is another one in 1.21.1. */
final class EraParts {
    private EraParts() {
    }

    static FoodProperties food(int nutrition, float saturation) {
        return new FoodProperties(nutrition, saturation, false);
    }

    static Registry<Enchantment> enchantments(Minecraft mc) {
        return mc.level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
    }

    /** Every pixel, as ARGB. */
    static int[] pixels(NativeImage image) {
        return image.getPixels();
    }

    static Item item(ResourceKey<Item> id) {
        return new Item(new Item.Properties().setId(id));
    }
}
