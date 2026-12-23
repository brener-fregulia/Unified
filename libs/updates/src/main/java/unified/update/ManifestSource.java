package unified.update;

import java.io.IOException;

/** Where manifests come from. Nothing a source returns is trusted; only the signature check decides. */
public interface ManifestSource {
    /**
     * Reads the small files {@code names}, all of them or none, within the source's own time and size limits.
     *
     * @throws IOException for anything but complete answers, an interrupted wait included
     */
    byte[][] fetch(String... names) throws IOException;
}
