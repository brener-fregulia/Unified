package unified.qol.feature.inventorytabs;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.qol.core.text.TranslationRecovery;

/**
 * The parent tab's name (inventory-tabs-v1.md SA3.3): the container's actual title, as the server sent it with the
 * menu. A custom name (an anvil, a command, a server's own menu title) is kept with its formatting; an unnamed
 * container keeps vanilla's localized title for its type (Chest, Large Chest, Barrel, Ender Chest). Vanilla titles a
 * trapped chest "Chest"; when the opened block is a trapped chest and the title is that default, vanilla's own name
 * for the block is used instead. No translation is duplicated here.
 *
 * <p>A title with no visible text (a resource pack can blank container titles to draw them into its art) is not shown
 * blank in the tab's tooltip: Unified's own label falls back through {@link TranslationRecovery} (the same language
 * files the game loaded) to the opened block's name, and only then to its identifier. The screen's own title is never
 * changed for the parent.
 */
final class TabTitles {
    private TabTitles() {
    }

    static Component parent(Component title, ItemStack opened) {
        if (title.getContents() instanceof TranslatableContents t && t.getKey().equals("container.chest")
                && opened.is(Items.TRAPPED_CHEST)) {
            title = opened.getHoverName();
        }
        return readable(title, opened);
    }

    static Component readable(Component title, ItemStack fallback) {
        if (TranslationRecovery.visible(title.getString())) {
            return title;
        }
        Component recovered = recovered(title);
        if (recovered != null) {
            return recovered;
        }
        Component name = fallback.getHoverName();
        if (TranslationRecovery.visible(name.getString())) {
            return name;
        }
        recovered = recovered(name);
        return recovered != null ? recovered
                : Component.literal(BuiltInRegistries.ITEM.getKey(fallback.getItem()).getPath());
    }

    private static Component recovered(Component title) {
        if (title.getContents() instanceof TranslatableContents t) {
            String text = TranslationRecovery.resolve(t.getKey()).text();
            if (text != null) {
                return Component.literal(text).withStyle(title.getStyle());
            }
        }
        return null;
    }
}
