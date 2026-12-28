package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.color.ColorSwatch;
import unified.qol.core.era.EraWidgets;
import unified.qol.feature.enhanceddebug.DebugScreens;
import unified.qol.feature.enhanceddebug.EnhancedDebugHooks;

/**
 * Enhanced Debug's color swatch on a 26.4 F3 + F6 row (enhanced-debug-v1.md §5.2, MV2.2 adapter): a text entry gets a
 * small swatch just left of vanilla's Off / Overlay / Always buttons, added to the row's children so mouse and
 * keyboard reach it. A name that would run under the swatch is shortened with an ellipsis. Rows built while the
 * feature is inactive get no swatch; the vanilla buttons, modes, search and scrolling are untouched.
 */
@Mixin(targets = "net.minecraft.client.gui.screens.debug.DebugOptionsScreen$OptionEntry")
abstract class DebugOptionsEntryEraMixin extends DebugOptionsScreen.AbstractOptionEntry {
    @Unique
    private static final int qolUnified$GAP = 4;

    @Shadow
    @Final
    private ResourceKey<DebugScreenEntry> key;

    @Shadow
    @Final
    protected List<AbstractWidget> children;

    @Shadow
    @Final
    private CycleButton<Boolean> never;

    @Shadow
    @Final
    private String name;

    @Unique
    private ColorSwatch qolUnified$swatch;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void qolUnified$addSwatch(CallbackInfo ci) {
        if (DebugScreens.colorable(BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.getValue(key))) {
            qolUnified$swatch = EnhancedDebugHooks.swatch(key.identifier(), key.identifier().getPath());
            children.add(qolUnified$swatch);
        }
    }

    /** Where the swatch goes: left of the three mode buttons, which vanilla right-aligns in the row. */
    @Unique
    private int qolUnified$swatchX() {
        return getContentX() + getContentWidth() - 3 * never.getWidth() - qolUnified$GAP
                - EnhancedDebugHooks.SWATCH_SIZE;
    }

    // One of the two applies: NeoForge draws the name as a string that scrolls when it does not fit.
    @Group(name = "qolUnified$name", min = 1, max = 1)
    @WrapOperation(method = "extractContent", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
    private void qolUnified$fitName(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color,
            Operation<Void> original) {
        if (qolUnified$swatch != null && EnhancedDebugHooks.active()) {
            int room = qolUnified$swatchX() - qolUnified$GAP - x;
            if (font.width(text) > room) {
                text = font.plainSubstrByWidth(text, room - font.width("…")) + "…";
            }
        }
        original.call(graphics, font, text, x, y, color);
    }

    @Group(name = "qolUnified$name", min = 1, max = 1)
    @ModifyArg(method = "extractContent", require = 0, index = 4, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;drawScrollingString(Lnet/minecraft/client/gui/ActiveTextCollector;Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
    private int qolUnified$endName(int end) {
        return qolUnified$swatch != null && EnhancedDebugHooks.active() ? qolUnified$swatchX() - qolUnified$GAP : end;
    }

    @Inject(method = "extractContent", at = @At("TAIL"))
    private void qolUnified$drawSwatch(GuiGraphicsExtractor graphics, boolean hovered, CallbackInfo ci) {
        if (qolUnified$swatch == null) {
            return;
        }
        EraWidgets.setVisible(qolUnified$swatch, EnhancedDebugHooks.active());
        if (!EraWidgets.visible(qolUnified$swatch)) {
            return;
        }
        qolUnified$swatch.setRgb(EnhancedDebugHooks.entryRgb(key.identifier()));
        qolUnified$swatch.setPosition(qolUnified$swatchX(), getContentY() + 2);
        qolUnified$swatch.extractRenderState(graphics);
    }
}
