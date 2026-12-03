package unified.server.mixin;

import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerStateData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only access to the authoritative cooldown end tick (package-private in Minecraft 26.3). Never written. */
@Mixin(TrialSpawnerStateData.class)
public interface TrialSpawnerCooldownAccessor {
    @Accessor("cooldownEndsAt")
    long unifiedServer$cooldownEndsAt();
}
