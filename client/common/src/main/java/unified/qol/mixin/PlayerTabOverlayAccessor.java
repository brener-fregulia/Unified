package unified.qol.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Target Info BUG-TI-01 (target-info-v1.md §8): read-only access to whether vanilla shows the Player List. Vanilla
 * decides it each frame from the Player List key binding (as remapped), the server kind, the listed players and the
 * list objective, and keeps the answer in this field (26.3 Hud, 26.4 PlayerTabOverlay, same field on both).
 */
@Mixin(PlayerTabOverlay.class)
public interface PlayerTabOverlayAccessor {
    @Accessor("visible")
    boolean qolUnified$visible();
}
