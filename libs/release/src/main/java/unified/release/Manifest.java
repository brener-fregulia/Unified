package unified.release;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** The current releases of one product on one channel, valid from {@code issued} until {@code expires}. */
public record Manifest(Product product, Channel channel, long sequence, Instant issued, Instant expires,
        List<Release> releases) {
    /** Bounds how long a client that is kept away from newer manifests can be misled by an old one. */
    public static final Duration MAX_VALIDITY = Duration.ofDays(366);
    static final long MAX_SEQUENCE = 1_000_000_000L;

    public Manifest {
        Objects.requireNonNull(product, "product");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(issued, "issued");
        Objects.requireNonNull(expires, "expires");
        releases = List.copyOf(releases);
    }

    void validate() throws ReleaseException {
        Release.check(sequence >= 1 && sequence <= MAX_SEQUENCE, "sequence out of range");
        Release.check(issued.getNano() == 0 && expires.getNano() == 0, "times must be whole seconds");
        Release.check(expires.isAfter(issued) && !expires.isAfter(issued.plus(MAX_VALIDITY)),
                "expires must be after issued, by at most " + MAX_VALIDITY.toDays() + " days");
        Release previous = null;
        for (Release release : releases) {
            release.validate();
            Release.check(release.product() == product, release.version() + " is not a " + product.id() + " release");
            Release.check(channel.lists(release.version()), release.version() + " is less stable than the "
                    + channel.id() + " channel");
            Release.check(previous == null || Release.LISTING.compare(previous.version(), release.version()) < 0,
                    "releases must be unique and in listing order");
            previous = release;
        }
    }

    /**
     * Checks this manifest as the successor of {@code last}: same product and channel, the next sequence, not issued
     * earlier, and no release that both list may differ (published releases are immutable).
     */
    void validateAfter(Manifest last) throws ReleaseException {
        Release.check(last.product == product && last.channel == channel,
                "the previous manifest is for another product or channel");
        Release.check(sequence == last.sequence + 1, "sequence must be " + (last.sequence + 1));
        Release.check(!issued.isBefore(last.issued), "issued before the previous manifest");
        for (Release release : releases) {
            for (Release old : last.releases) {
                Release.check(!old.version().equals(release.version()) || old.equals(release),
                        release.version() + " differs from the already published release; use a new version");
            }
        }
    }
}
