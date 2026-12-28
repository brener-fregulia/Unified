package unified.qol.core.era;

import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import unified.qol.mixin.ItemStackLinesAccessor;

/** How vanilla writes an item's attribute modifiers (1.21.5: always its own line). */
public final class EraAttributes {
    /** Another line for a modifier, or {@code null} to keep vanilla's. */
    public interface Replacement {
        @Nullable Component line(Holder<Attribute> attribute, AttributeModifier modifier);
    }

    private EraAttributes() {
    }

    /** The lines of the item's modifiers for a slot group, as vanilla's tooltip builds them. */
    public static void lines(ItemStack stack, EquipmentSlotGroup slot, @Nullable Player player, Replacement replacement,
            Consumer<Component> lines) {
        stack.forEachModifier(slot, (attribute, modifier) -> {
            Component line = replacement.line(attribute, modifier);
            if (line != null) {
                lines.accept(line);
            } else {
                ((ItemStackLinesAccessor) (Object) stack).qolUnified$modifierLine(lines, player, attribute, modifier);
            }
        });
    }
}
