package unified.release;

import java.time.Duration;
import java.time.Instant;

/** Reads a manifest only after its signature is verified, then checks that it answers the question that was asked. */
public final class SignedManifest {
    /** Tolerated difference between the issuer's clock and the reader's. */
    static final Duration CLOCK_SKEW = Duration.ofDays(1);

    private SignedManifest() {
    }

    /**
     * @param minimumSequence the highest sequence accepted before for this product and channel (0 if none); a lower one
     *     is an old manifest served again
     */
    public static Manifest open(byte[] document, byte[] signature, TrustedKeys keys, Product product, Channel channel,
            Instant now, long minimumSequence) throws ReleaseException {
        Release.check(document.length <= ReleaseJson.MAX_BYTES, "larger than " + ReleaseJson.MAX_BYTES + " bytes");
        keys.verify(document, signature);
        Manifest manifest = ReleaseJson.readManifest(document);
        Release.check(manifest.product() == product, "manifest is for " + manifest.product().id());
        Release.check(manifest.channel() == channel, "manifest is for the " + manifest.channel().id() + " channel");
        Release.check(manifest.sequence() >= minimumSequence, "sequence " + manifest.sequence() + " is older than "
                + minimumSequence);
        Release.check(!manifest.issued().isAfter(now.plus(CLOCK_SKEW)), "issued in the future");
        Release.check(now.isBefore(manifest.expires()), "expired on " + manifest.expires());
        return manifest;
    }
}
