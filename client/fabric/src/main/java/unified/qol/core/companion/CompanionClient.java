package unified.qol.core.companion;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.protocol.MonotonicClock;
import unified.protocol.NamespacedId;
import unified.protocol.Revision;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Answer;
import unified.protocol.negotiation.ClientSession;
import unified.protocol.request.RequestTracker;
import unified.protocol.request.TargetKey;
import unified.protocol.wire.FrameCarrier;

/**
 * The client half of the optional server companion protocol (docs/specifications/unified-server-protocol-v1.md): the
 * Fabric adapter around one {@link CompanionLink} per connection. HELLO is sent only after the server announced
 * {@code unified:companion} (Fabric and Paper both announce plugin channels with {@code minecraft:register} in the
 * play phase) and only from a client tick, after Fabric has sent the client's own channel registration (SC8.1), so
 * servers without a companion are never contacted and every connection without one stays client-only. Client thread
 * only.
 */
public final class CompanionClient {
    /** What a capability's consumer hears back. Called on the client thread. */
    public interface Listener {
        /** A RESULT answer for a query this client made; {@code kind} tells whether it is for the current target. */
        void onAnswer(TargetKey key, RequestTracker.Match.Kind kind, Answer answer);

        /** No answer for {@code key} (busy, failure or timeout); do not ask again before {@code retryAfterMillis}. */
        void onNoAnswer(TargetKey key, long retryAfterMillis);

        /** The session ended (disconnect, server stop, BYE, NOT_NEGOTIATED): forget everything. */
        void onSessionEnd();
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    /** Capabilities this client implements, with the schema it reads. */
    private static final Map<NamespacedId, Integer> UNDERSTOOD = Map.of(TrialSpawnerCooldown.ID,
            TrialSpawnerCooldown.SCHEMA, ShulkerBoxSummary.ID, ShulkerBoxSummary.SCHEMA,
            unified.protocol.capability.EntityOwner.ID, unified.protocol.capability.EntityOwner.SCHEMA,
            unified.protocol.capability.BlockProgress.ID, unified.protocol.capability.BlockProgress.SCHEMA,
            unified.protocol.capability.EntityTimers.ID, unified.protocol.capability.EntityTimers.SCHEMA);
    private static final MonotonicClock CLOCK = MonotonicClock.system();

    private static final Map<NamespacedId, Listener> LISTENERS = new HashMap<>();
    /** Fabric's channel for this connection. */
    private static final CompanionLink.Transport FABRIC = new CompanionLink.Transport() {
        @Override
        public boolean canSend() {
            return ClientPlayNetworking.canSend(CompanionPayload.TYPE);
        }

        @Override
        public void send(byte[] frame) {
            ClientPlayNetworking.send(new CompanionPayload(frame));
        }
    };
    private static boolean installed;
    /** Whether a consumer currently wants the companion (Target Info enabled); no HELLO is sent otherwise. */
    private static BooleanSupplier wanted = () -> false;
    private static CompanionLink link;
    /** Development game tests only: frames sent on earlier connections of this client. */
    private static long earlierHellos;
    private static long earlierQueries;

    private CompanionClient() {
    }

    /** Called once from the client initializer: the channel must be known before any connection starts. */
    public static void registerPayloadTypes() {
        CompanionPayload.register(LOGGER);
    }

    /**
     * Installs the receiver and connection hooks, once, when a consumer (Target Info) is first enabled; until then QoL
     * does not even announce the channel. {@code wanted} is checked before every HELLO, so while the consumer is
     * disabled no session is started (one already open stays idle until the connection ends).
     */
    public static void install(BooleanSupplier wanted) {
        CompanionClient.wanted = wanted;
        if (installed) {
            return;
        }
        installed = true;
        // Registered while connected, Fabric announces the receiver to the server at once (before any HELLO below).
        ClientPlayNetworking.registerGlobalReceiver(CompanionPayload.TYPE, (payload, context) -> {
            if (payload instanceof FrameCarrier carrier && link != null) {
                link.receive(carrier.frame());
            }
        });
        // No HELLO here: Fabric sends the client's own channel registration right after the JOIN callbacks, and Paper
        // drops replies on a channel the client has not registered yet. The first client tick starts the handshake.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> join());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> end());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (link != null) {
                link.tick();
            }
        });
        if (Minecraft.getInstance().getConnection() != null) {
            join();
        }
    }

    public static void addListener(NamespacedId capability, Listener listener) {
        LISTENERS.put(capability, listener);
    }

    private static void join() {
        end();
        link = new CompanionLink(FABRIC, CLOCK, UNDERSTOOD, LISTENERS, () -> wanted.getAsBoolean(), LOGGER);
    }

    /** Disconnect or a new connection: nothing survives. */
    private static void end() {
        boolean hadSession = session().isPresent();
        if (link != null) {
            earlierHellos += link.hellosSent();
            earlierQueries += link.queriesSent();
        }
        link = null;
        if (hadSession || !LISTENERS.isEmpty()) {
            LISTENERS.values().forEach(Listener::onSessionEnd);
        }
    }

    /** The negotiated session of the current connection, if any. */
    public static Optional<ClientSession> session() {
        return link == null ? Optional.empty() : link.session();
    }

    /** Marks what the player is looking at now, so late answers for anything else are recognized as stale. */
    public static void observe(TargetKey key) {
        if (link != null) {
            link.observe(key);
        }
    }

    /**
     * Sends one query for one capability, within the server's announced rate. Returns false, and records nothing, when
     * there is no session, the capability was not negotiated, a BUSY wait is running, the client-side budget is spent
     * or the channel did not take the frame.
     */
    public static boolean query(TargetKey key, NamespacedId capability, Revision known) {
        return link != null && link.query(key, capability, known);
    }

    /** One QUERY frame for several capabilities of the same target (batching, TI-E1); same rules as above. */
    public static boolean query(TargetKey key, java.util.List<NamespacedId> capabilities,
            java.util.List<Revision> known) {
        return link != null && link.query(key, capabilities, known);
    }

    /** Development game tests only: QUERY frames this client has sent since start (Target Info data traffic). */
    public static long queriesSentForDevelopment() {
        return earlierQueries + (link == null ? 0 : link.queriesSent());
    }

    /** Development game tests only: HELLO frames this client has sent since start (control traffic). */
    public static long hellosSentForDevelopment() {
        return earlierHellos + (link == null ? 0 : link.hellosSent());
    }

    /** Development game tests only: requests waiting for an answer on this connection. */
    /** SC9.2, development game tests only (no GUI before SC9.3): sends one admin request; 0 when none was sent. */
    public static int adminForDevelopment(unified.protocol.admin.AdminOp op) {
        return link == null ? 0 : link.admin(op);
    }

    /** SC9.2, development only: the last admin results on this connection. */
    public static java.util.List<unified.protocol.message.Message.AdminResult> adminResultsForDevelopment() {
        return link == null ? java.util.List.of() : link.adminResults();
    }

    /** SC9.2, development only: OFFER_CHANGED renegotiations on this connection. */
    public static long offerChangesForDevelopment() {
        return link == null ? 0 : link.offerChanges();
    }

    public static int pendingForDevelopment() {
        return link == null ? 0 : link.pendingCount();
    }
}
