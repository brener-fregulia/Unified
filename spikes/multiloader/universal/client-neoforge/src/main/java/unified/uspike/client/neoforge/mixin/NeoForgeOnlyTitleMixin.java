package unified.uspike.client.neoforge.mixin;

import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.uspike.client.UniversalClient;

/** Declared only in neoforge.mods.toml (unified_uspike.neoforge.mixins.json); Fabric must never load it. */
@Mixin(TitleScreen.class)
abstract class NeoForgeOnlyTitleMixin {
    @Inject(method = "init", at = @At("HEAD"))
    private void unified_uspike$neoforgeOnly(CallbackInfo ci) {
        UniversalClient.onPlatformMixin("neoforge");
    }
}
