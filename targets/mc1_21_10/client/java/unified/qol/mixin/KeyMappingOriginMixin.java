package unified.qol.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.keyboardmap.MappingOrigin;

/** 1.21.10: a mapping has no order. Capture provenance once. No input dispatch or registration changes. */
@Mixin(KeyMapping.class)
abstract class KeyMappingOriginMixin implements MappingOrigin {
    @Unique private Site unified$creator;

    @Inject(method = "<init>(Ljava/lang/String;Lcom/mojang/blaze3d/platform/InputConstants$Type;ILnet/minecraft/client/KeyMapping$Category;)V",
            at = @At("RETURN"))
    private void unified$rememberCreator(CallbackInfo ci) {
        unified$creator = Site.capture();
    }

    @Override
    public Site unified$creator() {
        return unified$creator;
    }
}
