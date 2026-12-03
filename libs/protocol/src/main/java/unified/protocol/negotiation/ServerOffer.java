package unified.protocol.negotiation;

import java.util.List;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolLimits;
import unified.protocol.message.Grant;
import unified.protocol.message.ServerLimits;

/**
 * What a server adapter is willing to negotiate: its protocol range and the capabilities its policy enables. A server
 * may enable any subset; disabled capabilities are simply absent and never advertised.
 */
public record ServerOffer(int minProtocol, int maxProtocol, List<Grant> enabled, ServerLimits limits) {
    public ServerOffer {
        if (minProtocol < 1 || maxProtocol < minProtocol || enabled == null || limits == null
                || enabled.size() > ProtocolLimits.MAX_CAPABILITIES) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "server offer");
        }
        enabled = List.copyOf(enabled);
    }
}
