package unified.optimizations.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** FastQuit (fastquit-v1.md §6): draws frames while waiting for a save, the way vanilla's own save wait does:
 * before 26.1 with {@code runTick(false)}. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Invoker("runTick")
    void unifiedOptimizations$renderFrame(boolean advanceGameTime);
}
