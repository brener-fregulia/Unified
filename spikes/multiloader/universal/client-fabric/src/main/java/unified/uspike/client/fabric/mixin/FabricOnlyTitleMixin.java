package unified.uspike.client.fabric.mixin;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.uspike.client.UniversalClient;

/** Declared only in fabric.mod.json (unified_uspike.fabric.mixins.json); NeoForge must never load it. */
@Mixin(TitleScreen.class)
abstract class FabricOnlyTitleMixin {
    @Inject(method = "init", at = @At("HEAD"))
    private void unified_uspike$fabricOnly(CallbackInfo ci) {
        UniversalClient.onPlatformMixin("fabric");
    }
}
