package unified.server.paper;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import unified.protocol.server.AdminCommand;
import unified.protocol.server.LiveConfig;
import unified.protocol.server.CompanionDiagnostics;

/**
 * {@code /unified} on Paper (SC7, SC9.1): a Brigadier {@link BasicCommand} registered through the lifecycle API. Paper
 * checks {@link #permission()} ({@value #PERMISSION}, declared in paper-plugin.yml with {@code default: op}) before
 * running or suggesting it. {@code config set} and {@code reload} also need {@value #CONFIG_PERMISSION}, declared with
 * {@code default: false} (Q-SC19: Bukkit exposes no operator level, and {@code op} would grant every operator), so it
 * is granted explicitly through a permission plugin such as LuckPerms. The server console always may change the
 * configuration (administration spec): Bukkit evaluates a {@code default: false} permission as false even for the
 * console, so the console is recognized by type (AT3.1 finding, 2026-12-12).
 */
final class PaperAdminCommand implements BasicCommand {
    static final String PERMISSION = "unified.admin";
    /** Changing the configuration (SC9.1, Q-SC19). */
    static final String CONFIG_PERMISSION = "unified.admin.config";
    /** Paper's always-available namespaced label: the plugin name, lower-cased. */
    static final String NAMESPACED = "unifiedserver:" + AdminCommand.LABEL;

    private final CompanionDiagnostics.Source source;
    /** The label shown in usage lines: {@code unified}, or the namespaced form when another plugin owns it. */
    private String label = AdminCommand.LABEL;

    PaperAdminCommand(CompanionDiagnostics.Source source) {
        this.source = source;
    }

    void label(String label) {
        this.label = label;
    }

    @Override
    public String permission() {
        return PERMISSION;
    }

    @Override
    public void execute(CommandSourceStack stack, String[] args) {
        run(stack.getSender(), args);
    }

    void run(CommandSender sender, String[] args) {
        AdminCommand.Reply reply = AdminCommand.run(source, caller(sender), label, args);
        for (int i = 0; i < reply.lines().size(); i++) {
            String line = reply.lines().get(i);
            var text = Component.text(line, color(line, reply.success()));
            if (sender instanceof Player && reply.headings().contains(i)) {
                text = text.decorate(TextDecoration.BOLD);
            }
            sender.sendMessage(text);
        }
    }

    /** The caller as the audit line names it, and whether it holds {@value #CONFIG_PERMISSION}. */
    static AdminCommand.Caller caller(CommandSender sender) {
        LiveConfig.Actor actor = sender instanceof Player player
                ? LiveConfig.Actor.player(player.getName(), player.getUniqueId())
                : new LiveConfig.Actor(sender.getName() == null ? "console" : sender.getName(), null, "console");
        return new AdminCommand.Caller(actor, mayChange(sender));
    }

    /** {@value #CONFIG_PERMISSION}, or the server console, which always passes. */
    static boolean mayChange(CommandSender sender) {
        return sender instanceof ConsoleCommandSender || sender.hasPermission(CONFIG_PERMISSION);
    }

    private static NamedTextColor color(String line, boolean success) {
        if (line.startsWith("[FAIL]")) {
            return NamedTextColor.RED;
        }
        if (line.startsWith("[WARN]")) {
            return NamedTextColor.YELLOW;
        }
        if (line.startsWith("[PASS]")) {
            return NamedTextColor.GREEN;
        }
        return success ? NamedTextColor.WHITE : NamedTextColor.RED;
    }

    @Override
    public Collection<String> suggest(CommandSourceStack stack, String[] args) {
        return suggest(stack.getSender(), args);
    }

    /** Player names are only those the sender can see; nothing here touches the endpoint (may run off-thread). */
    Collection<String> suggest(CommandSender sender, String[] args) {
        List<String> names = new ArrayList<>();
        if (args.length == 2) {
            for (Player p : sender.getServer().getOnlinePlayers()) {
                if (!(sender instanceof Player viewer) || viewer.canSee(p)) {
                    names.add(p.getName());
                }
            }
        }
        return AdminCommand.suggest(names, mayChange(sender), args);
    }
}
