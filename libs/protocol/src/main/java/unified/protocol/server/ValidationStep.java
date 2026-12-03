package unified.protocol.server;

/**
 * The order in which a server answers a query (docs/specifications/unified-server-protocol-v1.md §4). The first
 * failing step decides the reply and no later step runs; in particular no provider data is read before steps 1–8
 * pass, and a matching revision is only compared after them. Steps 4–9 need the live world and are implemented by
 * the platform adapter through {@link TargetChecks}; this library only fixes their order.
 */
public enum ValidationStep {
    /** 1. A negotiated session exists, and each capability index was granted in it. */
    SESSION,
    /** 2. The frame decodes within the size limit. */
    FORMAT,
    /** 3. Per-player rate, global request budget and per-tick time budget. */
    RATE_LIMIT,
    /** 4. The query's dimension is the player's current level. */
    DIMENSION,
    /** 5. The target's chunk is loaded (checked without loading it). */
    LOADED,
    /** 6. The target is within the player's interaction reach. */
    REACH,
    /** 7. The target exists, is the expected type, and the capability describes that kind of target. */
    TARGET_TYPE,
    /** 8. Server policy and permission allow this capability for this player. */
    PERMISSION,
    /** 9. The provider reads the data on the server thread. */
    EXTRACTION,
    /** 10. The bounded reply is built. */
    RESPONSE
}
