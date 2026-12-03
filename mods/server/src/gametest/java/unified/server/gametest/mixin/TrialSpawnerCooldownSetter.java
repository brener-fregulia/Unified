package unified.server.gametest.mixin;

import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerStateData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Test-only: sets a spawner's cooldown end so a test can create a known cooldown. Never in the companion JAR. */
@Mixin(TrialSpawnerStateData.class)
public interface TrialSpawnerCooldownSetter {
    @Accessor("cooldownEndsAt")
    void unifiedServerTest$setCooldownEndsAt(long tick);
}
