package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.debug.DebugTint;
import unified.qol.feature.enhanceddebug.DebugScreens;
import unified.qol.feature.enhanceddebug.EnhancedDebugHooks;

/**
 * Enhanced Debug in the 1.21.10 F3 overlay (enhanced-debug-v1.md §4.4, MV2.2 adapter): visible Unified metrics join the
 * enabled entries under private identifiers, and each entry's lines are tagged with its color. While the feature is
 * inactive every call passes through unchanged.
 */
@Mixin(DebugScreenOverlay.class)
abstract class DebugOverlayEraMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void qolUnified$beginDebugFrame(CallbackInfo ci) {
        DebugTint.beginFrame();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntryList;getCurrentlyEnabled()Ljava/util/Collection;"))
    private Collection<ResourceLocation> qolUnified$withMetrics(DebugScreenEntryList list,
            Operation<Collection<ResourceLocation>> original) {
        Collection<ResourceLocation> enabled = original.call(list);
        List<ResourceLocation> metrics = EnhancedDebugHooks.visibleMetrics(list.isF3Visible());
        if (metrics.isEmpty()) {
            return enabled;
        }
        List<ResourceLocation> all = new ArrayList<>(enabled.size() + metrics.size());
        all.addAll(enabled);
        all.addAll(metrics);
        return all;
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntries;getEntry(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/gui/components/debug/DebugScreenEntry;"))
    private DebugScreenEntry qolUnified$metricEntry(ResourceLocation id, Operation<DebugScreenEntry> original) {
        DebugScreenEntry metric = DebugScreens.metricEntry(id);
        return metric != null ? metric : original.call(id);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntry;display(Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
    private void qolUnified$tintEntry(DebugScreenEntry entry, DebugScreenDisplayer displayer, Level level,
            LevelChunk clientChunk, LevelChunk serverChunk, Operation<Void> original, @Local ResourceLocation id) {
        int argb = EnhancedDebugHooks.entryArgb(id);
        DebugTint.during(argb, () -> original.call(entry, displayer, level, clientChunk, serverChunk));
    }
}
