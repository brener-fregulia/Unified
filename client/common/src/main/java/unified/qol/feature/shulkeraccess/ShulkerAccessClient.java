package unified.qol.feature.shulkeraccess;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.protocol.message.Message;
import unified.protocol.message.Message.SaAction;
import unified.protocol.message.Message.SaResult;
import unified.protocol.message.Message.SaState;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.shulker.ShulkerAccessLimits;
import unified.protocol.shulker.ShulkerAmount;
import unified.protocol.shulker.ShulkerDetail;
import unified.protocol.shulker.ShulkerOp;
import unified.protocol.shulker.ShulkerStatus;
import unified.qol.core.companion.CompanionClient;
import unified.qol.core.era.EraCalls;
import unified.qol.core.era.EraDigest;

/**
 * The client side of Shulker Access (shulker-access-v1.md §7, SA2). Client thread only. It never writes or predicts
 * anything (Q-SA7): vanilla sync is the only source of what the panel shows.
 *
 * <ul>
 *   <li><b>One outstanding request per parent menu</b> (correction 3): while a token request or an action is in flight,
 *       every further Shulker Access input on that menu is consumed and ignored.</li>
 *   <li><b>Observation</b> (correction 2): an action carries the menu state id and the cursor digest the player saw
 *       when acting. An action that needed a token first is sent only if the token was issued for that same state;
 *       otherwise it is dropped, never re-aimed at a newer state.</li>
 *   <li><b>Completion</b> (correction 4): an {@code OK} names the state id after the write; the operation is complete
 *       when the client's menu has reached it. Refusals complete at once; nothing was written.</li>
 *   <li><b>Unknown</b> (corrections 4, 5): no completion within 5 s means the outcome is unknown. The client says so,
 *       forgets its tokens and shows the server's state; it never retries or replays the action.</li>
 *   <li><b>Fault</b> (correction 6): the server resynchronized and stopped Shulker Access for the session; the client
 *       stops too until the next session.</li>
 * </ul>
 */
