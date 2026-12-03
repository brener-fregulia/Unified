package unified.protocol.message;

import unified.protocol.NamespacedId;
import unified.protocol.ProtocolException;
import unified.protocol.TargetKind;

/**
 * One capability a server offers: its id, the data schema it answers and the target kind it describes. Queries and
 * results refer to it by its position in the WELCOME's list, which keeps client frames small.
 */
public record Grant(NamespacedId id, int schema, TargetKind kind) {
    public Grant {
        if (id == null || kind == null || schema < 1) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "grant");
        }
    }
}
