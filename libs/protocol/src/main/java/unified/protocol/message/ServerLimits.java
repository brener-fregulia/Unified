package unified.protocol.message;

import unified.protocol.ProtocolException;
import unified.protocol.ProtocolLimits;

/** The per-player request budget a server announces, so a well-behaved client never needs to be refused. */
public record ServerLimits(int requestsPerSecond, int burst, int maxQueryItems) {
    public ServerLimits {
        if (requestsPerSecond < 1 || requestsPerSecond > 20 || burst < 1 || burst > 64
                || maxQueryItems < 1 || maxQueryItems > ProtocolLimits.MAX_QUERY_ITEMS) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "limits");
        }
    }

    public static ServerLimits defaults() {
        return new ServerLimits(ProtocolLimits.DEFAULT_REQUESTS_PER_SECOND, ProtocolLimits.DEFAULT_BURST,
                ProtocolLimits.MAX_QUERY_ITEMS);
    }
}
