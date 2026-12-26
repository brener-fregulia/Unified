package unified.qol.mixin;

import com.mojang.brigadier.suggestion.Suggestion;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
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
import unified.qol.core.era.EraCalls;
import unified.qol.core.era.EraClient;
import unified.qol.feature.chatheads.ChatHeadComponents;
import unified.qol.feature.chatheads.ChatHeadsFeature;
import unified.qol.feature.chatheads.SuggestionHeads;

@Mixin(targets = "net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList")
abstract class SuggestionHeadsMixin implements SuggestionHeads.Rows {
    @Shadow @Final private Rect2i rect;
    @Unique private Map<String, Component> unified$heads = Map.of();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void unified$measure(CommandSuggestions owner, int x, int y, int width, List<Suggestion> rows,
                                 boolean narrate, CallbackInfo ci) {
        if (!ChatHeadsFeature.suggestionsEnabled() || rows.isEmpty()) return;
        var source = (CommandSuggestionsEraAccessor) owner;
        var range = rows.getFirst().getRange();
        if (!EraCalls.isCommand(source) || !SuggestionHeads.playerSlot(EraClient.commandParse(source), range)) return;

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

    @Override
    public Component unified$head(String row) {
        return unified$heads.get(row);
    }
}
