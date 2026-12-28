package unified.qol.feature.chatheads;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import unified.qol.core.era.EraClient;
import unified.server.common.Players;

/** Brigadier merges sibling completions and does not retain their originating nodes. */
public final class SuggestionHeads {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private SuggestionHeads() {}

    /** The open suggestion list ({@code SuggestionHeadsMixin}): the head beside a row, or null. */
    public interface Rows {
        Component unified$head(String row);
    }

    public static boolean playerSlot(ParseResults<?> parse, StringRange range) {
        if (parse == null || range.getEnd() > parse.getReader().getTotalLength()) return false;
        var context = parse.getContext().findSuggestionContext(range.getEnd());
        if (context.startPos != range.getStart()) return false;
        boolean player = false;
        for (var child : context.parent.getChildren()) {
            if (child instanceof ArgumentCommandNode<?, ?> argument) {
                var type = EraClient.commandArgument(argument.getType());
                if (type instanceof EntityArgument || type instanceof GameProfileArgument) {
                    player = true;
                } else if (!(type instanceof Vec3Argument && argument.getCustomSuggestions() == null)) {
                    // A position alternative (teleport) cannot supply a bare player name.
                    return false;
                }
            } else {
                return false;
            }
        }
        return player;
    }

    /** Case variants are ambiguous too. Only the actual spelling can match a row. */
    public static Map<String, GameProfile> uniqueProfiles(Iterable<GameProfile> profiles) {
        var result = new HashMap<String, GameProfile>();
        var seen = new HashMap<String, String>();
        for (var profile : profiles) {
            String name = Players.name(profile);
            if (!NAME.matcher(name).matches()) continue;
            String key = name.toLowerCase(Locale.ROOT);
            var previous = seen.putIfAbsent(key, name);
            if (previous == null) {
                result.put(name, profile);
            } else {
                result.remove(previous);
            }
        }
        return result;
    }
}
