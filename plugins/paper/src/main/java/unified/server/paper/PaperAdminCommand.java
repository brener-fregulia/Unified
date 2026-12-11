package unified.server.paper;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import unified.protocol.server.AdminCommand;
import unified.protocol.server.CompanionDiagnostics;

/**
 * {@code /unified} on Paper (SC7): a Brigadier {@link BasicCommand} registered through the lifecycle API. Paper checks
 * {@link #permission()} ({@value #PERMISSION}, declared in paper-plugin.yml with {@code default: op}) before running
 * or suggesting it; the console has every permission. Read-only.
 */
final class PaperAdminCommand implements BasicCommand {
    static final String PERMISSION = "unified.admin";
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
        AdminCommand.Reply reply = AdminCommand.run(source, label, args);
        for (String line : reply.lines()) {
            sender.sendMessage(Component.text(line, color(line, reply.success())));
        }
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
        return AdminCommand.suggest(names, args);
    }
}
