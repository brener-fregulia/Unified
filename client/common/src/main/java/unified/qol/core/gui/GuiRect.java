package unified.qol.core.gui;

/**
 * A rectangle in screen GUI pixels (MG1 of the modular inventory GUI, modular-inventory-gui-v1.md §2–§5). Empty when
 * width or height is 0 or less.
 */
public record GuiRect(int x, int y, int width, int height) {
    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public boolean isEmpty() {
        return width <= 0 || height <= 0;
    }

    public boolean intersects(GuiRect o) {
        return !isEmpty() && !o.isEmpty() && x < o.right() && o.x < right() && y < o.bottom() && o.y < bottom();
    }
}
