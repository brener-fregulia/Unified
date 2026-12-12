package unified.optimizations.core;

import java.util.List;

/**
 * One optimization: its identity, where it appears in Unified Settings and its default. Only implemented features are
 * listed in {@link OptimizationFeatures#ALL}.
 *
 * @param conflicts Fabric mod ids that do the same job; while one is installed the feature stays inactive
 */
public record OptimizationFeature(String id, Category category, boolean defaultEnabled, List<String> conflicts) {
    public OptimizationFeature {
        conflicts = List.copyOf(conflicts);
    }

    public String nameKey() {
        return "unified_optimizations.feature." + id + ".name";
    }

    public String descriptionKey() {
        return "unified_optimizations.feature." + id + ".description";
    }

    /** Settings categories, in display order. */
    public enum Category {
        NETWORK("network"),
        PERFORMANCE("performance");

        private final String id;

        Category(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public String nameKey() {
            return "unified_optimizations.category." + id;
        }
    }
}
