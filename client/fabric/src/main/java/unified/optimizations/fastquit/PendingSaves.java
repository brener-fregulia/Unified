package unified.optimizations.fastquit;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;

/**
 * FastQuit's pending world shutdowns (fastquit-v1.md §6). When the player leaves a singleplayer world, vanilla has
 * already asked the integrated server to stop ({@code halt(false)}); FastQuit only skips the client's wait for the
 * server thread to end. The server thread still runs its whole vanilla shutdown on its own: saving players and chunks,
 * mod shutdown hooks, closing the world and releasing {@code session.lock}.
 *
 * <p>Safety rules:
 * <ul>
 *   <li><b>Bounded:</b> at most one pending shutdown. Any world storage access (open, create, edit, delete, back up)
 *       and leaving another world first wait for it, so two integrated servers never run at once.</li>
 *   <li><b>Exit:</b> closing the game waits for it before Minecraft releases its resources and {@code System.exit};
 *       a JVM shutdown hook joins the server thread as a backstop for other exit paths.</li>
 *   <li><b>Completion</b> is the end of the server thread, the same condition as vanilla's own wait
 *       ({@code isShutdown}).</li>
 *   <li><b>Errors</b> are not hidden: a server crash is relayed to the client crash screen by vanilla; completion and
 *       failures are logged with the feature id.</li>
 * </ul>
 *
 * <p>Threads: {@link #pending} has one writer, the thread that calls {@link #begin} (the render thread, which also runs
 * {@link #track} and {@link #tick}); the record is replaced as a whole, never mutated. Any thread may
 * {@link #awaitAll} (vanilla extracts a downloaded Realms world on its own thread) and the shutdown hook has its own:
 * those only read and join. If they cleared a finished shutdown too, they could erase a newer one tracked in between
 * (REV-001).
 */
public final class PendingSaves {
    public static final String SAVING_TITLE = "unified_optimizations.fast_quit.saving";
    public static final String CLOSED_TITLE = "unified_optimizations.fast_quit.closed";
    public static final String WAIT_TITLE = "unified_optimizations.fast_quit.waiting";

    private static final Logger LOGGER = LoggerFactory.getLogger("unified_optimizations");
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId();

    /** {@code owner} is the thread that tracked it, the only one that may clear it. */
    private record Pending(Thread thread, String levelName, long started, Thread owner) {
    }

    private static volatile Pending pending; // null when none
    private static volatile int trackedCount;
    private static boolean hookInstalled; // guarded by the class lock

    private PendingSaves() {
    }

    /** Shutdowns tracked since start; for tests. */
    public static int getTrackedCount() {
        return trackedCount;
    }

    /**
     * Tracks {@code thread} (a server thread already asked to stop). At most one is pending: an older one is awaited
     * first. Returns false if the client must wait itself (never in practice: kept for a future bound check).
     * {@code minecraft} may be null (no client: unit tests); an older shutdown is then joined instead of rendered.
     */
    public static boolean begin(Minecraft minecraft, Thread thread, String levelName) {
        if (hasPending()) {
            awaitAll(minecraft); // bounded to one: finish the older one first, then track this one
        }
        installShutdownHook();
        pending = new Pending(thread, levelName, System.nanoTime(), Thread.currentThread());
        trackedCount++; // single writer (the render thread); volatile for test readers
        LOGGER.info("[fast_quit] {} is saving in the background", levelName);
        return true;
    }

    /** Whether a shutdown is recorded, finished or not; for tests. */
    static boolean hasRecord() {
        return pending != null;
    }

    /** Whether a world is still finishing its shutdown in the background. */
    public static boolean hasPending() {
        Pending current = pending;
        return current != null && current.thread().isAlive();
    }

    /** The world name being saved, or null. */
    public static String pendingLevel() {
        Pending current = pending;
        return current != null && current.thread().isAlive() ? current.levelName() : null;
    }

