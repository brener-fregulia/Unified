package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.suggestion.Suggestion;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.era.EraClient;
import unified.qol.feature.chatheads.ChatHeadComponents;
import unified.qol.feature.chatheads.ChatHeadsFeature;
import unified.qol.feature.chatheads.SuggestionHeads;

@Mixin(targets = "net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList")
abstract class SuggestionHeadsMixin {
    @Shadow @Final private Rect2i rect;
    @Unique private Map<String, Component> unified$heads = Map.of();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void unified$measure(CommandSuggestions owner, int x, int y, int width, List<Suggestion> rows,
                                 boolean narrate, CallbackInfo ci) {
        if (!ChatHeadsFeature.suggestionsEnabled() || rows.isEmpty()) return;
        var source = (CommandSuggestionsEraAccessor) owner;
        var range = rows.getFirst().getRange();
        if (!source.qolUnified$isCommand() || !SuggestionHeads.playerSlot(EraClient.commandParse(source), range)) return;

        var mc = Minecraft.getInstance();
        var connection = mc.getConnection();
        if (connection == null) return;
        var profiles = SuggestionHeads.uniqueProfiles(connection.getOnlinePlayers().stream()
                .map(PlayerInfo::getProfile).toList());
        var heads = new HashMap<String, Component>();
        var input = source.qolUnified$input();
        int right = Math.min(mc.getWindow().getGuiScaledWidth() - 1, input.getScreenX(0) + input.getInnerWidth());
        int required = rect.getWidth();
        for (var row : rows) {
            var profile = profiles.get(row.getText());
            if (profile == null || !range.equals(row.getRange())) continue;
            var head = ChatHeadComponents.head(profile);
            int size = 1 + mc.font.width(row.getText()) + 2 + mc.font.width(head);
            if (size > right || size > input.getInnerWidth()) continue;
            required = Math.max(required, size);
            heads.put(row.getText(), head);
        }
        unified$heads = heads;
        if (required > rect.getWidth()) {
            rect.setWidth(required);
            rect.setX(Math.max(0, Math.min(rect.getX(), right - required)));
        }
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
    private void unified$row(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color,
                             Operation<Void> original) {
        original.call(graphics, font, text, x, y, color);
        var head = unified$heads.get(text);
        if (head != null && ChatHeadsFeature.suggestionsEnabled()) {
            graphics.text(font, head, x + font.width(text) + 2, y, -1);
        }
    }
}
