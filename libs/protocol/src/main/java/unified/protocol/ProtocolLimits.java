package unified.protocol;

/**
 * Fixed limits of protocol V1 (docs/specifications/unified-server-protocol-v1.md §6). Every bound is enforced by the
 * codec itself; the Minecraft transport caps are listed only to prove the protocol stays far below them.
 */
public final class ProtocolLimits {
    private ProtocolLimits() {
    }

    /** The single custom payload channel. Valid as a Fabric identifier and as a Paper plugin channel. */
    public static final String CHANNEL = "unified:companion";

    /** The wire protocol version this library speaks. Independent of every artifact version. */
    public static final int PROTOCOL_VERSION = 1;

    /** Largest client-to-server frame, in bytes. */
    public static final int MAX_SERVERBOUND_FRAME = 256;
    /** Largest server-to-client frame, in bytes. */
    public static final int MAX_CLIENTBOUND_FRAME = 4096;

    /** Minecraft 26.3 {@code ServerboundCustomPayloadPacket.MAX_PAYLOAD_SIZE} (verified in bytecode). */
    public static final int MINECRAFT_MAX_SERVERBOUND_PAYLOAD = 32_767;
    /** Minecraft 26.3 {@code ClientboundCustomPayloadPacket.MAX_PAYLOAD_SIZE}; Paper's {@code MAX_MESSAGE_SIZE}. */
    public static final int MINECRAFT_MAX_CLIENTBOUND_PAYLOAD = 1_048_576;

    /** Longest namespaced identifier ({@code namespace:path}), in bytes (ASCII only). */
    public static final int MAX_ID_BYTES = 64;
    /** Most capabilities a server may advertise. */
    public static final int MAX_CAPABILITIES = 32;
    /** Most capabilities one query may ask for, and most answers in one result. */
    public static final int MAX_QUERY_ITEMS = 8;
    /** Largest provider data block in one answer. Eight full answers still fit in one clientbound frame. */
    public static final int MAX_ANSWER_DATA = 448;

    /** Largest busy hint. */
    public static final int MAX_RETRY_AFTER_MILLIS = 60_000;

    /** Block coordinates accepted on the wire (world border and the packed block position range). */
    public static final int MAX_HORIZONTAL_COORDINATE = 30_000_000;
    public static final int MIN_Y = -2048;
    public static final int MAX_Y = 2047;

    /** Client handshake timeout: no WELCOME by then means no companion for this connection. */
    public static final long HANDSHAKE_TIMEOUT_MILLIS = 5_000;
    /** Client query timeout. */
    public static final long QUERY_TIMEOUT_MILLIS = 1_000;
    /** Most queries a client keeps pending; older ones are forgotten. */
    public static final int MAX_PENDING_REQUESTS = 8;
    /** Malformed frames a server tolerates per session before closing it (never a kick). */
    public static final int MAX_MALFORMED_FRAMES = 32;

    /** Approved starting targets (Q-SC10: integrated servers use the same values). */
    public static final int DEFAULT_REQUESTS_PER_SECOND = 4;
    public static final int DEFAULT_BURST = 8;
    public static final int DEFAULT_REQUESTS_PER_TICK = 64;
    public static final long DEFAULT_NANOS_PER_TICK = 500_000;
    /**
     * Shulker Access's own time budget per tick [Approved 2026-12-20, PO, SA4.1]: about two measured typical frames
     * (0.6 ms each), so two players' gestures can share a tick. An admission target, not a time limit: it is checked
     * before a frame starts and never interrupts one.
     */
    public static final long DEFAULT_SHULKER_ACCESS_NANOS_PER_TICK = 1_500_000;
}