public final class ShulkerAccessClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified/shulker_access");

    /**
     * An action the player asked for, with what they saw. SA3.5: an even split has no op; its destinations are
     * {@code cellMask} (inner slots) and {@code players} (player menu slots, ascending).
     */
    public record Intent(int slot, ShulkerOp op, int inner, int other, ShulkerAmount amount, int stateId,
            int cursor, int cellMask, java.util.List<Integer> players) {
        public Intent(int slot, ShulkerOp op, int inner, int other, ShulkerAmount amount, int stateId, int cursor) {
            this(slot, op, inner, other, amount, stateId, cursor, 0, null);
        }

        boolean spread() {
            return players != null;
        }
    }

    /** The request in flight on the current menu. */
    private record Pending(int requestId, AbstractContainerMenu menu, int slot, Intent intent, boolean action,
            long sentAt, int awaitState, long token, long sentGeneration) {
        Pending awaiting(int stateId) {
            return new Pending(requestId, menu, slot, intent, action, sentAt, stateId, token, sentGeneration);
        }
    }

    /**
     * What the server said about interactive access to the current parent (SA3.3): unknown until its first answer;
     * confirmed by any granted observation or completed write; refused for this menu by an explicit, lasting answer
     * (not authorized, not offered, or unqualified storage). Transient answers (STALE, BUSY) change nothing, so
     * ordinary transactions and resynchronization never make Inventory Tabs appear and disappear.
     */
    public enum Parent {
        UNKNOWN, CONFIRMED, REFUSED
    }

    /** What the last finished request ended as, for diagnostics and development tests. */
    public enum Last {
        NONE, OK, REFUSED, UNKNOWN, FAULT
    }

    private static AbstractContainerMenu menu;
    private static Object sessionIdentity;

    /** Box slot → token, for {@link #menu} only. */
    private static final Map<Integer, Long> TOKENS = new HashMap<>();
    /** Box slot → the state id a refused token request saw; no new request until the state moves. */
    private static final Map<Integer, Integer> REFUSED_AT = new HashMap<>();
    /** Box slots whose parent storage the server refused (unqualified storage), on {@link #menu} only. */
    private static final java.util.Set<Integer> STORAGE_REFUSED = new java.util.HashSet<>();
    /** Box slots the server refused as sources on {@link #menu} (not a box it accepts): never offered as tabs. */
    private static final java.util.Set<Integer> BOX_REFUSED = new java.util.HashSet<>();
    private static Parent parent = Parent.UNKNOWN;
    /**
     * The first observation of a parent answered {@code BUSY}: the server read nothing, so it says nothing about the
     * parent. It is asked again within the bounds of a gesture step (SA4.1); an observation writes nothing.
     */
    private static final long[] PROBE_BACKOFF_NANOS = {50_000_000L, 100_000_000L, 200_000_000L, 400_000_000L};
    /** The request {@link #prefetchOnce} sent last, its {@code BUSY} answers on {@link #menu}, and when it may ask. */
    private static int probeRequest = -1;
    private static int probeBusy;
    private static long probeAt;
    /** Completed requests (any outcome), for callers that wait for one: Mouse Tweaks' sequences in a box view. */
    private static long completions;
    /**
     * Bumped whenever a token comes from an observation request or tokens are dropped: a step a player intended
     * under one generation may be sent only within it (its own write chain), never after a new observation.
     */
    private static long generation;
    private static Pending pending;
    /**
     * SA3.4: changes this player's own requests do not explain (another player's change to the shown box, a menu
     * change, an unknown outcome, a fault). A Mouse Tweaks gesture over a shown box stops when it moves.
     */
    private static long externalChanges;
    private static int nextRequestId;
    private static Object faultedSession;
    private static Last last = Last.NONE;
    private static ShulkerStatus lastStatus;
    private static int lastDetail;
    private static long sentActions;
    private static Message lastMessage;
    /** The last few answers, for development tests that look one up by request id (bounded, never read in play). */
    private static final java.util.ArrayDeque<Message> RECENT = new java.util.ArrayDeque<>();
    /** The menu state id this player's last confirmed write reached, on {@link #menu}; -1 when none. */
    private static int ownState = -1;

    /** Vanilla can predict a parent click without advancing its state id. */
    static void forgetTokens() {
        TOKENS.clear();
        generation++;
    }

    /**
     * An ordinary click on a menu leaves for the server (FORGE-003). It changes what every token stands for, and a
     * correctly predicted one advances no state id, so nothing the server sends would show it. Not only a press
     * clicks: with a stack on the cursor vanilla clicks on the release, ticks after the press dropped the tokens and
     * a new one was asked for. A token still on its way is for the menu before this click too ({@link #handle}).
     */
    static void menuClicked(int containerId) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread()) {
            mc.execute(() -> menuClicked(containerId));
            return;
        }
        AbstractContainerMenu current = currentMenu();
        if (current != null && current.containerId == containerId) {
            forgetTokens();
        }
    }

    private ShulkerAccessClient() {
    }

    /** Whether the server granted Shulker Access on this connection, and no fault stopped it. */
    public static boolean available() {
        Object session = CompanionClient.session().orElse(null);
        return session != null && CompanionClient.shulkerAccess() && session != faultedSession;
    }

    /** Whether a request is in flight for the current menu: Shulker Access input waits. */
    public static boolean busy() {
        follow();
        return pending != null;
    }

    /** Whether the in-flight action concerns {@code slot} (drawn as pending). */
    public static boolean pendingFor(int slot) {
        return pending != null && pending.slot() == slot;
    }

    /**
     * Whether the menu's latest slot changes are this player's own Shulker Access request: a request in flight (a
     * schema 2 observation resynchronizes the whole menu), or the last confirmed answer with no state change since.
     * Inventory Tabs keeps its view bound across that resync only; the server still binds every token to its source.
     */
    public static boolean ownWrite() {
        follow();
        AbstractContainerMenu current = currentMenu();
        return current != null && (pending != null || ownState >= 0 && current.getStateId() == ownState);
    }

    /**
     * Inventory Tabs (SA3.2): the shown box's contents changed. A change this player's own request does not explain
     * (another player, a command, an identical-looking replacement) drops the token held for that box, so the next
     * gesture asks the server again instead of reusing an authorization across it.
     */
    public static void sourceChanged(int slot) {
        if (!ownWrite()) {
            TOKENS.remove(slot);
            generation++;
            externalChanges++;
        }
    }

    /** Whether the server refused the parent storage of the box at {@code slot} on this menu. */
    public static boolean storageRefused(int slot) {
        follow();
        return STORAGE_REFUSED.contains(slot);
    }

    /**
     * Prefetches once for a shown box: never again after a refusal on this menu (no repeated notices). {@code BUSY} is
     * no refusal: it is asked again after a backoff, at most {@link #PROBE_BACKOFF_NANOS}' length times per menu.
     */
    static void prefetchOnce(int slot) {
        follow();
        if (pending != null || REFUSED_AT.containsKey(slot) || TOKENS.containsKey(slot)
                || probeBusy > 0 && System.nanoTime() - probeAt < 0) {
            return;
        }
        prefetch(slot);
        if (pending != null) probeRequest = pending.requestId();
    }

    /** Asks for a token for the box at {@code slot} ahead of an action (panel open, Alt over a box). */
    public static void prefetch(int slot) {
        follow();
        AbstractContainerMenu current = currentMenu();
        if (current == null || pending != null || TOKENS.containsKey(slot) || !available()) {
            return;
        }
        Integer refused = REFUSED_AT.get(slot);
        if (refused != null && refused == current.getStateId()) {
            return;
        }
        int id = ++nextRequestId;
        if (CompanionClient.shulker(new SaStateRequest(id, current.containerId, current.getStateId(), slot))) {
            pending = new Pending(id, current, slot, null, false, System.nanoTime(), -1, 0, generation);
        }
    }

    /** What the player observes now, for an action on {@code slot}. */
    public static Intent observe(int slot, ShulkerOp op, int inner, int other, ShulkerAmount amount) {
        AbstractContainerMenu current = currentMenu();
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (current == null || connection == null) {
            return null;
        }
        return new Intent(slot, op, inner, other, amount, current.getStateId(),
                EraDigest.of(current.getCarried(), connection));
    }

    /**
     * SA3.5: what the player observes now, for vanilla's even split of the cursor over {@code cellMask} and the player
     * menu slots {@code players} (ascending); null without the negotiated extension.
     */
    static Intent observeSpread(int slot, int cellMask, java.util.List<Integer> players) {
        Intent seen = observe(slot, null, 0, 0, ShulkerAmount.ALL);
        if (seen == null || !spreads()) {
            return null;
        }
        return new Intent(slot, null, 0, 0, ShulkerAmount.ALL, seen.stateId(), seen.cursor(), cellMask,
                java.util.List.copyOf(players));
    }

    /** Starts {@code intent}; false when it was not sent (busy, unavailable, no channel). */
    public static boolean act(Intent intent) {
        follow();
        AbstractContainerMenu current = currentMenu();
        if (intent == null || current == null || pending != null || !available()) {
            return false;
        }
        Long token = TOKENS.remove(intent.slot());
        // SA3.4 (Q-SA33-2): a token held from before a change this client did not make (a player slot updated by the
        // server, another source) is for an older revision and would only be refused STALE; ask for the current one
        // instead of sending a request built on what the server no longer has.
        if (token != null && ownState >= 0 && current.getStateId() == ownState) {
            return sendAction(current, intent, token);
        }
        int id = ++nextRequestId;
        if (!CompanionClient.shulker(new SaStateRequest(id, current.containerId, intent.stateId(), intent.slot()))) {
            return false;
        }
        // A schema-2 observation follows a complete resync. It cannot authorize the gesture that requested it.
        boolean observing = CompanionClient.session().map(s -> s.observations()).orElse(false);
        pending = new Pending(id, current, intent.slot(), observing ? null : intent, false, System.nanoTime(), -1, 0,
                generation);
        if (observing) tell(ShulkerAccessTexts.OBSERVE);
        return true;
    }

    private static boolean sendAction(AbstractContainerMenu current, Intent intent, long token) {
        if (beforeAction != null) beforeAction.run();
        int id = ++nextRequestId;
        boolean sent = CompanionClient.shulker(intent.spread()
                ? new Message.SaSpread(id, token, current.containerId, intent.stateId(), intent.cursor(), intent.slot(),
                        intent.cellMask(), intent.players())
                : new SaAction(id, token, current.containerId, intent.stateId(),
                intent.cursor(), intent.op(), intent.slot(), intent.inner(), intent.other(), intent.amount()));
        if (sent) {
            sentActions++;
            pending = new Pending(id, current, intent.slot(), intent, true, System.nanoTime(), -1, token, generation);
        }
        return sent;
    }

    /**
     * Development only (SA4.1 tests): runs just before every action frame is sent, so a test can send frames of its own
     * first (to spend the server's per-tick budget and provoke a real BUSY); never set in play.
     */
    private static Runnable beforeAction;

    public static void beforeActionForDevelopment(Runnable hook) {
        beforeAction = hook;
    }

    /** Development only (SA3.5 TCP tests): answers held back as if the network delayed them; never set in play. */
    private static boolean holdAnswers;
    private static final java.util.ArrayDeque<Message> HELD = new java.util.ArrayDeque<>();

    /** A Shulker Access answer from the link (client thread). */
    static void receive(Message message) {
        if (holdAnswers && HELD.size() < 64) {
            HELD.addLast(message);
            return;
        }
        handle(message);
    }

    private static void handle(Message message) {
        lastMessage = message;
        if (RECENT.size() == 16) RECENT.removeFirst();
        RECENT.addLast(message);
        follow();
        Pending p = pending;
        switch (message) {
            case SaState state -> {
                if (p == null || p.action() || p.requestId() != state.requestId()) {
                    return; // late (after unknown or a menu change): its token is simply never used
                }
                pending = null;
                observe(p.slot(), state.status(), state.detail());
                if (state.status() == ShulkerStatus.BUSY && p.requestId() == probeRequest
                        && probeBusy < PROBE_BACKOFF_NANOS.length) {
                    probeAt = System.nanoTime() + PROBE_BACKOFF_NANOS[probeBusy++];
                    finish(Last.REFUSED, state.status(), state.detail());
                    return;
                }
                if (state.status() != ShulkerStatus.OK) {
                    if (state.detail() == ShulkerDetail.PARENT) {
                        STORAGE_REFUSED.add(p.slot());
                        if (!shownInTab(p)) tell(ShulkerAccessTexts.READ_ONLY); // a shown tab has its lock
                    }
                    REFUSED_AT.put(p.slot(), state.stateId());
                    finish(Last.REFUSED, state.status(), state.detail());
                    return;
                }
                REFUSED_AT.remove(p.slot());
                if (p.sentGeneration() != generation) {
                    // The menu was clicked after this request left: the token is for the menu before that. It is
                    // never used, and an action that waited for it is dropped, not sent again.
                    if (p.intent() != null) finish(Last.REFUSED, ShulkerStatus.STALE, 0);
                    return;
                }
                // The revision the token is for (SA3.4): the observation's resync preceded this answer, and a change
                // the client sees after it makes the token old.
                ownState = state.stateId();
                generation++; // a new observation: steps intended before it are never sent under it
                if (p.intent() == null) {
                    TOKENS.put(p.slot(), state.token());
                } else if (p.intent().stateId() == state.stateId()) {
                    sendAction(p.menu(), p.intent(), state.token());
                } else {
                    // The token is for a later state than the player saw: the action is dropped, not re-aimed.
                    TOKENS.put(p.slot(), state.token());
                    finish(Last.REFUSED, ShulkerStatus.STALE, 0);
                }
            }
            case SaResult result -> {
                if (p == null || !p.action() || p.requestId() != result.requestId()) {
                    return;
                }
                observe(p.slot(), result.status(), result.detail());
                if (result.status() == ShulkerStatus.OK) {
                    TOKENS.put(p.slot(), result.token());
                    pending = p.awaiting(result.stateId());
                    follow(); // complete now if vanilla's updates already arrived (they precede the result)
                    return;
                }
                pending = null;
                if (result.status() == ShulkerStatus.BUSY) {
                    // SA4.1: BUSY is the server's refusal before it read the frame (admission, the session's rate or
                    // a request still being answered): nothing was applied and the token was not used. It stays held
                    // for the revision it was issued for; any later change still drops it as usual.
                    AbstractContainerMenu now = currentMenu();
                    if (p.sentGeneration() == generation && now == p.menu() && ownState >= 0
                            && now.getStateId() == ownState) {
                        TOKENS.put(p.slot(), p.token());
                    }
                    finish(Last.REFUSED, result.status(), result.detail());
                    return;
                }
                if (result.status() == ShulkerStatus.FAULT) {
                    faultedSession = CompanionClient.session().orElse(null);
                    TOKENS.clear();
                    generation++;
                    externalChanges++;
                    tell(ShulkerAccessTexts.FAULT);
                    LOGGER.warn("[shulker_access] the server could not prove a write and stopped Shulker Access "
                            + "for this session");
                    finish(Last.FAULT, result.status(), 0);
                    return;
                }
                if (result.status() == ShulkerStatus.INVALID && result.detail() == ShulkerDetail.NOT_ALLOWED) {
                    tell(ShulkerAccessTexts.NOT_ALLOWED);
                }
                if (result.detail() == ShulkerDetail.PARENT) {
                    STORAGE_REFUSED.add(p.slot());
                    if (!shownInTab(p)) tell(ShulkerAccessTexts.READ_ONLY);
                }
                finish(Last.REFUSED, result.status(), result.detail());
            }
            default -> {
            }
        }
    }

    /** Records what an answer says about the parent and the box (SA3.3). */
    private static void observe(int slot, ShulkerStatus status, int detail) {
        switch (status) {
            case OK -> parent = Parent.CONFIRMED;
            case DENIED, UNAVAILABLE -> parent = Parent.REFUSED;
            case INVALID -> {
                if (detail == ShulkerDetail.PARENT) {
                    parent = Parent.REFUSED;
                } else if (detail == ShulkerDetail.SOURCE) {
                    // Only SOURCE refuses the box itself. SLOT is a cell or a player slot refusing one item (a single
                    // transfer, a swap, a spread): the box stays available, so the view never disappears under the
                    // pointer and the next input never reaches the parent behind it (SA3.5 fix).
                    BOX_REFUSED.add(slot);
                }
            }
            default -> {
            }
        }
    }

    /** Interactive access to the current parent, as the server last answered it (SA3.3). */
    public static Parent parentState() {
        follow();
        return parent;
    }

    /** Whether the server refused the box at {@code slot} as a source on this menu. */
    public static boolean boxRefused(int slot) {
        follow();
        return BOX_REFUSED.contains(slot);
    }

    /**
     * SA4.1: whether {@link #act} would send an action for {@code slot} now, under a held revision of the state the
     * client shows (its own last write or observation, nothing since), rather than ask for an observation first.
     */
    static boolean canActNow(int slot) {
        follow();
        AbstractContainerMenu current = currentMenu();
        return current != null && pending == null && available() && TOKENS.containsKey(slot) && ownState >= 0
                && current.getStateId() == ownState;
    }

    /** Whether a token is held for {@code slot} on the current menu. */
    static boolean hasToken(int slot) {
        follow();
        return TOKENS.containsKey(slot);
    }

    /** SA3.4: changes this player's requests do not explain; see {@link #externalChanges}. */
    static long externalChanges() {
        follow();
        return externalChanges;
    }

    /**
     * SA3.4: whether the menu is still at the state this player's last observation or confirmed write left it in. A
     * later state (an ordinary vanilla update of a player slot, a click of this player's own) makes the held revision
     * useless: a gesture asks for a fresh observation before its next step instead of sending a request the server
     * would refuse.
     */
    static boolean atOwnState() {
        follow();
        AbstractContainerMenu current = currentMenu();
        return current != null && ownState >= 0 && current.getStateId() == ownState;
    }

    /** SA3.4: whether the last finished request already told the player why (unknown, fault, item not allowed). */
    static boolean explained() {
        return last == Last.UNKNOWN || last == Last.FAULT
                || lastStatus == ShulkerStatus.INVALID && lastDetail == ShulkerDetail.NOT_ALLOWED;
    }

    /** SA3.4: whether this connection negotiated single-item transfers (Q-SA33-1). */
    static boolean singleTransfers() {
        return available() && CompanionClient.shulkerSingleTransfers();
    }

    /** SA3.5: whether this connection negotiated hotbar and offhand swaps (Q-SA34-2). */
    static boolean playerSwaps() {
        return available() && CompanionClient.shulkerPlayerSwaps();
    }

    /** SA3.5: whether this connection negotiated the atomic even split (Q-SA34-2). */
    static boolean spreads() {
        return available() && CompanionClient.shulkerSpreads();
    }

    /** Requests completed so far (any outcome) and the generation of the tokens held now. */
    static long completions() {
        return completions;
    }

    static long generation() {
        return generation;
    }

    /** Follows the menu, completion and the unknown deadline; called on every use and every client tick. */
    static void follow() {
        AbstractContainerMenu current = currentMenu();
        Object session = CompanionClient.session().orElse(null);
        if (current != menu || session != sessionIdentity) {
            sessionIdentity = session;
            // Closing or changing the parent discards everything for it; a late answer is ignored.
            menu = current;
            ownState = -1;
            TOKENS.clear();
            REFUSED_AT.clear();
            STORAGE_REFUSED.clear();
            BOX_REFUSED.clear();
            parent = Parent.UNKNOWN;
            probeRequest = -1;
            probeBusy = 0;
            generation++;
            externalChanges++;
            pending = null;
        }
        Pending p = pending;
        if (p == null) {
            return;
        }
        if (p.awaitState() >= 0 && ShulkerAccessLimits.reached(current.getStateId(), p.awaitState())) {
            pending = null;
            // The revision the answer's token is for, not whatever the menu reached since (SA3.4): an update made by
            // the server after the answer (a player slot, another source) leaves the client past it, so the next
            // request asks for a fresh observation instead of being refused STALE.
            ownState = p.awaitState();
            finish(Last.OK, ShulkerStatus.OK, 0);
            return;
        }
        if (System.nanoTime() - p.sentAt() > ShulkerAccessLimits.UNKNOWN_AFTER_NANOS) {
            pending = null;
            TOKENS.clear();
            generation++;
            externalChanges++;
            if (p.action()) {
                tell(ShulkerAccessTexts.UNKNOWN);
                LOGGER.info("[shulker_access] no confirmed outcome within 5 s; nothing is retried");
                finish(Last.UNKNOWN, null, 0);
            } else {
                finish(Last.REFUSED, null, 0);
            }
        }
    }

    /** Whether Inventory Tabs shows this request's box now: its lock explains a refusal, no HUD message. */
    private static boolean shownInTab(Pending p) {
        Minecraft mc = Minecraft.getInstance();
        return ClientEra.screen(mc) instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> s
                && s.getMenu() == p.menu() && unified.qol.core.gui.ContainerViews.active(s) != null
                && unified.qol.core.gui.ContainerViews.active(s).boxSlot() == p.slot();
    }

    private static AbstractContainerMenu currentMenu() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : mc.player.containerMenu;
    }

    private static void finish(Last outcome, ShulkerStatus status, int detail) {
        completions++;
        last = outcome;
        lastStatus = status;
        lastDetail = detail;
    }

    static void tell(String key) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            EraCalls.overlayMessage(mc.player, Component.translatable(key));
        }
    }

    // ---- Development and diagnostics ----

    public static Last lastForDevelopment() {
        return last;
    }

    public static ShulkerStatus lastStatusForDevelopment() {
        return lastStatus;
    }

    public static int lastDetailForDevelopment() {
        return lastDetail;
    }

    public static long sentActionsForDevelopment() {
        return sentActions;
    }

    /** Development tests only: the answer to {@code requestId} among the last few received, or null. */
    public static Message answerForDevelopment(int requestId) {
        for (Message m : RECENT) {
            if (m instanceof Message.SaResult r && r.requestId() == requestId
                    || m instanceof Message.SaState st && st.requestId() == requestId) return m;
        }
        return null;
    }

    /** Development only: the last Shulker Access frame received, whoever sent its request. */
    public static Message lastMessageForDevelopment() {
        return lastMessage;
    }

    /** Development only: a request id above every id used so far, for a raw frame a test sends itself. */
    public static int nextRequestIdForDevelopment() {
        return ++nextRequestId;
    }

    /**
     * Development only: while on, received Shulker Access answers wait (a delayed network) until
     * {@link #releaseAnswersForDevelopment}; a request held past 5 s becomes an unknown outcome, as in play.
     */
    public static void holdAnswersForDevelopment(boolean on) {
        holdAnswers = on;
    }

    /** Development only: delivers every held answer in order, as if they arrived now. */
    public static void releaseAnswersForDevelopment() {
        holdAnswers = false;
        while (!HELD.isEmpty()) {
            handle(HELD.removeFirst());
        }
    }

    public static void resetForDevelopment() {
        last = Last.NONE;
        lastStatus = null;
        lastDetail = 0;
    }

    /** Development only: whether a token is held for {@code slot} on the current menu. */
    public static boolean hasTokenForDevelopment(int slot) {
        follow();
        return TOKENS.containsKey(slot);
    }
}
