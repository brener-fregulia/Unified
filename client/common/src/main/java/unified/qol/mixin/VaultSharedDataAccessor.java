package unified.qol.mixin;

import java.util.Set;
import java.util.UUID;
import net.minecraft.world.level.block.entity.vault.VaultSharedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Target Info Mixin TI-2 (target-info-v1.md §20): read-only access to a vault's synced connected players (detected
 * players not yet rewarded), which vanilla sends to every client in the block entity update. The getter is
 * package-private in 26.3. No setter and no injection: vault behavior is unchanged.
 */
@Mixin(VaultSharedData.class)
public interface VaultSharedDataAccessor {
    @Invoker("getConnectedPlayers")
    Set<UUID> qolUnified$connectedPlayers();
}
