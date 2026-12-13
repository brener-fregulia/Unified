package unified.server;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.function.BiFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;

/** 26.4 command argument types (MV2.2 adapter): 26.4 rejects raw Brigadier types; Minecraft's wrappers serialize. */
final class EraCommands {
    private EraCommands() {}

    static ArgumentType<String> word() {
        return StringArgument.word();
    }

    static String string(CommandContext<?> context, String name) {
        return StringArgument.getString(context, name);
    }

    /** Server-side completion: 26.4 accepts only its own suggestion types; the client asks the server. */
    static SuggestionProvider<CommandSourceStack> suggest(
            BiFunction<MinecraftServer, CommandContext<?>, Iterable<String>> candidates) {
        return SuggestionProviders.serverOnly((server, context, builder) ->
                FabricAdminCommand.suggest(candidates.apply(server, context), builder));
    }
}
