package unified.qol.core;

import java.util.Objects;

/** An installed mod can affect the default switch (M0) or only a specific decoration (CH2). */
public record ConflictDescriptor(String modId, String reasonKey, boolean decorationOnly) {
    public ConflictDescriptor(String modId, String reasonKey) {
        this(modId, reasonKey, false);
    }

    public ConflictDescriptor {
        if (modId == null || modId.isBlank()) {
            throw new IllegalArgumentException("Conflict mod id must not be blank");
        }
        Objects.requireNonNull(reasonKey, "reasonKey");
    }
}
