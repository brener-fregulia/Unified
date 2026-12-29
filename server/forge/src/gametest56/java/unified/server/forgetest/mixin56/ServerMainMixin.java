package unified.server.forgetest.mixin56;

import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTestMainUtil;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.Main;
import net.minecraftforge.server.loading.ServerModLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 56's game-test launch starts an ordinary server, which runs no test (seen in its GameTestMain, 56.0.9). This
 * does what Forge 57's does: Minecraft's own game-test server, with the mods loaded first.
 */
@Mixin(Main.class)
abstract class ServerMainMixin {
    @Inject(method = "main", at = @At("HEAD"), cancellable = true)
    private static void unified$runGameTests(String[] args, CallbackInfo ci) throws Exception {
        ci.cancel();
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ServerModLoader.load();
        GameTestMainUtil.runGameTestServer(args, universe -> {});
    }
}
