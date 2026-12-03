package unified.protocol.message;

import java.util.Arrays;
import unified.protocol.ProtocolException;
import unified.protocol.ProtocolLimits;
import unified.protocol.Revision;

/**
 * One capability's outcome in a RESULT. Only {@link Status#OK} carries data (at most
 * {@link ProtocolLimits#MAX_ANSWER_DATA} bytes, laid out by the provider's schema) and an optional revision.
 */
public record Answer(int grantIndex, Status status, Revision revision, byte[] data) {
    private static final byte[] EMPTY = new byte[0];

    public Answer {
        if (grantIndex < 0 || grantIndex >= ProtocolLimits.MAX_CAPABILITIES || status == null || revision == null
                || data == null) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "answer");
        }
        if (data.length > ProtocolLimits.MAX_ANSWER_DATA) {
            throw new ProtocolException(ProtocolException.Reason.BAD_LENGTH, "answer data " + data.length);
        }
        if (status != Status.OK && (data.length != 0 || revision.present())) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, status + " carries no data");
        }
        data = data.clone();
    }

    public static Answer ok(int grantIndex, Revision revision, byte[] data) {
        return new Answer(grantIndex, Status.OK, revision, data);
    }

    public static Answer of(int grantIndex, Status status) {
        return new Answer(grantIndex, status, Revision.NONE, EMPTY);
    }

    @Override
    public byte[] data() {
        return data.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Answer a && a.grantIndex == grantIndex && a.status == status
                && a.revision.equals(revision) && Arrays.equals(a.data, data);
    }

    @Override
    public int hashCode() {
        return ((grantIndex * 31 + status.hashCode()) * 31 + revision.hashCode()) * 31 + Arrays.hashCode(data);
    }

    @Override
    public String toString() {
        return "Answer[" + grantIndex + ", " + status + ", " + revision + ", " + data.length + " bytes]";
    }
}
