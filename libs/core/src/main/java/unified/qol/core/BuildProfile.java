package unified.qol.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * What a build may contain (docs/development/build-profiles.md). Exclusion is physical: code a profile may not have is
 * in another source set and absent from its JAR. {@link #permits} repeats the rule at registration, so a wrongly
 * placed feature stops the start instead of running. A profile is not a release channel.
 */
public enum BuildProfile {
    DEVELOPMENT,
    PREVIEW,
    PRODUCTION;

    /** One word in every packaged client; the preview build replaces it. */
    static final String RESOURCE = "/assets/unified_client/build-profile.txt";

    public boolean permits(FeatureMaturity maturity) {
        return switch (maturity) {
            case STABLE, EXPERIMENTAL -> true;
            case PREVIEW -> this != PRODUCTION;
            case INTERNAL -> this == DEVELOPMENT;
        };
    }

    /** The profile of the running build; anything unreadable or unknown is {@link #PRODUCTION}, the strictest. */
    public static BuildProfile current(boolean developmentEnvironment) {
        if (developmentEnvironment) {
            return DEVELOPMENT;
        }
        try (InputStream in = BuildProfile.class.getResourceAsStream(RESOURCE)) {
            return in == null ? PRODUCTION : parse(new String(in.readNBytes(64), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return PRODUCTION;
        }
    }

    static BuildProfile parse(String text) {
        return text.strip().equals("preview") ? PREVIEW : PRODUCTION;
    }
}
