package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.chatheads.ChatHeadsFeature;
import unified.qol.feature.chatheads.SuggestionHeads;

/** Draws the heads {@code SuggestionHeadsMixin} measured, after each row's text. */
@Mixin(targets = "net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList")
abstract class SuggestionHeadsEraMixin {
    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
    private void unified$row(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color,
                             Operation<Void> original) {
        original.call(graphics, font, text, x, y, color);
        var head = ((SuggestionHeads.Rows) this).unified$head(text);
        if (head != null && ChatHeadsFeature.suggestionsEnabled()) {
            graphics.text(font, head, x + font.width(text) + 2, y, -1);
        }
    }
}
