package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
 * Enhanced Debug in the 26.4 F3 overlay (enhanced-debug-v1.md §4.4, MV2.2 adapter): visible Unified metrics join the
 * enabled entries under private keys that are never registered, and each entry's lines and facts are tagged with its
 * color. While the feature is inactive every call passes through unchanged.
 */
@Mixin(DebugScreenOverlay.class)
abstract class DebugOverlayEraMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void qolUnified$beginDebugFrame(CallbackInfo ci) {
        DebugTint.beginFrame();
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntryList;getCurrentlyEnabled()Ljava/util/Collection;"))
    private Collection<ResourceKey<DebugScreenEntry>> qolUnified$withMetrics(DebugScreenEntryList list,
            Operation<Collection<ResourceKey<DebugScreenEntry>>> original) {
        Collection<ResourceKey<DebugScreenEntry>> enabled = original.call(list);
        List<Identifier> metrics = EnhancedDebugHooks.visibleMetrics(list.isOverlayVisible());
        if (metrics.isEmpty()) {
            return enabled;
        }
        List<ResourceKey<DebugScreenEntry>> all = new ArrayList<>(enabled.size() + metrics.size());
        all.addAll(enabled);
        for (Identifier id : metrics) {
            all.add(ResourceKey.create(BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.key(), id));
        }
        return all;
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/Registry;getValue(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/Object;"))
    private Object qolUnified$metricEntry(Registry<?> registry, ResourceKey<?> key, Operation<Object> original) {
        DebugScreenEntry metric = DebugScreens.metricEntry(key.identifier());
        return metric != null ? metric : original.call(registry, key);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugScreenEntry;display(Lnet/minecraft/client/gui/components/debug/DebugScreenDisplayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/chunk/LevelChunk;)V"))
    private void qolUnified$tintEntry(DebugScreenEntry entry, DebugScreenDisplayer displayer, Level level,
            LevelChunk clientChunk, LevelChunk serverChunk, Operation<Void> original,
            @Local ResourceKey<DebugScreenEntry> id) {
        int argb = EnhancedDebugHooks.entryArgb(id.identifier());
        DebugTint.during(argb, () -> original.call(entry, displayer, level, clientChunk, serverChunk));
    }
}
