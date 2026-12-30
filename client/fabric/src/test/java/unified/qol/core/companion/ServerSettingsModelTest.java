package unified.qol.core.companion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;
import unified.protocol.Capabilities;
import unified.protocol.MonotonicClock;
import unified.protocol.NamespacedId;
import unified.protocol.admin.AdminOp;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.capability.EntityTimers;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.server.AdminDesk;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.TargetChecks;
import unified.serversettings.ServerAdminModel;
import unified.serversettings.ServerAdminModel.Access;
import unified.serversettings.ServerAdminModel.Outcome;
import unified.serversettings.ServerAdminModel.State;
import unified.serversettings.ServerSettingsRuntime;

/**
 * The Unified Server Settings model (SC9.3, administration specification §7) end to end without Minecraft: the real
 * client link ({@link CompanionLink}) talks to the real server endpoint, {@code AdminDesk} and {@code LiveConfig} over
 * encoded frames, delivered one tick later as on a network. Covers the brief's acceptance list: connection states and
 * older peers, guest / read-only / administrator views, boolean and numeric edits, invalid input, concurrent revision
 * conflicts, partial success, BUSY / DENIED / FAILED, permission revocation, reload, disconnect, disabling the
 * companion remotely, sensitive entries, and live capability and limit changes.
 */
class ServerSettingsModelTest {
    @TempDir
    Path dir;

    static final class Clock implements MonotonicClock {
        long nanos = 1_000_000_000L;

        @Override
        public long nanos() {
            return nanos;
        }

        void advanceMillis(long millis) {
            nanos += millis * 1_000_000L;
        }
    }

    static final class Player {
        final UUID id = UUID.randomUUID();
        boolean read;
        boolean change;

        Player(boolean read, boolean change) {
            this.read = read;
            this.change = change;
        }
    }

    private final Clock clock = new Clock();
    private final List<String> audit = new ArrayList<>();
    private final ArrayDeque<byte[]> toClient = new ArrayDeque<>();
    private final ArrayDeque<byte[]> toServer = new ArrayDeque<>();
    private CompanionEndpoint<Player> endpoint;
    private LiveConfig live;
    private Player player;
    private CompanionLink link;
    private ServerAdminModel model;
    private boolean connected = true;
    private boolean failWrites;
    private boolean dropResults;
    private boolean stopped;
    private final List<byte[]> dropped = new ArrayList<>();
    private long tick;
    private int adminRequests;
    private final List<String> results = new ArrayList<>();
    private final List<String> frames = new ArrayList<>();

    private final CompanionEndpoint.Platform<Player> platform = new CompanionEndpoint.Platform<>() {
        @Override
        public UUID id(Player p) {
            return p.id;
        }

        @Override
        public String name(Player p) {
            return "Admin";
        }

        @Override
        public TargetChecks checks(Player p) {
            throw new UnsupportedOperationException("no queries in these tests");
        }

        @Override
        public void send(Player p, byte[] frame) {
            if (dropResults && Codec.decode(frame, Direction.CLIENTBOUND) instanceof Message.AdminResult) {
                dropped.add(frame);
                return;
            }
            toClient.add(frame);
            frames.add(Codec.decode(frame, Direction.CLIENTBOUND).getClass().getSimpleName());
        }

        @Override
        public Player online(UUID id) {
            return player != null && player.id.equals(id) ? player : null;
        }
    };

    private final AdminDesk.Backend<Player> backend = new AdminDesk.Backend<>() {
        @Override
        public AdminPayload.Info info() {
            return new AdminPayload.Info("26.3.0-test", NamespacedId.of("unified", "fabric"), "26.3", 1, 1);
        }

        @Override
        public boolean mayRead(Player p) {
            return p.read;
        }

        @Override
        public boolean mayChange(Player p) {
            return p.change;
        }

        @Override
        public LiveConfig live() {
            return live;
        }

        @Override
        public List<AdminPayload.Check> checks() {
            return List.of(new AdminPayload.Check(NamespacedId.of("unified", "configuration"), 0),
                    new AdminPayload.Check(NamespacedId.of("unified", "shulker_summary"), 1));
        }
    };

