package unified.protocol.server;

import unified.protocol.ProtocolException;
import unified.protocol.Revision;

/** A provider's answer: its data block (provider schema) and an optional revision. */
public record Extracted(Revision revision, byte[] data) {
    public Extracted {
        if (revision == null || data == null) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "extracted");
        }
    }
}
