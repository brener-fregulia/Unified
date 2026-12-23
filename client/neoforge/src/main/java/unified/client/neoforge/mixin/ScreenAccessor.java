package unified.client.neoforge.mixin;

import java.util.List;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The lists NeoForge's screen events do not open: a widget at its own Tab position needs them. */
@Mixin(Screen.class)
public interface ScreenAccessor {
    @Accessor("children")
    List<GuiEventListener> unifiedClient$children();

    @Accessor("narratables")
    List<NarratableEntry> unifiedClient$narratables();
}
