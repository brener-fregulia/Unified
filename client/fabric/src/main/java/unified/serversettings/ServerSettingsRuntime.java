package unified.serversettings;

import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.jspecify.annotations.Nullable;
import unified.protocol.MonotonicClock;
import unified.protocol.NamespacedId;
import unified.protocol.admin.AdminOp;
import unified.protocol.negotiation.ClientSession;
import unified.qol.core.companion.CompanionClient;

/**
 * Connects the {@link ServerAdminModel} to this client's companion link (SC9.3): a channel that reads
 * {@link CompanionClient#status()} and sends through {@link CompanionClient#admin}, the admin result sink, and one
 * client-tick hook installed on first use. The model ticks only while the module is open or a write is still waiting
 * for its answer; otherwise the hook returns at once. Client thread only.
 */
public final class ServerSettingsRuntime {
    private static @Nullable ServerAdminModel model;
    private static @Nullable Runnable listener;
    private static boolean hooked;

    private ServerSettingsRuntime() {
    }

    static ServerAdminModel model() {
        ServerAdminModel current = model;
        if (current == null) {
            current = new ServerAdminModel(CHANNEL, MonotonicClock.system(), ServerSettingsRuntime::changed);
            model = current;
        }
        return current;
    }

    /** The workspace attached: changes rebuild its screen. */
    static void attach(Runnable onChange) {
        listener = onChange;
    }

    /** The workspace screen is open: make sure the companion is negotiated and results reach the model. */
    static void open() {
        ServerAdminModel current = model();
        CompanionClient.wantForSettings();
        CompanionClient.adminSink(current::onResult);
        if (!hooked) {
            hooked = true;
            ClientTickEvents.END_CLIENT_TICK.register(mc -> {
                ServerAdminModel m = model;
                if (m != null && (listener != null || m.busy())) {
                    m.tick();
                }
            });
        }
        current.tick();
        current.refresh();
    }

    static void detach() {
        listener = null;
    }

    private static void changed() {
        Runnable current = listener;
        if (current != null) {
            current.run();
        }
    }

    /** This client's companion link as the model sees it. */
    static final ServerAdminModel.Channel CHANNEL = new ServerAdminModel.Channel() {
        @Override
        public ServerAdminModel.Link link() {
            return ServerSettingsRuntime.link(CompanionClient.status());
        }

        @Override
        public int send(AdminOp op) {
            return CompanionClient.admin(op);
        }
    };

    /** Maps the companion status to the module's states (§7.2, D§5.2). */
    public static ServerAdminModel.Link link(CompanionClient.Status status) {
        if (!status.connected()) {
            return ServerAdminModel.Link.of(ServerAdminModel.State.NO_WORLD);
        }
        if (status.session().isPresent()) {
            ClientSession session = status.session().get();
            List<NamespacedId> grants = session.capabilities();
            return new ServerAdminModel.Link(ServerAdminModel.State.READY, status.integrated(), session.sessionId(),
                    session.protocol(), grants, session.limits(), 0, 0);
        }
        ServerAdminModel.State state;
        int[] mismatch = status.mismatch();
        if (mismatch != null) {
            return new ServerAdminModel.Link(ServerAdminModel.State.MISMATCH, status.integrated(), 0, 0, List.of(),
                    null, mismatch[0], mismatch[1]);
        } else if (status.endedByServer()) {
            state = ServerAdminModel.State.ENDED;
        } else if (status.handshake() == CompanionClient.ClientHandshakeState.ABSENT) {
            state = ServerAdminModel.State.NO_ANSWER;
        } else if (status.handshake() == CompanionClient.ClientHandshakeState.NEGOTIATING || status.announced()) {
            state = ServerAdminModel.State.NEGOTIATING;
        } else {
            state = ServerAdminModel.State.NO_COMPANION;
        }
        return new ServerAdminModel.Link(state, status.integrated(), 0, 0, List.of(), null, 0, 0);
    }
}
