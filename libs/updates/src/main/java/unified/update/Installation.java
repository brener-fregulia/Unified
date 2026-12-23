package unified.update;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import unified.core.version.UnifiedVersion;
import unified.release.Channel;
import unified.release.Manifest;
import unified.release.Platform;
import unified.release.Product;
import unified.release.Release;

/**
 * What runs here, and therefore which releases apply. {@code minecraft} is the running game's release, which may differ
 * from the version's build target. A protocol range of 0 to 0 means no protocol requirement (the client).
 */
public record Installation(Product product, Platform platform, UnifiedVersion version, String minecraft, int java,
        int protocolMin, int protocolMax) {
    public Installation {
        Objects.requireNonNull(product, "product");
        Objects.requireNonNull(platform, "platform");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(minecraft, "minecraft");
    }

    /** The channel an installation follows unless its user chooses another: the one its own version belongs to. */
    public Channel ownChannel() {
        return Channel.of(version);
    }

    /**
     * The newest release of {@code manifest} that applies here: same product and build target (versions of different
     * Minecraft targets have no order), a file for this platform that lists the running Minecraft release exactly, a
     * Java requirement this runtime meets, {@code channel} or a more stable one, and an overlapping protocol range.
     */
    public Optional<Release> latest(Manifest manifest, Channel channel) {
        if (manifest.product() != product) {
            return Optional.empty();
        }
        return manifest.releases().stream().filter(release -> applies(release, channel))
                .max(Comparator.comparing(Release::version, UnifiedVersion::compareWithinTarget));
    }

    private boolean applies(Release release, Channel channel) {
        return release.version().sameTarget(version) && channel.lists(release.version()) && release.java() <= java
                && (protocolMax == 0 || release.protocolMin() <= protocolMax && release.protocolMax() >= protocolMin)
                && release.artifacts().stream().anyMatch(artifact ->
                        artifact.platforms().getOrDefault(platform, List.of()).contains(minecraft));
    }

    public boolean isNewer(Release release) {
        return release.version().compareWithinTarget(version) > 0;
    }
}
