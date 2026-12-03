package unified.protocol.message;

import unified.protocol.ProtocolException;
import unified.protocol.ProtocolLimits;
import unified.protocol.Revision;

/**
 * One capability asked in a QUERY: the index of its grant in this session's WELCOME and the revision the client has
 * cached, if any.
 */
public record CapabilityQuery(int grantIndex, Revision known) {
    public CapabilityQuery {
        if (grantIndex < 0 || grantIndex >= ProtocolLimits.MAX_CAPABILITIES || known == null) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "capability query");
        }
    }
}
