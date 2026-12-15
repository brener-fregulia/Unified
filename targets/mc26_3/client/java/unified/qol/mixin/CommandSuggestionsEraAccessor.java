package unified.qol.mixin;

import com.mojang.brigadier.ParseResults;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CommandSuggestions.class)
public interface CommandSuggestionsEraAccessor {
    @Accessor("input")
    EditBox qolUnified$input();

    @Accessor("currentParseIsCommand")
    boolean qolUnified$isCommand();

    @Accessor("currentParse")
    ParseResults<?> qolUnified$parse();
}
