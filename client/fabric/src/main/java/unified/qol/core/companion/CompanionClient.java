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
    /**
     * SC9.3: the Unified Server Settings module was opened on this connection, so the player asked to see the
     * companion; it then negotiates even with Target Info off. Cleared on disconnect.
     */
    private static boolean settingsWanted;
    private static java.util.function.Consumer<unified.protocol.message.Message.AdminResult> adminSink;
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
        installHooks();
    }

    private static void installHooks() {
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
        link = new CompanionLink(FABRIC, CLOCK, UNDERSTOOD, LISTENERS,
                () -> wanted.getAsBoolean() || settingsWanted || shulkerWanted.getAsBoolean(), LOGGER);
        link.shulkerSink(message -> {
            if (shulkerSink != null) {
                shulkerSink.accept(message);
            }
        });
        link.adminSink(result -> {
            if (adminSink != null) {
                adminSink.accept(result);
            }
        });
    }

    /**
     * SC9.3: the Unified Server Settings module needs the companion on this connection. Installs the channel receiver
     * if Target Info never did, and lets the handshake start (HELLO from the next tick, only once the server announced
     * the channel, as for Target Info). Until the next disconnect.
     */
    public static void wantForSettings() {
        settingsWanted = true;
        installHooks();
    }

    /** SA2: where Shulker Access answers go; one listener (the Shulker Access coordinator). */
    private static java.util.function.Consumer<unified.protocol.message.Message> shulkerSink;
    private static BooleanSupplier shulkerWanted = () -> false;

    /**
     * SA2: Shulker Access needs the companion while {@code wanted} holds (the feature is enabled). Installs the
     * receiver if no other consumer did; the handshake starts as for Target Info.
     */
    public static void wantForShulkerAccess(BooleanSupplier wanted) {
        shulkerWanted = wanted;
        installHooks();
    }

    public static void shulkerSink(java.util.function.Consumer<unified.protocol.message.Message> sink) {
        shulkerSink = sink;
    }

    /** SA2: whether this connection negotiated {@code unified:shulker_access}. */
    public static boolean shulkerAccess() {
        return link != null && link.session().map(s -> s.supports(unified.protocol.Capabilities.SHULKER_ACCESS)
                && (s.observations() || Minecraft.getInstance().hasSingleplayerServer()))
                .orElse(false);
    }

    /**
     * SA3.4: whether this connection negotiated single-item transfers ({@code unified:shulker_single_transfer},
     * Q-SA33-1) beside Shulker Access. Inventory Tabs never depends on it; only the gestures that need it do.
     */
    public static boolean shulkerSingleTransfers() {
        return shulkerAccess() && link.session().map(s -> s.supports(
                unified.protocol.Capabilities.SHULKER_SINGLE_TRANSFER)).orElse(false);
    }

    /** SA3.5: whether this connection negotiated hotbar and offhand swaps ({@code unified:shulker_player_swap}). */
    public static boolean shulkerPlayerSwaps() {
        return shulkerAccess() && link.session().map(s -> s.supports(
                unified.protocol.Capabilities.SHULKER_PLAYER_SWAP)).orElse(false);
    }

    /** SA3.5: whether this connection negotiated the atomic even split ({@code unified:shulker_spread}). */
    public static boolean shulkerSpreads() {
        return shulkerAccess() && link.session().map(s -> s.supports(
                unified.protocol.Capabilities.SHULKER_SPREAD)).orElse(false);
    }

    /**
     * Development only (SA3.4 and SA3.5 compatibility tests): the following connections negotiate as an older client:
     * {@code "sa3.4"} without swaps and the even split, {@code "sa3.3"} also without single-item transfers,
     * {@code "schema1"} reading only Shulker Access schema 1; {@code null} for this build.
     */
    public static void peerForDevelopment(String peer) {
        CompanionLink.peer = peer == null ? CompanionLink.Peer.CURRENT
                : peer.equals("schema1") ? CompanionLink.Peer.SCHEMA_1
                : peer.equals("sa3.4") ? CompanionLink.Peer.SA3_4 : CompanionLink.Peer.SA3_3;
    }

    /** SA2: sends one Shulker Access frame; false when it was not sent (no grant, no channel). */
    public static boolean shulker(unified.protocol.message.Message frame) {
        return link != null && link.shulker(frame);
    }

    /** SC9.3: where every admin result of the current connection goes; one listener (the Settings model). */
    public static void adminSink(java.util.function.Consumer<unified.protocol.message.Message.AdminResult> sink) {
        adminSink = sink;
    }

    /** What the Settings module shows about this connection's companion; client thread. */
    public record Status(boolean connected, boolean integrated, boolean announced, ClientHandshakeState handshake,
            int[] mismatch, boolean endedByServer, Optional<ClientSession> session) {
    }

    /** The handshake state as the Settings module sees it. */
    public enum ClientHandshakeState { NOT_STARTED, NEGOTIATING, READY, ABSENT }

    /** SC9.3: a snapshot of this connection's companion state. */
    public static Status status() {
        Minecraft mc = Minecraft.getInstance();
        boolean connected = mc.getConnection() != null;
        boolean integrated = connected && mc.hasSingleplayerServer();
        boolean announced = connected && installed && FABRIC.canSend();
        CompanionLink current = link;
        if (current == null) {
            return new Status(connected, integrated, announced, ClientHandshakeState.NOT_STARTED, null, false,
                    Optional.empty());
        }
        ClientHandshakeState state = switch (current.state()) {
            case IDLE -> ClientHandshakeState.NOT_STARTED;
            case AWAITING -> ClientHandshakeState.NEGOTIATING;
            case READY -> ClientHandshakeState.READY;
            case ABSENT -> ClientHandshakeState.ABSENT;
        };
        return new Status(connected, integrated, announced, state, current.mismatch(), current.endedByServer(),
                current.session());
    }

    /** SC9.3: sends one typed admin request on this connection; its id, or 0 when nothing was sent. */
    public static int admin(unified.protocol.admin.AdminOp op) {
        return link == null ? 0 : link.admin(op);
    }

    /** Disconnect or a new connection: nothing survives. */
    private static void end() {
        boolean hadSession = session().isPresent();
        if (link != null) {
            earlierHellos += link.hellosSent();
            earlierQueries += link.queriesSent();
        }
        link = null;
        settingsWanted = false;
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
