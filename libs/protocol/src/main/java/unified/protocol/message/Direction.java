package unified.protocol.message;

import unified.protocol.ProtocolLimits;

/** Who sends a frame. Each direction has its own frame size limit. */
public enum Direction {
    SERVERBOUND(ProtocolLimits.MAX_SERVERBOUND_FRAME),
    CLIENTBOUND(ProtocolLimits.MAX_CLIENTBOUND_FRAME);

    private final int maxFrameBytes;

    Direction(int maxFrameBytes) {
        this.maxFrameBytes = maxFrameBytes;
    }

    public int maxFrameBytes() {
        return maxFrameBytes;
    }
}
