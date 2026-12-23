package unified.qol;

import unified.qol.core.Feature;
import java.util.List;

/**
 * Features a production build does not contain, each source under one fixed entrypoint name
 * (docs/development/build-profiles.md). {@link QolUnifiedClient} asks only for the names its build profile allows, so
 * in production neither is looked up.
 */
public interface AdditionalFeatures {
    /** Sample features of the development fixture mod; development environments only. */
    String DEVELOPMENT = "qol_unified:dev_features";
    /** The preview source set's features; preview builds and development environments. */
    String PREVIEW = "qol_unified:preview_features";

    List<Feature> features();
}
