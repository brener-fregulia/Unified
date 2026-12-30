package unified.server.runtimetest;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import unified.protocol.admin.AdminOp;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.message.Message;

/**
 * SC9.2 over a real connection: the client negotiated {@code unified:admin} through SCHEMAS, then typed requests
 * travel the play channel. A player without permission gets INFO only; an operator (level 4) reads the schema and
 * changes a value through the server's LiveConfig, audited as {@code via protocol}; a stale revision is a CONFLICT.
 */
final class AdminProtocolScenario {
    private AdminProtocolScenario() {
    }

    static void run(ClientGameTestContext ctx, Consumer<String> command, Function<String, List<String>> console,
            Function<String, String> config, IntSupplier mark, IntFunction<List<String>> audit, String player,
            String where) {
        // SC9.2-D12: a limit change just before (playerPermissions) renegotiates the session; wait for it.
        ctx.waitFor(mc -> QolProbe.session() != null && QolProbe.hasAdminGrant(), 200);
        check(ctx.computeOnClient(mc -> QolProbe.hasAdminGrant()), where + ": unified:admin negotiated");

        command.accept("deop " + player);
        ctx.waitTicks(20);
        guest(ctx, where);

        command.accept("op " + player);
        ctx.waitTicks(20);
        operator(ctx, console, config, mark, audit, player, where);
        command.accept("deop " + player);
        ctx.waitTicks(20);
    }

    /** The integrated host (SC8): INFO, no configuration to administer, whoever asks. */
    static void host(ClientGameTestContext ctx, String where) {
        check(ctx.computeOnClient(mc -> QolProbe.hasAdminGrant()), where + ": unified:admin negotiated with the host");
        Message.AdminResult info = request(ctx, new AdminOp.Info(), where + " host INFO");
        check(info.status() == AdminStatus.OK
                && ((AdminPayload.Info) info.payload()).platform().toString().equals("unified:integrated"),
                where + ": host INFO " + info);
        Message.AdminResult schema = request(ctx, new AdminOp.Schema(0), where + " host SCHEMA");
        check(schema.status() == AdminStatus.UNSUPPORTED_OPERATION, where + ": host SCHEMA unsupported " + schema);
    }

    /** A player without the admin permissions: INFO only, no revision, nothing else. */
    static void guest(ClientGameTestContext ctx, String where) {
        check(ctx.computeOnClient(mc -> QolProbe.hasAdminGrant()), where + ": unified:admin negotiated");
        Message.AdminResult info = request(ctx, new AdminOp.Info(), where + " guest INFO");
        check(info.status() == AdminStatus.OK && info.revision() == 0, where + ": guest INFO without revision " + info);
        check(((AdminPayload.Info) info.payload()).protocolMax() == 1, where + ": protocol 1 " + info);
        Message.AdminResult schema = request(ctx, new AdminOp.Schema(0), where + " guest SCHEMA");
        check(schema.status() == AdminStatus.DENIED, where + ": guest SCHEMA denied " + schema);
        Message.AdminResult counters = request(ctx, new AdminOp.Diagnostics(2), where + " guest DIAGNOSTICS");
        check(counters.status() == AdminStatus.DENIED && counters.payload() == null,
                where + ": no diagnostics for a guest " + counters);
    }

    private static void operator(ClientGameTestContext ctx, Function<String, List<String>> console,
            Function<String, String> config, IntSupplier mark, IntFunction<List<String>> audit, String player,
            String where) {
        String burst = config.apply("limits.burst");
        int log = mark.getAsInt();
        long revision = request(ctx, new AdminOp.Info(), where + " operator INFO").revision();
        check(revision > 0, where + ": an operator sees the revision");
        Message.AdminResult page = request(ctx, new AdminOp.Schema(0), where + " operator SCHEMA");
        check(page.status() == AdminStatus.OK && ((AdminPayload.SchemaPage) page.payload()).entries().stream()
                .anyMatch(e -> e.key().equals("limits.burst") && (e.flags() & AdminPayload.WRITABLE) != 0),
                where + ": schema writable for level 4 " + page);
        Message.AdminResult stale = request(ctx, new AdminOp.Set(revision + 7, "limits.burst", new AdminValue.Int(5)),
                where + " stale SET");
        check(stale.status() == AdminStatus.CONFLICT && stale.revision() == revision, where + ": CONFLICT " + stale);
        ctx.waitTicks(25); // one write per second per session
        Message.AdminResult set = request(ctx, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(5)),
                where + " SET");
        check(set.status() == AdminStatus.OK && set.revision() == revision + 1, where + ": SET applied " + set);
        check(config.apply("limits.burst").equals("5"), where + ": live value");
        check(audit.apply(log).stream().anyMatch(l -> l.contains("limits.burst " + burst + " -> 5 by " + player)
                && l.endsWith("via protocol")), where + ": audited via protocol " + audit.apply(log));
        console.apply("unified config set limits.burst " + burst);
    }

    /**
     * BUSY asks for another try, with a new id: the first requests on a server that has just started may spend its tick
     * budget (SC9.2). Every other answer is returned as it is.
     */
    private static Message.AdminResult request(ClientGameTestContext ctx, AdminOp op, String what) {
        Message.AdminResult result = once(ctx, op, what);
        for (int again = 0; again < 5 && result.status() == AdminStatus.BUSY; again++) {
            ctx.waitTicks(25);
            result = once(ctx, op, what);
        }
        return result;
    }

    private static Message.AdminResult once(ClientGameTestContext ctx, AdminOp op, String what) {
        int id = ctx.computeOnClient(mc -> QolProbe.admin(op));
        check(id != 0, what + ": sent");
        ctx.waitFor(mc -> QolProbe.adminResult(id) != null, 200);
        return ctx.computeOnClient(mc -> QolProbe.adminResult(id));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
