package unified.client.era;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.EditBox;

/** Text boxes as this Minecraft version has them (version adapter). */
public final class TextBoxes {
    private TextBoxes() {}

    /** Calls the listener when the text changes. */
    public static void onText(EditBox box, Consumer<String> listener) {
        box.setResponder(listener);
    }
}
