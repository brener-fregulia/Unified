package unified.qol.feature.targetinfo;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Tame status and owner of an animal (target-info-v1.md §7.2, §19). Pure: the Minecraft side passes the synced tame
 * flag, the synced owner UUID (when the entity type syncs one) and a local name resolver. Three facts stay apart:
 * whether the animal is tame, whether its owner's UUID reached the client, and whether a name is known locally. A
 * UUID is never turned into a displayed name, and nothing here guesses one.
 */
public final class TameOwnership {
    private TameOwnership() {
    }

    public sealed interface State permits Wild, Tamed, Owned, OwnerUnavailable {
    }

    /** Not tame, or nothing says it is: no line. Never shown as "wild". */
    public record Wild() implements State {
    }

    /** Tame, but the server sends no owner for this entity type (the horse family) or none is set. */
    public record Tamed() implements State {
    }

    /** Tame, owner UUID synced and its name resolved locally. */
    public record Owned(String name) implements State {
    }

    /** Tame, owner UUID synced, but no local source knows the name (owner offline or never seen this session). */
    public record OwnerUnavailable() implements State {
    }

    /**
     * @param tame the synced tame flag
     * @param owner the synced owner UUID; empty when the entity type does not sync it or no owner is set
     * @param names a local-only resolver; returns null or blank when the name is not known
     */
    public static State of(boolean tame, Optional<UUID> owner, Function<UUID, String> names) {
        if (!tame) {
            return new Wild();
        }
        if (owner.isEmpty()) {
            return new Tamed();
        }
        String name = names.apply(owner.get());
        return name == null || name.isBlank() ? new OwnerUnavailable() : new Owned(name);
    }
}
