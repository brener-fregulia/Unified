package unified.release;

/** A published product. The names are the approved file-name prefixes and tag namespaces (versioning.md). */
public enum Product {
    CLIENT("unified-client", "client"),
    SERVER("unified-server", "server");

    /** The repository every release URL must be in; compiled in, never read from metadata. */
    static final String REPOSITORY = "https://github.com/brener-fregulia/Unified/";

    private final String id;
    private final String tagPrefix;

    Product(String id, String tagPrefix) {
        this.id = id;
        this.tagPrefix = tagPrefix;
    }

    public String id() {
        return id;
    }

    static Product of(String id) throws ReleaseException {
        for (Product product : values()) {
            if (product.id.equals(id)) {
                return product;
            }
        }
        throw new ReleaseException("unknown product " + id);
    }

    String tag(String version) {
        return tagPrefix + "/v" + version;
    }

    /** The release page, in the compiled-in repository. */
    public String notesUrl(String version) {
        return REPOSITORY + "releases/tag/" + tag(version);
    }

    String downloadUrl(String version, String file) {
        return REPOSITORY + "releases/download/" + tag(version) + "/" + file;
    }
}
