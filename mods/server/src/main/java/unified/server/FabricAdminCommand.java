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
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import unified.protocol.server.AdminCommand;
import unified.protocol.server.ConfigKey;
import unified.protocol.server.LiveConfig;

/**
 * {@code /unified} on Fabric (SC7, SC9.1): Brigadier literals for every subcommand, so completion comes from the command
 * tree, online player names for {@code player}, keys and values for {@code config}. Requires the Fabric permission
 * {@code unified:admin}; without a permission mod that falls back to operator level 3 (administrators, Q-SC14).
 * {@code config set} and {@code reload} also require {@code unified:admin.config}, falling back to level 4 (owners,
 * Q-SC19); the console has both. Also registered as {@code /unified_server:unified}, the namespaced fallback.
 */
final class FabricAdminCommand {
    static final Identifier PERMISSION = Identifier.fromNamespaceAndPath("unified", "admin");
    static final PermissionLevel FALLBACK_LEVEL = PermissionLevel.ADMINS;
    /** Changing the configuration (SC9.1, Q-SC19). */
    static final Identifier CONFIG_PERMISSION = Identifier.fromNamespaceAndPath("unified", "admin.config");
    static final PermissionLevel CONFIG_FALLBACK_LEVEL = PermissionLevel.OWNERS;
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

    static Predicate<CommandSourceStack> configPermission() {
        return PermissionPredicates.require(CONFIG_PERMISSION, CONFIG_FALLBACK_LEVEL);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> node(String label) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(label).requires(permission())
                .executes(c -> run(c, label));
        for (String sub : AdminCommand.SUBCOMMANDS) {
            if (sub.equals("config")) {
                root.then(config(label));
            } else if (sub.equals("reload")) {
                root.then(Commands.literal(sub).requires(configPermission()).executes(c -> run(c, label, sub)));
            } else if (sub.equals("player")) {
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

    private static LiteralArgumentBuilder<CommandSourceStack> config(String label) {
        return Commands.literal("config").executes(c -> run(c, label, "config"))
                .then(Commands.literal("get")
                        .then(Commands.argument("key", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(ConfigKey.keys(), b))
                                .executes(c -> run(c, label, "config", "get", StringArgumentType.getString(c, "key")))))
                .then(Commands.literal("set").requires(configPermission())
                        .then(Commands.argument("key", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(ConfigKey.keys(), b))
                                .then(Commands.argument("value", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            ConfigKey key = ConfigKey.byKey(StringArgumentType.getString(c, "key"));
                                            return key == null ? b.buildFuture()
                                                    : SharedSuggestionProvider.suggest(key.suggestions(), b);
                                        })
                                        .executes(c -> run(c, label, "config", "set",
                                                StringArgumentType.getString(c, "key"),
                                                StringArgumentType.getString(c, "value"))))));
    }

    /** The caller as the audit line names it, and whether it holds the configuration permission. */
    static AdminCommand.Caller caller(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        LiveConfig.Actor actor = player == null ? LiveConfig.Actor.console()
                : LiveConfig.Actor.player(player.getGameProfile().name(), player.getUUID());
        return new AdminCommand.Caller(actor, configPermission().test(source));
    }

    private static int run(CommandContext<CommandSourceStack> context, String label, String... args) {
        CommandSourceStack source = context.getSource();
        AdminCommand.Reply reply = AdminCommand.run(new FabricDiagnostics(source.getServer()), caller(source), label,
                args);
        for (int i = 0; i < reply.lines().size(); i++) {
            String line = reply.lines().get(i);
            var text = Component.literal(line).withStyle(color(line, reply.success()));
            if (source.getPlayer() != null && reply.headings().contains(i)) {
                text.withStyle(ChatFormatting.BOLD);
            }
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
