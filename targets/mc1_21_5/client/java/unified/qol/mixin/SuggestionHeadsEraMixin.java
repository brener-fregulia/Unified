package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.chatheads.ChatHeadsFeature;
import unified.qol.feature.chatheads.SuggestionHeads;

/** Draws the heads {@code SuggestionHeadsMixin} measured, after each row's text (1.21.5 names). */
@Mixin(targets = "net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList")
abstract class SuggestionHeadsEraMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)I"))
    private int unified$row(GuiGraphics graphics, Font font, String text, int x, int y, int color,
                             Operation<Integer> original) {
        int end = original.call(graphics, font, text, x, y, color);
        var head = ((SuggestionHeads.Rows) this).unified$head(text);
        if (head != null && ChatHeadsFeature.suggestionsEnabled()) {
            graphics.drawString(font, head, x + font.width(text) + 2, y, -1);
        }
        return end;
    }
}
