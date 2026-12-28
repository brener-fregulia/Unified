package unified.qol.core.era;

import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jspecify.annotations.Nullable;

/** How vanilla writes an item's attribute modifiers (version adapter). */
public final class EraAttributes {
    /** Another line for a modifier, or {@code null} to keep vanilla's. */
    public interface Replacement {
        @Nullable Component line(Holder<Attribute> attribute, AttributeModifier modifier);
    }

    private EraAttributes() {
    }

    /** The display vanilla would use, or its own override display with the replacement line. */
    public static ItemAttributeModifiers.Display display(Holder<Attribute> attribute, AttributeModifier modifier,
            ItemAttributeModifiers.Display display, Replacement replacement) {
        if (display != ItemAttributeModifiers.Display.attributeModifiers()) {
            return display;
        }
        Component line = replacement.line(attribute, modifier);
        return line == null ? display : ItemAttributeModifiers.Display.override(line);
    }

    /** The lines of the item's modifiers for a slot group, as vanilla's tooltip builds them. */
    public static void lines(ItemStack stack, EquipmentSlotGroup slot, @Nullable Player player, Replacement replacement,
            Consumer<Component> lines) {
        stack.forEachModifier(slot, (attribute, modifier, display) ->
                display(attribute, modifier, display, replacement).apply(lines, player, attribute, modifier));
    }
}
