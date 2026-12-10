package unified.qol.feature.effecthud;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * Installs Effect HUD's callbacks once, on the first enable (Fabric offers no way to remove them; each does nothing
 * while the feature is inactive). Every client tick the player's active effects, as the client holds them (server
 * updates plus the client's own countdown), feed the duration tracker; effects no longer active are forgotten. Joining
 * or leaving a world forgets everything.
 */
final class EffectHudHooks {
    private EffectHudHooks() {
    }

    static void install() {
        ClientTickEvents.END_CLIENT_TICK.register(EffectHudHooks::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> EffectHudState.TRACKER.clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> EffectHudState.TRACKER.clear());
    }

    static void tick(Minecraft mc) {
        if (EffectHudFeature.activeSettings() == null) {
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null) {
            EffectHudState.TRACKER.clear();
            return;
        }
        List<Object> active = new ArrayList<>();
        for (MobEffectInstance instance : player.getActiveEffects()) {
            EffectHudState.TRACKER.observe(instance.getEffect(), instance.getDuration(), instance.getAmplifier());
            active.add(instance.getEffect());
        }
        EffectHudState.TRACKER.retain(active);
    }
}
