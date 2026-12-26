package unified.qol.feature.inventorysearch;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.slf4j.LoggerFactory;
import unified.qol.core.era.EraCalls;
import unified.qol.core.item.ClientItemContents;
import unified.qol.search.SearchableText;
import unified.qol.search.item.ItemSearchResources;
import unified.qol.search.item.ItemTerms;

/**
 * What Inventory Search matches on an item stack (inventory-search-v1.md §4), all client-visible. V1's substring rule
 * reads the display name (a custom name when renamed), the item's own name in the current language, its id with
 * namespace ({@code minecraft:diamond_sword}), and the names of its enchantments and stored enchantments (enchanted
 * books) when the item shows them in its tooltip. Since US2.1 the slot also keeps the registry id's parts and the ids
 * of the item's tags (the client's, synchronised by the server), and Unified Search's entry (English names, aliases)
 * is built from the stack on demand ({@link SlotItemMatcher}). No tooltip is built. Since US2.2, with "Search inside
 * containers" on, the items inside a shulker box or a bundle (nested ones included) are prepared the same way, read
 * from the stack's own components ({@link ClientItemContents}, {@link NestedContents}).
 */
public final class ItemSearchFields {
    private ItemSearchFields() {
    }

    /**
     * A new, empty index for one screen's slots. A slot is prepared again when its item or components change, so a
     * container whose contents changed is prepared again even when its id and count did not.
     *
     * @param nested whether the slots' container contents are searched (read when a slot is prepared; the session
     *     puts the setting into the index context, so switching it prepares every slot again)
     */
    public static SlotSearchIndex<ItemStack, SlotItem<ItemStack>> newIndex(BooleanSupplier nested) {
        return new SlotSearchIndex<>(ItemStack::isSameItemSameComponents, stack -> stack.copyWithCount(1),
                stack -> prepare(stack, nested.getAsBoolean()), ItemStack::getCount);
    }

    /** The matcher of one screen: Unified entries come from the shared item search data. */
    public static SlotItemMatcher<ItemStack> newMatcher() {
        return new SlotItemMatcher<>((host, stack) -> ItemTerms.entry(host, stack, ItemSearchResources.language()),
                StackKey::new, ItemSearchResources::generation);
    }

    /** Equal for stacks of the same item with the same components (counts ignored). */
    private record StackKey(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            return o instanceof StackKey k && ItemStack.isSameItemSameComponents(stack, k.stack);
        }

        @Override
        public int hashCode() {
            return ItemStack.hashItemAndComponents(stack);
        }
    }

    static SlotItem<ItemStack> prepare(ItemStack stack, boolean nested) {
        SlotItem<ItemStack> item = prepareOne(stack);
        if (!nested) {
            return item;
        }
        NestedContents.Walk<ItemStack> walk = NestedContents.walk(stack, ClientItemContents::children,
                NestedContents.MAX_DEPTH, NestedContents.MAX_ENTRIES, ClientItemContents::unknown);
        if (walk.malformed()) {
            malformed();
        }
        if (walk.found().isEmpty() && !walk.partial()) {
            return item;
        }
        List<SlotItem.Nested<ItemStack>> contents = new ArrayList<>(walk.found().size());
        int branch = -1;
        for (NestedContents.Found<ItemStack> found : walk.found()) {
            // Depth-first, non-empty slot order. Descendants belong to the same preview cell.
            if (found.depth() == 1) branch++;
            contents.add(new SlotItem.Nested<>(found.depth(), prepareOne(found.item()), found.item().getCount(), branch));
        }
        return item.withContents(contents, walk.partial());
    }

    private static SlotItem<ItemStack> prepareOne(ItemStack stack) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        List<SlotItem.TagId> tags = EraCalls.tags(stack)
                .map(tag -> new SlotItem.TagId(tag.location().getNamespace(), tag.location().getPath())).toList();
        return new SlotItem<>(stack.copyWithCount(1), words(stack), id.getNamespace(), id.getPath(), tags);
    }

    private static boolean malformedReported;

    private static void malformed() {
        if (!malformedReported) {
            malformedReported = true;
            LoggerFactory.getLogger("qol_unified").warn("Feature {}: a container item's contents could not be read; "
                    + "they are not searched (logged once)", InventorySearchSettings.ID);
        }
    }

    static SearchableText words(ItemStack stack) {
        var fields = new ArrayList<String>(6);
        String display = stack.getHoverName().getString();
        String name = stack.getItemName().getString();
        fields.add(display);
        if (!name.equals(display)) {
            fields.add(name);
        }
        fields.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        TooltipDisplay tooltip = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        addEnchantments(fields, stack, tooltip, DataComponents.ENCHANTMENTS);
        addEnchantments(fields, stack, tooltip, DataComponents.STORED_ENCHANTMENTS);
        return SearchableText.of(fields);
    }

    private static void addEnchantments(List<String> fields, ItemStack stack, TooltipDisplay tooltip,
            DataComponentType<ItemEnchantments> type) {
        ItemEnchantments enchantments = stack.get(type);
        if (enchantments == null || enchantments.isEmpty() || !tooltip.shows(type)) {
            return;
        }
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            fields.add(enchantment.value().description().getString());
        }
    }
}