    private static Object parse(String text) {
        return new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LAZILY_PARSED_NUMBER).create()
                .fromJson(text, Object.class);
    }

    @BeforeEach
    void setUp() throws IOException {
        Path file = dir.resolve("unified-server.json");
        Files.writeString(file, "{\"enabled\": true, \"limits\": {\"burst\": 8}}\n");
        CompanionConfig.Loaded loaded = CompanionConfig.loadReport(file, ServerSettingsModelTest::parse);
        endpoint = new CompanionEndpoint<>(loaded.config(), clock, new RateLimitedLog(new RateLimitedLog.Sink() {
            @Override
            public void warn(String line) {
            }

            @Override
            public void info(String line) {
            }
        }, false, clock), platform);
        ConfigFile.Io io = new ConfigFile.Io() {
            @Override
            public String read(Path f) throws IOException {
                return ConfigFile.FILES.read(f);
            }

            @Override
            public void writeSynced(Path f, String text) throws IOException {
                ConfigFile.FILES.writeSynced(f, text);
            }

            @Override
            public void copy(Path from, Path to) throws IOException {
                ConfigFile.FILES.copy(from, to);
            }

            @Override
            public void move(Path from, Path to) throws IOException {
                if (failWrites) {
                    throw new IOException("injected");
                }
                ConfigFile.FILES.move(from, to);
            }

            @Override
            public void deleteIfExists(Path f) throws IOException {
                ConfigFile.FILES.deleteIfExists(f);
            }

            @Override
            public boolean exists(Path f) {
                return ConfigFile.FILES.exists(f);
            }
        };
        live = new LiveConfig(loaded, new ConfigFile(file, ServerSettingsModelTest::parse, io), (previous, next) -> {
            if (previous.enabled() && !next.enabled()) {
                // As UnifiedServerFabric.apply does: BYE to every session, then the channel is withdrawn.
                endpoint.byeAll(platform::online);
                stopped = true;
            } else {
                endpoint.reconfigure(next);
            }
        }, new LiveConfig.Log() {
            @Override
            public void info(String line) {
                audit.add(line);
            }

            @Override
            public void warn(String line) {
                audit.add(line);
            }
        });
        endpoint.attachAdmin(backend);
    }

    /** A client for {@code p}: its link, and the model reading it. */
    private void join(Player p) {
        player = p;
        toClient.clear();
        toServer.clear();
        CompanionLink.Transport transport = new CompanionLink.Transport() {
            @Override
            public boolean canSend() {
                return connected;
            }

            @Override
            public void send(byte[] frame) {
                if (Codec.decode(frame, Direction.SERVERBOUND) instanceof Message.AdminRequest) {
                    adminRequests++;
                }
                toServer.add(frame);
            }
        };
        BooleanSupplier wanted = () -> true;
        link = new CompanionLink(transport, clock, Map.of(TrialSpawnerCooldown.ID, TrialSpawnerCooldown.SCHEMA,
                ShulkerBoxSummary.ID, ShulkerBoxSummary.SCHEMA, EntityTimers.ID, EntityTimers.SCHEMA),
                new HashMap<>(), wanted, NOPLogger.NOP_LOGGER);
        model = new ServerAdminModel(new ServerAdminModel.Channel() {
            @Override
            public ServerAdminModel.Link link() {
                return ServerSettingsRuntime.link(new CompanionClient.Status(connected, false, connected,
                        switch (link.state()) {
                            case IDLE -> CompanionClient.ClientHandshakeState.NOT_STARTED;
                            case AWAITING -> CompanionClient.ClientHandshakeState.NEGOTIATING;
                            case READY -> CompanionClient.ClientHandshakeState.READY;
                            case ABSENT -> CompanionClient.ClientHandshakeState.ABSENT;
                        }, link.mismatch(), link.endedByServer(), link.session()));
            }

            @Override
            public int send(AdminOp op) {
                return link.admin(op);
            }
        }, clock, () -> { });
        link.adminSink(r -> {
            results.add(r.op() + ":" + r.status());
            model.onResult(r);
        });
        run(30);
    }

    /** {@code ticks} client and server ticks of 50 ms; frames cross one way per tick. */
    private void run(int ticks) {
        for (int i = 0; i < ticks; i++) {
            tick++;
            clock.advanceMillis(50);
            link.tick();
            model.tick();
            List<byte[]> up = new ArrayList<>(toServer);
            toServer.clear();
            if (connected && !stopped) {
                for (byte[] frame : up) {
                    endpoint.receive(player, frame, tick);
                }
            }
            endpoint.tick();
            List<byte[]> down = new ArrayList<>(toClient);
            toClient.clear();
            for (byte[] frame : down) {
                link.receive(frame);
            }
        }
    }

    private void runUntil(BooleanSupplier done, int max) {
        for (int i = 0; i < max && !done.getAsBoolean(); i++) {
            run(1);
        }
        assertTrue(done.getAsBoolean(), () -> "condition not reached: " + model.debugState() + " results=" + results);
    }

    private void loaded() {
        runUntil(() -> !model.loading() && model.access() != Access.UNKNOWN, 200);
    }

    // ---- Views ----

    @Test
    void aGuestSeesVersionInformationOnly() {
        join(new Player(false, false));
        loaded();
        assertEquals(State.READY, model.link().state());
        assertEquals(Access.GUEST, model.access());
        assertEquals("26.3.0-test", model.info().productVersion(), "version information is public (Q-SC23)");
        assertEquals(0, model.revision());
        assertTrue(model.entries().isEmpty());
        assertNull(model.checks(), "no diagnostics for a guest");
        assertNull(model.counters());
    }

    @Test
    void aReaderSeesValuesReadOnlyWithDiagnostics() {
        join(new Player(true, false));
        loaded();
        runUntil(() -> model.counters() != null, 100);
        assertEquals(Access.READ, model.access());
        assertEquals(15, model.entries().size()); // UPD2 added updates.check
        assertFalse(model.editable("limits.burst"), "read-only without the config permission");
        assertTrue(model.revision() > 0);
        assertEquals(2, model.checks().size());
        assertTrue(model.counters().stream().anyMatch(c -> c.id().equals(NamespacedId.of("unified", "sessions"))));
        model.edit("limits.burst", new AdminValue.Int(9));
        assertTrue(model.drafts().isEmpty(), "a read-only entry takes no draft");
    }

    @Test
    void theWriteOnlyPermissionGivesAGuestView() {
        // SC9.2-D6 correction: admin.config alone grants nothing.
        join(new Player(false, true));
        loaded();
        assertEquals(Access.GUEST, model.access());
        assertTrue(model.entries().isEmpty());
    }

    @Test
    void sensitiveEntriesAreFlaggedForTheClientsOwnWarning() {
        join(new Player(true, true));
        loaded();
        assertTrue(model.entry("providers.shulker_summary").has(AdminPayload.SENSITIVE));
        assertFalse(model.entry("limits.burst").has(AdminPayload.SENSITIVE));
    }

    // ---- Edits ----

    @Test
    void booleanAndNumericEditsAreAppliedOneByOneAcrossRenegotiation() {
        join(new Player(true, true));
        loaded();
        long revision = model.revision();
        long session = model.link().sessionId();
        model.edit("providers.entity_timers", new AdminValue.Bool(false));
        model.editText("limits.burst", "12");
        assertEquals(2, model.drafts().size());
        assertTrue(model.canApply());
        model.apply();
        runUntil(() -> model.report() != null, 400);
        assertEquals(Outcome.SAVED, model.report().outcome(), model.report().toString());
        assertEquals(List.of("providers.entity_timers", "limits.burst"), model.report().saved(),
                "schema order, one SET each");
        assertFalse(live.config().entityTimers());
        assertEquals(12, live.config().burst());
        assertEquals(revision + 2, live.revision());
        assertEquals(2, audit.stream().filter(l -> l.endsWith("via protocol")).count(), audit.toString());
        assertTrue(model.drafts().isEmpty());
        // Both changes renegotiated (provider and advertised limit, SC9.2-D12): a new session with the new offer.
        runUntil(() -> model.link().state() == State.READY && model.link().limits() != null
                && model.link().limits().burst() == 12, 200);
        assertNotEquals(session, model.link().sessionId());
        assertFalse(model.link().grants().contains(Capabilities.ENTITY_TIMERS), "provider off: not granted");
        loaded();
        assertEquals(live.revision(), model.revision(), "refreshed after the writes");
    }

    @Test
    void invalidInputIsNeverSubmitted() {
        join(new Player(true, true));
        loaded();
        int before = adminRequests;
        for (String text : List.of("abc", "100000", "-1", "1e3", "4.5", "", " 8 x")) {
            model.editText("limits.burst", text);
            assertTrue(model.invalidText().containsKey("limits.burst"), text);
            assertFalse(model.canApply());
            model.apply();
        }
        run(40);
        assertEquals(before, adminRequests, "nothing sent for invalid input");
        model.editText("limits.burst", "8");
        assertTrue(model.invalidText().isEmpty() && model.drafts().isEmpty(), "the server's own value is no change");
        model.edit("limits.burst", new AdminValue.Bool(true));
        assertTrue(model.drafts().isEmpty(), "a value of the wrong type is ignored");
    }

    @Test
    void undoDiscardsOnlyUnsavedEdits() {
        join(new Player(true, true));
        loaded();
        model.editText("limits.burst", "12");
        model.apply();
        runUntil(() -> model.report() != null, 200);
        model.edit("diagnostics.log_rejections", new AdminValue.Bool(true));
        model.editText("limits.max_tick_micros", "x");
        model.discard();
        assertTrue(model.drafts().isEmpty() && model.invalidText().isEmpty());
        assertEquals(12, live.config().burst(), "a confirmed change is never reverted");
    }

    @Test
    void aConcurrentChangeIsAConflictAndKeepsTheDrafts() {
        join(new Player(true, true));
        loaded();
        model.editText("limits.burst", "12");
        model.edit("diagnostics.log_rejections", new AdminValue.Bool(true));
        live.set(LiveConfig.Actor.console(), "limits.requests_per_tick", "40"); // another administrator
        model.apply();
        runUntil(() -> model.report() != null, 200);
        assertEquals(Outcome.NOT_SAVED, model.report().outcome());
        assertEquals(AdminStatus.CONFLICT, model.report().status());
        assertEquals(List.of("diagnostics.log_rejections"), model.report().unsent());
        assertEquals(2, model.drafts().size(), "nothing lost");
        assertEquals(8, live.config().burst());
        loaded();
        assertEquals(live.revision(), model.revision(), "refreshed to the current revision");
        assertTrue(model.retryable());
        model.apply();
        runUntil(() -> model.report() != null && !model.busy(), 300);
        assertEquals(Outcome.SAVED, model.report().outcome(), model.report().toString());
        assertEquals(12, live.config().burst());
        assertTrue(live.config().logRejections());
    }

    @Test
    void aConflictAfterTheFirstWriteIsAPartialSuccess() {
        join(new Player(true, true));
        loaded();
        model.editText("limits.burst", "12");
        model.editText("limits.max_tick_micros", "700");
        model.apply();
        runUntil(() -> live.config().burst() == 12, 200);
        live.set(LiveConfig.Actor.console(), "limits.requests_per_tick", "40");
        runUntil(() -> model.report() != null, 300);
        ServerAdminModel.Report report = model.report();
        assertEquals(Outcome.PARTIAL, report.outcome());
        assertEquals(List.of("limits.burst"), report.saved());
        assertEquals("limits.max_tick_micros", report.failedKey());
        assertEquals(AdminStatus.CONFLICT, report.status());
        assertEquals(Map.of("limits.max_tick_micros", new AdminValue.Int(700)), model.drafts(), "only the unsaved one");
        assertEquals(500, live.config().maxTickMicros());
    }

    @Test
    void aFailedWriteChangesNothingAndCanBeRetried() {
        join(new Player(true, true));
        loaded();
        failWrites = true;
        model.editText("limits.burst", "12");
        model.apply();
        runUntil(() -> model.report() != null, 200);
        assertEquals(Outcome.NOT_SAVED, model.report().outcome());
        assertEquals(AdminStatus.FAILED, model.report().status());
        assertEquals(8, live.config().burst());
        assertTrue(model.retryable());
        failWrites = false;
        model.apply();
        runUntil(() -> model.report() != null && model.report().outcome() == Outcome.SAVED, 300);
        assertEquals(12, live.config().burst());
    }

    @Test
    void aRevokedPermissionIsDeniedAndTheViewFollows() {
        Player p = new Player(true, true);
        join(p);
        loaded();
        model.editText("limits.burst", "12");
        p.change = false;
        model.apply();
        runUntil(() -> model.report() != null, 200);
        assertEquals(AdminStatus.DENIED, model.report().status());
        assertEquals(8, live.config().burst());
        runUntil(() -> !model.loading() && model.access() == Access.READ, 200);
        assertFalse(model.canApply(), "no longer writable");
        assertEquals(1, model.drafts().size(), "kept until Undo");
        p.read = false;
        model.refresh();
        runUntil(() -> !model.loading() && model.access() == Access.GUEST, 200);
        assertTrue(model.entries().isEmpty(), "values hidden after read revocation");
    }

    @Test
    void reloadIsRevisionChecked() throws IOException {
        join(new Player(true, true));
        loaded();
        long revision = model.revision();
        Files.writeString(dir.resolve("unified-server.json"), "{\"enabled\": true, \"limits\": {\"burst\": 20}}\n");
        model.reload();
        runUntil(() -> model.report() != null, 200);
        assertTrue(model.report().reload());
        assertEquals(Outcome.SAVED, model.report().outcome());
        assertEquals(20, live.config().burst());
        assertEquals(revision + 1, model.revision());
    }

    /** Spends the session's admin bucket from another path, so that the server answers the next request with BUSY. */
    private void spendAdminBucket() {
        for (int i = 0; i < 6; i++) {
            link.admin(new AdminOp.Info());
        }
    }

    @Test
    void aBusyServerIsAskedOnceMoreByItself() {
        join(new Player(true, true));
        loaded();
        spendAdminBucket();
        model.editText("limits.burst", "12");
        model.apply();
        runUntil(() -> model.report() != null, 300);
        assertTrue(results.stream().anyMatch(r -> r.contains("BUSY")), "refused first: " + results);
        assertEquals(Outcome.SAVED, model.report().outcome(), model.report().toString());
        assertEquals(12, live.config().burst());
    }

    @Test
    void aServerThatStaysBusyIsReportedAndRetryable() {
        join(new Player(true, true));
        loaded();
        model.editText("limits.burst", "12");
        model.apply();
        runUntil(() -> {
            spendAdminBucket();
            return model.report() != null;
        }, 300);
        assertEquals(AdminStatus.BUSY, model.report().status(), model.report().toString());
        assertEquals(Outcome.NOT_SAVED, model.report().outcome());
        assertEquals(Set.of("limits.burst"), model.drafts().keySet(), "the edit is kept");
        assertTrue(model.retryable());
        clock.advanceMillis(2_000);
        model.apply();
        runUntil(() -> model.report() != null && model.report().outcome() == Outcome.SAVED, 300);
    }

    @Test
    void aReloadRefusedAsBusyIsAskedOnceMore() {
        join(new Player(true, true));
        loaded();
        spendAdminBucket();
        model.reload();
        runUntil(() -> model.report() != null, 300);
        assertTrue(results.stream().anyMatch(r -> r.contains("BUSY")), "refused first: " + results);
        assertEquals(Outcome.SAVED, model.report().outcome(), model.report().toString());
    }

    // ---- Connection changes ----

    @Test
    void aWriteWithoutAnswerIsUnknownAndALateAnswerIsEvidence() {
        join(new Player(true, true));
        loaded();
        dropResults = true;
        model.editText("limits.burst", "12");
        model.apply();
        runUntil(() -> model.report() != null, 400);
        assertEquals(Outcome.UNKNOWN, model.report().outcome(), "never presented as a success");
        assertEquals("limits.burst", model.report().failedKey());
        assertEquals(12, live.config().burst(), "(the server did apply it)");
        dropResults = false;
        // The answer arrives late: the server's evidence that the change was applied.
        for (byte[] frame : dropped) {
            link.receive(frame);
        }
        assertEquals(Outcome.SAVED, model.report().outcome(), model.report().toString());
        assertEquals(List.of("limits.burst"), model.report().saved());
    }

    @Test
    void disconnectingDuringAnApplyReportsUnsentDrafts() {
        join(new Player(true, true));
        loaded();
        model.editText("limits.burst", "12");
        model.edit("diagnostics.log_rejections", new AdminValue.Bool(true));
        model.apply();
        runUntil(() -> live.config().burst() == 12, 200);
        connected = false;
        link.closeSession();
        runUntil(() -> model.report() != null, 400);
        assertEquals(State.NO_WORLD, model.link().state());
        assertEquals(Outcome.PARTIAL, model.report().outcome(), model.report().toString());
        assertEquals(List.of("limits.burst"), model.report().saved());
        assertTrue(model.drafts().containsKey("diagnostics.log_rejections"));
        assertFalse(live.config().logRejections());
    }

    @Test
    void turningTheCompanionOffIsConfirmedOnlyWithEvidence() {
        join(new Player(true, true));
        loaded();
        dropResults = true; // the platform withdrew the channel: no result after the BYE
        model.edit("enabled", new AdminValue.Bool(false));
        model.apply();
        runUntil(() -> model.report() != null, 400);
        assertEquals(State.ENDED, model.link().state());
        assertEquals(Outcome.UNKNOWN, model.report().outcome(), "a lost session is not a confirmed success");
        // SC9.3.1: a pending request followed by the end of the session proves nothing.
        assertFalse(model.companionDisabledByThisClient(), "no OK, no confirmation");
        assertTrue(model.disableOutcomeUnknown());
        assertFalse(live.config().enabled(), "(the server did apply it)");
        // The correlated OK arrives late: now it is proven.
        dropResults = false;
        for (byte[] frame : dropped) {
            link.receive(frame);
        }
        assertTrue(model.companionDisabledByThisClient(), model.debugState());
        assertFalse(model.disableOutcomeUnknown());
        assertEquals(Outcome.SAVED, model.report().outcome(), model.report().toString());
    }

    @Test
    void aSessionEndedByTheServerIsNotThisClientsDisable() {
        join(new Player(true, true));
        loaded();
        live.set(LiveConfig.Actor.console(), "enabled", "false"); // the console, not this page
        runUntil(() -> model.link().state() != State.READY, 200);
        run(2);
        assertFalse(model.companionDisabledByThisClient());
        assertFalse(model.disableOutcomeUnknown());
        assertNull(model.report(), "no Apply, no report");
    }

    @Test
    void anUnrelatedPendingWriteWhenTheServerEndsTheSessionIsNotADisable() {
        join(new Player(true, true));
        loaded();
        dropResults = true;
        model.editText("limits.burst", "12");
        model.apply();
        runUntil(() -> model.busy() && live.config().burst() == 12, 200);
        live.set(LiveConfig.Actor.console(), "enabled", "false");
        runUntil(() -> model.report() != null, 400);
        assertEquals(Outcome.UNKNOWN, model.report().outcome(), model.report().toString());
        assertFalse(model.companionDisabledByThisClient());
        assertFalse(model.disableOutcomeUnknown(), "this client never asked to disable");
    }

    @Test
    void turningTheCompanionOffWithAResultIsConfirmed() {
        join(new Player(true, true));
        loaded();
        model.edit("enabled", new AdminValue.Bool(false));
        model.apply();
        runUntil(() -> model.report() != null, 400);
        run(2);
        assertEquals(Outcome.SAVED, model.report().outcome(), model.report().toString());
        assertEquals(State.ENDED, model.link().state(), model.debugState() + " frames=" + frames + " stopped="
                + stopped + " state=" + link.state() + " ended=" + link.endedByServer());
        assertTrue(model.companionDisabledByThisClient());
    }

    @Test
    void liveCapabilityAndLimitChangesRefreshTheView() {
        join(new Player(true, false));
        loaded();
        long session = model.link().sessionId();
        assertTrue(model.link().grants().contains(Capabilities.ENTITY_TIMERS));
        live.set(LiveConfig.Actor.console(), "providers.entity_timers", "false");
        runUntil(() -> model.link().state() == State.READY && model.link().sessionId() != session, 100);
        assertFalse(model.link().grants().contains(Capabilities.ENTITY_TIMERS));
        loaded();
        assertEquals(live.revision(), model.revision());
        clock.advanceMillis(2_000);
        live.set(LiveConfig.Actor.console(), "limits.requests_per_second", "7");
        runUntil(() -> model.link().limits() != null && model.link().limits().requestsPerSecond() == 7, 100);
        loaded();
        assertEquals(live.revision(), model.revision());
    }

    @Test
    void olderAndMismatchedPeersAndTheIntegratedHost() {
        endpoint.attachAdmin(null); // a companion from before SC9.2: no unified:admin
        join(new Player(true, true));
        run(20);
        assertEquals(State.READY, model.link().state());
        assertEquals(Access.NOT_OFFERED, model.access());
        assertNull(model.info());

        ServerAdminModel.Link mismatch = ServerSettingsRuntime.link(new CompanionClient.Status(true, false, true,
                CompanionClient.ClientHandshakeState.ABSENT, new int[] {2, 3}, false, Optional.empty()));
        assertEquals(State.MISMATCH, mismatch.state());
        assertEquals(2, mismatch.mismatchMin());
        assertEquals(State.NO_COMPANION, ServerSettingsRuntime.link(new CompanionClient.Status(true, false, false,
                CompanionClient.ClientHandshakeState.NOT_STARTED, null, false, Optional.empty())).state());
        assertEquals(State.NO_ANSWER, ServerSettingsRuntime.link(new CompanionClient.Status(true, false, true,
                CompanionClient.ClientHandshakeState.ABSENT, null, false, Optional.empty())).state());
        assertEquals(State.NO_WORLD, ServerSettingsRuntime.link(new CompanionClient.Status(false, false, false,
                CompanionClient.ClientHandshakeState.NOT_STARTED, null, false, Optional.empty())).state());

        // The integrated host: INFO only (SC9.2-D13).
        endpoint.attachAdmin(new AdminDesk.Backend<>() {
            @Override
            public AdminPayload.Info info() {
                return new AdminPayload.Info("26.3.0", NamespacedId.of("unified", "integrated"), "26.3", 1, 1);
            }

            @Override
            public boolean mayRead(Player p) {
                return false;
            }

            @Override
            public boolean mayChange(Player p) {
                return false;
            }

            @Override
            public LiveConfig live() {
                return null;
            }

            @Override
            public List<AdminPayload.Check> checks() {
                return List.of();
            }
        });
        endpoint.disconnect(player.id);
        join(new Player(true, true));
        loaded();
        assertEquals(Access.NOTHING_TO_ADMINISTER, model.access());
        assertNotNull(model.info());
        assertTrue(model.entries().isEmpty());
    }
}
