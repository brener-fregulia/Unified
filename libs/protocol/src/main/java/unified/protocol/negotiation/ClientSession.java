package unified.protocol.negotiation;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import unified.protocol.NamespacedId;
import unified.protocol.message.Grant;
import unified.protocol.message.Message.Welcome;
import unified.protocol.message.ServerLimits;

/**
 * The client's view of a negotiated session: the capabilities that the server advertised <em>and</em> the client
 * understands with the same schema. Unknown capabilities and other schemas are ignored. Whether the client actually
 * uses a usable capability is the client's choice (its feature settings); the session does not decide that.
 */
public final class ClientSession {
    private final boolean observations;
    private final long sessionId;
    private final int protocol;
    private final ServerLimits limits;
    private final Map<NamespacedId, Integer> usable;

    private ClientSession(long sessionId, int protocol, ServerLimits limits, Map<NamespacedId, Integer> usable, boolean observations) {
        this.observations = observations;
        this.sessionId = sessionId;
        this.protocol = protocol;
        this.limits = limits;
        this.usable = usable;
    }

    /**
     * @param understood the capabilities this client implements, with the schema it reads
     */
    static ClientSession from(Welcome welcome, Map<NamespacedId, Integer> understood) {
        Map<NamespacedId, Integer> usable = new HashMap<>();
        boolean observations = false;
        for (int i = 0; i < welcome.grants().size(); i++) {
            Grant grant = welcome.grants().get(i);
            Integer schema = understood.get(grant.id());
            if (grant.equals(Extensions.OBSERVATION) && Integer.valueOf(Extensions.OBSERVATION_SCHEMA).equals(schema)) {
                observations = true;
                usable.put(grant.id(), i);
            } else if (grant.equals(Extensions.SHULKER_ACCESS) && Integer.valueOf(Extensions.OBSERVATION_SCHEMA).equals(schema)
                    || schema != null && schema == grant.schema()) {
                usable.put(grant.id(), i);
            }
        }
        return new ClientSession(welcome.sessionId(), welcome.protocol(), welcome.limits(),
                Collections.unmodifiableMap(usable), observations);
    }

    public boolean observations() {
        return observations;
    }

    public long sessionId() {
        return sessionId;
    }

    public int protocol() {
        return protocol;
    }

    public ServerLimits limits() {
        return limits;
    }

    /** The grant index to put in a query, or empty when the capability is not usable in this session. */
    public OptionalInt grantIndex(NamespacedId capability) {
        Integer index = usable.get(capability);
        return index == null ? OptionalInt.empty() : OptionalInt.of(index);
    }

    public boolean supports(NamespacedId capability) {
        return usable.containsKey(capability);
    }

    /** The usable capabilities of this session (granted and understood), in grant order (SC9.3 Overview). */
    public java.util.List<NamespacedId> capabilities() {
        return usable.entrySet().stream().sorted(Map.Entry.comparingByValue()).map(Map.Entry::getKey).toList();
    }

    /** The capability for a grant index of this session, or {@code null}. */
    public NamespacedId capability(int grantIndex) {
        for (Map.Entry<NamespacedId, Integer> entry : usable.entrySet()) {
            if (entry.getValue() == grantIndex) {
                return entry.getKey();
            }
        }
        return null;
    }
}
