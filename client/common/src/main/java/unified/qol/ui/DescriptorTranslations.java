package unified.qol.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import unified.qol.core.ConflictDescriptor;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.SettingDescriptor;

/**
 * The translation keys a feature's entry in the settings needs: name, description, each setting, each option of an
 * enum setting and each conflict reason.
 */
public final class DescriptorTranslations {
    private DescriptorTranslations() {
    }

    public static List<String> requiredKeys(FeatureDescriptor descriptor) {
        String id = descriptor.id();
        List<String> keys = new ArrayList<>();
        keys.add(descriptor.nameKey());
        keys.add(descriptor.descriptionKey());
        for (SettingDescriptor setting : descriptor.settings()) {
            keys.add(setting.nameKey(id));
            if (setting instanceof SettingDescriptor.EnumSetting enumSetting) {
                for (String value : enumSetting.values()) {
                    keys.add(UiKeys.enumValue(id, enumSetting.key(), value));
                }
            }
        }
        for (ConflictDescriptor conflict : descriptor.conflicts()) {
            keys.add(conflict.reasonKey());
        }
        return keys;
    }

    /** The required keys that {@code available} lacks, in declaration order. */
    public static List<String> missing(FeatureDescriptor descriptor, Set<String> available) {
        List<String> missing = new ArrayList<>();
        for (String key : requiredKeys(descriptor)) {
            if (!available.contains(key)) {
                missing.add(key);
            }
        }
        return missing;
    }
}