    /**
     * Called instead of vanilla's wait after {@code halt(false)}. Returns true when the client may continue at once
     * (the shutdown is tracked), false when the client must wait as vanilla does.
     */
    public static boolean track(Minecraft minecraft, MinecraftServer server) {
        Thread thread = server.getRunningThread();
        if (thread == null || !thread.isAlive()) {
            return true; // already finished: nothing to wait for
        }
        if (!begin(minecraft, thread, server.getWorldData().getLevelName())) {
            return false;
        }
        SystemToast.addOrUpdate(ClientEra.toasts(minecraft), TOAST, Component.translatable(SAVING_TITLE),
                Component.literal(server.getWorldData().getLevelName()));
        return true;
    }

    /**
     * Client tick: reports a finished shutdown once. It says the world closed, not that it was saved (Q-TR1-1): the end
     * of the server thread is all FastQuit observes. Vanilla only logs an exception in {@code stopServer}, and shows its
     * own toast when a chunk could not be saved.
     */
    public static void tick(Minecraft minecraft) {
        String finished = finish();
        if (finished == null) {
            return;
        }
        SystemToast.addOrUpdate(ClientEra.toasts(minecraft), TOAST, Component.translatable(CLOSED_TITLE),
                Component.literal(finished));
    }

    /**
     * Clears a finished shutdown and returns its world name, or null when none finished. Does nothing on a thread that
     * does not own it: the owner's next tick reports it.
     */
    private static String finish() {
        Pending current = pending;
        if (current == null || current.thread().isAlive() || Thread.currentThread() != current.owner()) {
            return null;
        }
        pending = null;
        long ms = (System.nanoTime() - current.started()) / 1_000_000;
        LOGGER.info("[fast_quit] {} finished closing in the background ({} ms)", current.levelName(), ms);
        return current.levelName();
    }

    /**
     * Waits until the pending shutdown has finished. On the render thread it shows vanilla's "Saving world" screen and
     * keeps rendering, exactly like vanilla's own wait; on any other thread, or with a null {@code minecraft}, it
     * joins the server thread and leaves clearing and reporting to the owner's next tick.
     */
    public static void awaitAll(Minecraft minecraft) {
        Pending current = pending;
        if (current == null) {
            return;
        }
        if (Thread.currentThread() == current.thread()) {
            return; // the saving server itself: never wait on ourselves
        }
        if (!current.thread().isAlive()) {
            tickSafely(minecraft);
            return;
        }
        LOGGER.info("[fast_quit] waiting for {} to finish saving", current.levelName());
        if (minecraft != null && minecraft.isSameThread() && Rendering.available()) {
            Screen previous = ClientEra.screen(minecraft);
            ClientEra.open(minecraft, new GenericMessageScreen(Component.translatable(WAIT_TITLE)));
            while (current.thread().isAlive()) {
                Rendering.frame(minecraft);
            }
            ClientEra.open(minecraft, previous);
        } else {
            joinQuietly(current.thread());
        }
        tickSafely(minecraft);
    }

    private static void tickSafely(Minecraft minecraft) {
        if (minecraft != null) {
            tick(minecraft);
        } else {
            finish();
        }
    }

    private static void joinQuietly(Thread thread) {
        boolean interrupted = false;
        while (thread.isAlive()) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                interrupted = true; // keep waiting: a world must never be left half-saved
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static synchronized void installShutdownHook() {
        if (hookInstalled) {
            return;
        }
        hookInstalled = true;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            Pending current = pending;
            if (current != null && current.thread().isAlive()) {
                LOGGER.warn("[fast_quit] exiting: waiting for {} to finish saving", current.levelName());
                joinQuietly(current.thread());
            }
        }, "Unified Optimizations FastQuit shutdown wait"));
    }

    /** How the render-thread wait draws frames; set by the client component (Mixin accessor), so this stays testable. */
    public static final class Rendering {
        private static Consumer<Minecraft> renderer; // null until set at start; read on the render thread

        private Rendering() {
        }

        /** Sets how a frame is drawn while waiting; null makes the render-thread wait join instead. */
        public static void setRenderer(Consumer<Minecraft> renderer) {
            Rendering.renderer = renderer;
        }

        static boolean available() {
            return renderer != null;
        }

        static void frame(Minecraft minecraft) {
            Consumer<Minecraft> current = renderer;
            if (current == null) {
                throw new IllegalStateException("no FastQuit renderer");
            }
            current.accept(minecraft);
        }
    }
}
