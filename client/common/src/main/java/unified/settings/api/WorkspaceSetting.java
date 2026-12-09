package unified.settings.api;

import java.util.List;

/**
 * One setting as search sees it.
 *
 * @param label translated name
 * @param optionLabels translated labels of its values, for search; copied (no null element)
 */
public record WorkspaceSetting(String key, String nameKey, String label, List<String> optionLabels) {

    public WorkspaceSetting {
        optionLabels = List.copyOf(optionLabels);
    }

    /** A setting without option labels. */
    public WorkspaceSetting(String key, String nameKey, String label) {
        this(key, nameKey, label, List.of());
    }
}
