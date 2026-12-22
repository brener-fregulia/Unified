package unified.release;

import java.util.Locale;

/** A loader or server platform an artifact runs on; the ids are the approved file-name suffixes. */
public enum Platform {
    FABRIC, NEOFORGE, FORGE, PAPER;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Platform of(String id) throws ReleaseException {
        for (Platform platform : values()) {
            if (platform.id().equals(id)) {
                return platform;
            }
        }
        throw new ReleaseException("unknown platform " + id);
    }
}
