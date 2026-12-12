package unified.qol.core;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable description of a feature (M0 §3.1). Invalid descriptors are rejected on construction.
 *
 * @param requires settings that only apply while a boolean setting of the same feature is on (EH1, 2026-12-10): key
 *     to that boolean's key. The panel shows the dependent control inactive while the boolean is off; its value is
 *     kept and validated as usual.
 */
public record FeatureDescriptor(
        String id,
        FeatureCategory category,
        boolean defaultEnabled,
        ApplyMode toggleMode,
        List<SettingDescriptor> settings,
        List<ConflictDescriptor> conflicts,
        SettingsRule rule,
        Map<String, String> requires) {

    /** A descriptor whose settings have no cross-setting rule. */
    public FeatureDescriptor(String id, FeatureCategory category, boolean defaultEnabled, ApplyMode toggleMode,
            List<SettingDescriptor> settings, List<ConflictDescriptor> conflicts) {
        this(id, category, defaultEnabled, toggleMode, settings, conflicts, SettingsRule.NONE, Map.of());
    }

    /** A descriptor with a cross-setting rule and no dependent settings. */
    public FeatureDescriptor(String id, FeatureCategory category, boolean defaultEnabled, ApplyMode toggleMode,
            List<SettingDescriptor> settings, List<ConflictDescriptor> conflicts, SettingsRule rule) {
        this(id, category, defaultEnabled, toggleMode, settings, conflicts, rule, Map.of());
    }

    public FeatureDescriptor {
        Objects.requireNonNull(rule, "rule");
        Identifiers.requireFeatureId(id);
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(toggleMode, "toggleMode");
        settings = List.copyOf(settings);
        conflicts = List.copyOf(conflicts);
        var keys = new HashSet<String>();
        for (SettingDescriptor setting : settings) {
            if (!keys.add(setting.key())) {
                throw new IllegalArgumentException("Feature " + id + ": duplicate setting key " + setting.key());
            }
        }
        requires = Map.copyOf(requires);
        for (Map.Entry<String, String> r : requires.entrySet()) {
            boolean parentIsBoolean = settings.stream().anyMatch(st -> st.key().equals(r.getValue())
                    && st instanceof SettingDescriptor.BooleanSetting);
            if (!keys.contains(r.getKey()) || !parentIsBoolean || r.getKey().equals(r.getValue())) {
                throw new IllegalArgumentException("Feature " + id + ": " + r.getKey() + " cannot require "
                        + r.getValue());
            }
        }
    }

    /** Whether {@code key}'s control applies with these values: true unless the boolean it requires is off. */
    public boolean settingApplies(String key, SettingsSnapshot values) {
        String parent = requires.get(key);
        return parent == null || values.getBoolean(parent);
    }

    public String nameKey() {
        return Identifiers.TRANSLATION_PREFIX + id + ".name";
    }

    public String descriptionKey() {
        return Identifiers.TRANSLATION_PREFIX + id + ".description";
    }

    public Optional<SettingDescriptor> setting(String key) {
        return settings.stream().filter(s -> s.key().equals(key)).findFirst();
    }
}
