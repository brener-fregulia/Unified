package unified.settings.api;

import java.util.List;

/**
 * One feature as the shared sidebar and search see it.
 *
 * @param categoryId the module's category id; unique within the module
 * @param name translated name, for search
 * @param description translated description, for search
 * @param settings its settings, for search; copied (no null element)
 */
public record WorkspaceFeature(String categoryId, String categoryNameKey, String id, String nameKey, String name,
        String description, List<WorkspaceSetting> settings) {

    public WorkspaceFeature {
        settings = List.copyOf(settings);
    }

    /** A feature without settings. */
    public WorkspaceFeature(String categoryId, String categoryNameKey, String id, String nameKey, String name,
            String description) {
        this(categoryId, categoryNameKey, id, nameKey, name, description, List.of());
    }
}
