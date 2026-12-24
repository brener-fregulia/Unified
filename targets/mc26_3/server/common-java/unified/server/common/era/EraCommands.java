package unified.server.common.era;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.function.BiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import unified.server.common.AdminCommands;

/** 26.3 command argument types (MV2.2 adapter): plain Brigadier types. */
public final class EraCommands {
    private EraCommands() {}

    public static ArgumentType<String> word() {
        return StringArgumentType.word();
    }

    public static String string(CommandContext<?> context, String name) {
        return StringArgumentType.getString(context, name);
    }

    /** Server-side completion from the candidates the server and the parsed arguments give. */
    public static SuggestionProvider<CommandSourceStack> suggest(
            BiFunction<MinecraftServer, CommandContext<?>, Iterable<String>> candidates) {
        return (context, builder) ->
                AdminCommands.suggest(candidates.apply(context.getSource().getServer(), context), builder);
    }
}
