package unified.client.era;

import com.mojang.blaze3d.platform.InputConstants;

/** A key press or release as the shared sources see it. */
public record KeyEvent(int key, int scancode, int modifiers) implements InputWithModifiers {
    public static KeyEvent of(int key, int scancode, int modifiers) {
        return new KeyEvent(key, scancode, modifiers);
    }

    public boolean isEscape() {
        return key == InputConstants.KEY_ESCAPE;
    }

    public boolean isLeft() {
        return key == InputConstants.KEY_LEFT;
    }

    public boolean isRight() {
        return key == InputConstants.KEY_RIGHT;
    }

    public boolean isUp() {
        return key == InputConstants.KEY_UP;
    }

    public boolean isDown() {
        return key == InputConstants.KEY_DOWN;
    }
}
