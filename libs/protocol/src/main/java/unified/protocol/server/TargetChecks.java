package unified.protocol.server;

import unified.protocol.NamespacedId;
import unified.protocol.Target;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Grant;

/**
 * The live-world checks a platform adapter (Fabric or Paper) implements for one player's query, on the server thread.
 * Nothing here is implemented by this library: schema validation alone never authorizes anything.
 */
public interface TargetChecks {
    /** Step 4. */
    boolean inPlayerDimension(NamespacedId dimension);

    /** Step 5. Must not load a chunk. */
    boolean isLoaded(Target target);

    /** Step 6. */
    boolean withinReach(Target target);

    /** Step 7: the target exists as the expected block or entity (UUID and type match) and suits the capability. */
    boolean typeMatches(Target target, Grant capability);

    /** Step 8. */
    boolean permitted(Grant capability);

    /** Step 9: the provider's data, or {@code null} when it has none for this target. */
    Extracted extract(Target target, Grant capability, CapabilityQuery query);
}
