package unified.server.paper;

import org.bukkit.attribute.Attribute;

/** The player's reach attributes; Paper 1.21.1 and earlier call them {@code PLAYER_*} (src/playerRange). */
final class InteractionRange {
    static final Attribute BLOCK = Attribute.BLOCK_INTERACTION_RANGE;
    static final Attribute ENTITY = Attribute.ENTITY_INTERACTION_RANGE;

    private InteractionRange() {
    }
}
