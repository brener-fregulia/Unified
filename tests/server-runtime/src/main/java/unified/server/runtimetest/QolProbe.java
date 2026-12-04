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

    static List<String> lines() {
        TargetView view = TargetInfoRenderer.lastDrawn();
        return view == null ? List.of() : view.lines().stream().map(Component::getString).toList();
    }
}
