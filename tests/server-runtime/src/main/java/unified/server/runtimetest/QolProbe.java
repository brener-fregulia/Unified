package unified.server.runtimetest;

import java.util.List;
import net.minecraft.network.chat.Component;
import unified.protocol.Capabilities;
import unified.qol.core.companion.CompanionClient;
import unified.qol.feature.targetinfo.TargetInfoRenderer;
import unified.qol.feature.targetinfo.TargetView;

/** QoL-side reads; loaded only when QoL is installed. Client thread. */
final class QolProbe {
    private QolProbe() {
    }

    static Object session() {
        return CompanionClient.session().orElse(null);
    }

    static boolean hasCooldownGrant() {
        return CompanionClient.session().map(s -> s.supports(Capabilities.TRIAL_SPAWNER_COOLDOWN)).orElse(false);
    }

    static boolean hasShulkerGrant() {
        return CompanionClient.session().map(s -> s.supports(Capabilities.SHULKER_SUMMARY)).orElse(false);
    }

    /** Server thread: sessions of the integrated server's own host (SC8), or -1 when it is not running. */
    static int hostSessions() {
        var host = unified.qol.core.companion.IntegratedHost.current();
        return host == null ? -1 : host.sessionCount();
    }

    static boolean hasOwnerGrant() {
        return CompanionClient.session().map(s -> s.supports(Capabilities.ENTITY_OWNER)).orElse(false);
    }

    static boolean hasTimersGrant() {
        return CompanionClient.session().map(s -> s.supports(Capabilities.ENTITY_TIMERS)).orElse(false);
    }

    static boolean hasProgressGrant() {
        return CompanionClient.session().map(s -> s.supports(Capabilities.BLOCK_PROGRESS)).orElse(false);
    }

    /** SC9.2: OFFER_CHANGED renegotiations on this connection. */
    static long offerChanges() {
        return CompanionClient.offerChangesForDevelopment();
    }

    static boolean hasAdminGrant() {
        return CompanionClient.session().map(s -> s.supports(Capabilities.ADMIN)).orElse(false);
    }

    /** SC9.2: sends one admin request; its id, or 0 when nothing was sent. */
    static int admin(unified.protocol.admin.AdminOp op) {
        return CompanionClient.adminForDevelopment(op);
    }

    /** SC9.2: the result for {@code id}, or {@code null} while none arrived. */
    static unified.protocol.message.Message.AdminResult adminResult(int id) {
        return CompanionClient.adminResultsForDevelopment().stream().filter(r -> r.requestId() == id).findFirst()
                .orElse(null);
    }

    /** QUERY frames this client has sent (development counter). */
    static long queriesSent() {
        return CompanionClient.queriesSentForDevelopment();
    }

    static List<String> lines() {
        TargetView view = TargetInfoRenderer.lastDrawn();
        return view == null ? List.of() : view.lines().stream().map(Component::getString).toList();
    }
}
