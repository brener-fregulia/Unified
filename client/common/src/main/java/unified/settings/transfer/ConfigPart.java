package unified.settings.transfer;

/**
 * One owner's configuration file as import and export see it: {@code <config>/<id>/config.json}, whose content belongs
 * to its owner alone (docs/specifications/unified-config-bundle-v1.md).
 *
 * @param schemaVersion the newest schema this client reads and writes
 * @param nameKey the owner's display name
 */
public record ConfigPart(String id, int schemaVersion, String nameKey) {
    /** The file's name in a bundle and below the configuration directory. */
    public String entry() {
        return id + "/config.json";
    }
}
