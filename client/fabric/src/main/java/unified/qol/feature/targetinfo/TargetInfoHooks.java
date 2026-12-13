package unified.qol.feature.targetinfo;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import unified.qol.core.era.EraClient;

/**
 * Registers the overlay once, on the first enable, right after the vanilla boss bars. Fabric offers no way to remove
 * a HUD element, so it checks {@link TargetInfoFeature#activeSettings()} and returns at once while inactive.
 */
final class TargetInfoHooks {
    static final Identifier ELEMENT = Identifier.fromNamespaceAndPath("qol_unified", TargetInfoSettings.ID);

    /** Client ticks since install; client thread only. Runs also while the server's ticking is frozen. */
    private static long clientTicks;

    private TargetInfoHooks() {
    }

    static long clientTicks() {
        return clientTicks;
    }

    static void install() {
        EraClient.hudAfterBossBar(ELEMENT, TargetInfoRenderer::extract);
        ShulkerSnapshots.register();
        // Counted here, not in the renderer, so ticking before resources load never initializes rendering classes.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> clientTicks++);
        // Owner names learned during one connection never outlive it (§19).
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> TargetResolver.OWNER_NAMES.clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> TargetResolver.OWNER_NAMES.clear());
        // Optional server companion (§22): announced and negotiated only once Target Info is first enabled.
        unified.qol.core.companion.CompanionClient.addListener(
                unified.protocol.capability.TrialSpawnerCooldown.ID, ServerCooldowns.INSTANCE);
        unified.qol.core.companion.CompanionClient.addListener(
                unified.protocol.capability.ShulkerBoxSummary.ID, ServerShulkerSummaries.INSTANCE);
        unified.qol.core.companion.CompanionClient.addListener(
                unified.protocol.capability.EntityOwner.ID, ServerOwners.INSTANCE);
        unified.qol.core.companion.CompanionClient.addListener(
                unified.protocol.capability.BlockProgress.ID, ServerBlockProgress.INSTANCE);
        unified.qol.core.companion.CompanionClient.addListener(
                unified.protocol.capability.EntityTimers.ID, ServerTimers.INSTANCE);
        unified.qol.core.companion.CompanionClient.install(() -> TargetInfoFeature.activeSettings() != null);
    }
}
