package unified.qol.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Enhanced Debug (enhanced-debug-v1.md §5.2): the F3 + F6 search text, restored after the color picker closes. */
@Mixin(DebugOptionsScreen.class)
public interface DebugOptionsScreenAccessor {
    @Accessor("searchBox")
    EditBox qolUnified$searchBox();
}
