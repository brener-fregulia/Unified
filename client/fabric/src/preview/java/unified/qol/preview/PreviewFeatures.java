package unified.qol.preview;

import java.util.List;
import unified.qol.AdditionalFeatures;
import unified.qol.core.Feature;

/**
 * The features approved for preview builds but not for production (docs/development/build-profiles.md); none today.
 * Everything in this source set is absent from the production JAR.
 */
public final class PreviewFeatures implements AdditionalFeatures {
    @Override
    public List<Feature> features() {
        return List.of();
    }
}
