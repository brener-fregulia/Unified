package unified.client.era;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.EditBox;

/** Text boxes as this Minecraft version has them (version adapter). */
public final class TextBoxes {
    private TextBoxes() {}

    /**
     * Calls the listener when the text changes. 1.21.11 also reports every move of the cursor, which would make a
     * screen that rebuilds itself and restores the cursor do so forever.
     */
    public static void onText(EditBox box, Consumer<String> listener) {
        String[] last = {box.getValue()};
        box.setResponder(text -> {
            if (!text.equals(last[0])) {
                last[0] = text;
                listener.accept(text);
            }
        });
    }
}
