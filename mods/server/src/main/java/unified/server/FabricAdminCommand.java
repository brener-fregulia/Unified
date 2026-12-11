package unified.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;
import org.slf4j.Logger;
import unified.protocol.server.AdminCommand;

/**
 * {@code /unified} on Fabric (SC7): Brigadier literals for every subcommand, so completion comes from the command tree,
 * and online player names for {@code player}. Read-only. Requires the Fabric permission {@code unified:admin}; without
 * a permission mod that falls back to operator level 3 (administrators), which the console and singleplayer hosts
 * with cheats have. Also registered as {@code /unified_server:unified}, the namespaced fallback.
 */
final class FabricAdminCommand {
    static final Identifier PERMISSION = Identifier.fromNamespaceAndPath("unified", "admin");
    static final PermissionLevel FALLBACK_LEVEL = PermissionLevel.ADMINS;
    static final String NAMESPACED = UnifiedServerFabric.MOD_ID + ":" + AdminCommand.LABEL;

    private FabricAdminCommand() {
    }

    /**
     * Registers {@code /unified_server:unified} and, unless another mod already owns it, {@code /unified}. A label
     * owned by someone else is left alone: Brigadier would merge our subcommands into their command.
     */
    static void register(CommandDispatcher<CommandSourceStack> dispatcher, Logger logger) {
        dispatcher.register(node(NAMESPACED));
        if (dispatcher.getRoot().getChild(AdminCommand.LABEL) == null) {
            dispatcher.register(node(AdminCommand.LABEL));
        } else {
            logger.warn("/{} belongs to another mod; use /{} (permission {}, or operator level {})",
                    AdminCommand.LABEL, NAMESPACED, PERMISSION, FALLBACK_LEVEL.id());
        }
    }

    static Predicate<CommandSourceStack> permission() {
        return PermissionPredicates.require(PERMISSION, FALLBACK_LEVEL);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> node(String label) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(label).requires(permission())
                .executes(c -> run(c, label));
        for (String sub : AdminCommand.SUBCOMMANDS) {
            if (sub.equals("player")) {
                root.then(Commands.literal(sub).executes(c -> run(c, label, sub))
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        c.getSource().getServer().getPlayerNames(), b))
                                .executes(c -> run(c, label, sub, StringArgumentType.getString(c, "name")))));
            } else {
                root.then(Commands.literal(sub).executes(c -> run(c, label, sub)));
            }
        }
        return root;
    }

    private static int run(CommandContext<CommandSourceStack> context, String label, String... args) {
        CommandSourceStack source = context.getSource();
        AdminCommand.Reply reply = AdminCommand.run(new FabricDiagnostics(source.getServer()), label, args);
        for (String line : reply.lines()) {
            Component text = Component.literal(line).withStyle(color(line, reply.success()));
            source.sendSuccess(() -> text, false);
        }
        return reply.success() ? 1 : 0;
    }

    private static ChatFormatting color(String line, boolean success) {
        if (line.startsWith("[FAIL]")) {
            return ChatFormatting.RED;
        }
        if (line.startsWith("[WARN]")) {
            return ChatFormatting.YELLOW;
        }
        if (line.startsWith("[PASS]")) {
            return ChatFormatting.GREEN;
        }
        return success ? ChatFormatting.WHITE : ChatFormatting.RED;
    }
}
