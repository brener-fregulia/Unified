package unified.qol.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.qol.feature.chatheads.HeadFont;

/** Chat Heads before 1.21.9: vanilla's text renderer gets the head fonts for their private ids, and nothing else. */
@Mixin(Font.class)
abstract class FontHeadsMixin {
    @Inject(method = "getFontSet", at = @At("HEAD"), cancellable = true)
    private void qolUnified$headFont(ResourceLocation id, CallbackInfoReturnable<FontSet> cir) {
        FontSet head = HeadFont.find(id);
        if (head != null) {
            cir.setReturnValue(head);
        }
    }
}
