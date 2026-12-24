package unified.server.common;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.level.ServerPlayer;
import unified.protocol.server.AdminCommand;
import unified.protocol.server.ConfigKey;
import unified.protocol.server.LiveConfig;
import unified.server.common.era.EraCommands;

/**
 * {@code /unified} on a mod loader (SC7, SC9.1): Brigadier literals for every subcommand, so completion comes from the command
 * tree, online player names for {@code player}, keys and values for {@code config}. Requires the permission
 * {@code unified:admin}; without a permission mod that falls back to operator level 3 (administrators, Q-SC14).
 * {@code config set} and {@code reload} also require {@code unified:admin.config}, falling back to level 4 (owners,
 * Q-SC19); the console has both. Also registered as {@code /unified_server:unified}, the namespaced fallback.
 */
public final class AdminCommands {
    static final Identifier PERMISSION = Identifier.fromNamespaceAndPath("unified", "admin");
    static final PermissionLevel FALLBACK_LEVEL = PermissionLevel.ADMINS;
    /** Changing the configuration (SC9.1, Q-SC19). */
    static final Identifier CONFIG_PERMISSION = Identifier.fromNamespaceAndPath("unified", "admin.config");
    static final PermissionLevel CONFIG_FALLBACK_LEVEL = PermissionLevel.OWNERS;
    static final String NAMESPACED = CompanionHost.MOD_ID + ":" + AdminCommand.LABEL;

    private final CompanionHost host;
    private final Predicate<CommandSourceStack> command;
    private final Predicate<CommandSourceStack> configPermission;
    private final Predicate<CommandSourceStack> configCommand;

    private AdminCommands(CompanionHost host) {
        this.host = host;
        command = host.loader().commandPermission(PERMISSION, FALLBACK_LEVEL);
        configPermission = configPermission(host.loader());
        configCommand = host.loader().commandPermission(CONFIG_PERMISSION, CONFIG_FALLBACK_LEVEL);
    }

    /**
     * Registers {@code /unified_server:unified} and, unless another mod already owns it, {@code /unified}. A label
     * owned by someone else is left alone: Brigadier would merge our subcommands into their command.
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CompanionHost host) {
        AdminCommands commands = new AdminCommands(host);
        dispatcher.register(commands.node(NAMESPACED));
        if (dispatcher.getRoot().getChild(AdminCommand.LABEL) == null) {
            dispatcher.register(commands.node(AdminCommand.LABEL));
        } else {
            host.logger().warn("/{} belongs to another mod; use /{} (permission {}, or operator level {})",
                    AdminCommand.LABEL, NAMESPACED, PERMISSION, FALLBACK_LEVEL.id());
        }
    }

    static Predicate<CommandSourceStack> permission(CompanionHost.Loader loader) {
        return loader.permission(PERMISSION, FALLBACK_LEVEL);
    }

    static Predicate<CommandSourceStack> configPermission(CompanionHost.Loader loader) {
        return loader.permission(CONFIG_PERMISSION, CONFIG_FALLBACK_LEVEL);
    }

    private LiteralArgumentBuilder<CommandSourceStack> node(String label) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(label).requires(command)
                .executes(c -> run(c, label));
        for (String sub : AdminCommand.SUBCOMMANDS) {
            if (sub.equals("config")) {
                root.then(config(label));
            } else if (sub.equals("reload")) {
                root.then(Commands.literal(sub).requires(configCommand).executes(c -> run(c, label, sub)));
            } else if (sub.equals("player")) {
                root.then(Commands.literal(sub).executes(c -> run(c, label, sub))
                        .then(Commands.argument("name", EraCommands.word())
                                .suggests(EraCommands.suggest((server, c) -> java.util.Arrays.asList(server.getPlayerNames())))
                                .executes(c -> run(c, label, sub, EraCommands.string(c, "name")))));
            } else {
                root.then(Commands.literal(sub).executes(c -> run(c, label, sub)));
            }
        }
        return root;
    }

    private LiteralArgumentBuilder<CommandSourceStack> config(String label) {
        return Commands.literal("config").executes(c -> run(c, label, "config"))
                .then(Commands.literal("get")
                        .then(Commands.argument("key", EraCommands.word())
                                .suggests(EraCommands.suggest((server, c) -> ConfigKey.keys()))
                                .executes(c -> run(c, label, "config", "get", EraCommands.string(c, "key")))))
                .then(Commands.literal("set").requires(configCommand)
                        .then(Commands.argument("key", EraCommands.word())
                                .suggests(EraCommands.suggest((server, c) -> ConfigKey.keys()))
                                .then(Commands.argument("value", EraCommands.word())
                                        .suggests(EraCommands.suggest((server, c) -> {
                                            ConfigKey key = ConfigKey.byKey(EraCommands.string(c, "key"));
                                            return key == null ? java.util.List.of() : key.suggestions();
                                        }))
                                        .executes(c -> run(c, label, "config", "set",
                                                EraCommands.string(c, "key"),
                                                EraCommands.string(c, "value"))))));
    }

    /** The caller as the audit line names it, and whether it holds the configuration permission. */
    private AdminCommand.Caller caller(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        LiveConfig.Actor actor = player == null ? LiveConfig.Actor.console()
                : LiveConfig.Actor.player(player.getGameProfile().name(), player.getUUID());
        return new AdminCommand.Caller(actor, configPermission.test(source));
    }

    private int run(CommandContext<CommandSourceStack> context, String label, String... args) {
        CommandSourceStack source = context.getSource();
        AdminCommand.Reply reply = AdminCommand.run(new HostDiagnostics(host, source.getServer()), caller(source), label,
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

    /**
     * Brigadier completion with vanilla's matching rule: a candidate matches when the typed text, ignoring case, starts
     * it or starts any part after '.', '_' or '/'. Plain Brigadier, so it is the same on every Minecraft version
     * (26.4 removed {@code SharedSuggestionProvider}, MV2.2).
     */
    public static CompletableFuture<Suggestions> suggest(Iterable<String> candidates, SuggestionsBuilder builder) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String candidate : candidates) {
            if (matches(typed, candidate.toLowerCase(Locale.ROOT))) {
                builder.suggest(candidate);
            }
        }
        return builder.buildFuture();
    }

    public static boolean matches(String typed, String candidate) {
        int from = 0;
        while (!candidate.startsWith(typed, from)) {
            int next = -1;
            for (int i = from; i < candidate.length(); i++) {
                char c = candidate.charAt(i);
                if (c == '.' || c == '_' || c == '/') {
                    next = i;
                    break;
                }
            }
            if (next < 0) {
                return false;
            }
            from = next + 1;
        }
        return true;
    }
}
