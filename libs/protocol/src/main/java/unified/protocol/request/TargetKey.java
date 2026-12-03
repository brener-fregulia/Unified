package unified.protocol.request;

import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.Target;

/**
 * Everything a response must match before a client may apply it: the session (a new connection or server restart
 * gives a new id), the dimension, the target identity (position and block type, or entity network id, UUID and type)
 * and the client's own target generation. The client bumps the generation whenever it starts looking at a target or
 * observes a synced change of it (block state change, entity replaced), so even a response for the same coordinates
 * is rejected once the client has seen the target change.
 */
public record TargetKey(long sessionId, NamespacedId dimension, Target target, long generation) {
    public TargetKey {
        if (sessionId == 0 || dimension == null || target == null || generation < 0) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "target key");
        }
    }
}
