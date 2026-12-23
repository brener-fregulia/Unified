package unified.qol.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import unified.qol.feature.enhancedstats.EnhancedStatsHooks;

/**
 * Enhanced Statistics Mixin ES-1 (enhanced-statistics-v1.md §6): while the feature is active, a screen whose class is
 * exactly vanilla's {@code StatsScreen} is swapped for the enhanced subclass as it is opened, whoever opens it (the
 * Pause menu or another mod). Subclasses from other mods and every other screen pass through untouched.
 * Before 26.2 {@code Minecraft} itself opens screens.
 */
@Mixin(Minecraft.class)
abstract class GuiStatsScreenMixin {
    @ModifyVariable(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"),
            argsOnly = true)
    private Screen qolUnified$enhanceStatistics(Screen screen) {
        return EnhancedStatsHooks.replace(screen);
    }
}
