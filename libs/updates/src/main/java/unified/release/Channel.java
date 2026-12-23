package unified.release;

import java.util.Locale;
import unified.core.version.UnifiedVersion;

/** Release channel. A manifest lists releases of its channel and of every more stable one. */
public enum Channel {
    STABLE, BETA, ALPHA;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Channel of(String id) throws ReleaseException {
        for (Channel channel : values()) {
            if (channel.id().equals(id)) {
                return channel;
            }
        }
        throw new ReleaseException("unknown channel " + id);
    }

    /** The channel a version belongs to; derived, so it can never disagree with the version. */
    public static Channel of(UnifiedVersion version) {
        return switch (version.stage()) {
            case RELEASE -> STABLE;
            case RC, BETA -> BETA;
            case ALPHA -> ALPHA;
        };
    }

    /** Whether a manifest of this channel may list {@code version}: its channel or a more stable one. */
    public boolean lists(UnifiedVersion version) {
        return of(version).ordinal() <= ordinal();
    }
}
