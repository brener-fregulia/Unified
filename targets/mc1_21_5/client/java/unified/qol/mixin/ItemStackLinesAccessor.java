package unified.qol.mixin;

import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Vanilla's own line of one attribute modifier, for the settings comparison (1.21.5). */
@Mixin(ItemStack.class)
public interface ItemStackLinesAccessor {
    @Invoker("addModifierTooltip")
    void qolUnified$modifierLine(Consumer<Component> lines, @Nullable Player player, Holder<Attribute> attribute,
            AttributeModifier modifier);
}
