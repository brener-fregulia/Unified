package unified.qol.feature.targetinfo;

import net.minecraft.resources.Identifier;
import unified.client.LoaderHooks;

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
        LoaderHooks.get().hudAfterBossBars(ELEMENT, TargetInfoRenderer::extract);
        ShulkerSnapshots.register();
        // Counted here, not in the renderer, so ticking before resources load never initializes rendering classes.
        LoaderHooks.get().onTick(mc -> clientTicks++);
        // Owner names learned during one connection never outlive it (§19).
        LoaderHooks.get().onJoin(() -> TargetResolver.OWNER_NAMES.clear());
        LoaderHooks.get().onDisconnect(mc -> TargetResolver.OWNER_NAMES.clear());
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
