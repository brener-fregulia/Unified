package unified.qol.feature.keyboardmap;

import java.util.EnumSet;

/** A view of keys held alongside the inspected input, never a binding or an event handler. */
final class Inspection {
    enum Modifier { CTRL, SHIFT, ALT, SUPER }

    private final EnumSet<Modifier> held = EnumSet.noneOf(Modifier.class);

    void toggle(Modifier modifier) {
        if (!held.add(modifier)) held.remove(modifier);
    }

    void clear() {
        held.clear();
    }

    boolean selected(Modifier modifier) {
        return held.contains(modifier);
    }

    boolean active() {
        return !held.isEmpty();
    }

    /** Context hints for supported Shulker Access screens. Combined gestures have no priority promise. */
    String mouseGesture(InputId input) {
        if (input.kind() != InputId.Kind.MOUSE) return null;
        if (selected(Modifier.ALT)) {
            return switch (input.code()) {
                case MouseLayout.LEFT -> selected(Modifier.SHIFT) ? "quick_insert" : "quick_take";
                case MouseLayout.RIGHT -> "quick_transfer";
                case MouseLayout.MIDDLE -> "panel";
                default -> null;
            };
        }
        return selected(Modifier.SHIFT) && input.code() == MouseLayout.LEFT ? "quick_move" : null;
    }

    boolean focusSearch(InputId input, int fKey, boolean command) {
        return input.kind() == InputId.Kind.KEYBOARD && input.code() == fKey
                && selected(command ? Modifier.SUPER : Modifier.CTRL);
    }
}
