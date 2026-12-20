package unified.test.background;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;

/**
 * AT4: makes a freshly created, still hidden SDL window one the window manager does not activate, then shows it.
 *
 * <p>On X11 (the runs force SDL's x11 driver, through Xwayland under a Wayland session) it sets
 * {@code _NET_WM_USER_TIME = 0} before the window is mapped: by EWMH, "the window should not be activated when it is
 * mapped". SDL's NOT_FOCUSABLE flag alone is not enough, because SDL still advertises {@code WM_TAKE_FOCUS} (Verified
 * on KWin 6.8). libX11 is the one SDL already loaded; calls go through Java's foreign function API. Development
 * only: this class is in a test-only mod that is never distributed.
 *
 * <p>SA4.1 (2026-12-20): the map-time hint does not stop later activations. With {@code WM_TAKE_FOCUS} in
 * {@code WM_PROTOCOLS}, KWin still counts the window as wanting input and activated it through its focus chain while
 * the PO used other windows (runs {@code run-_0a9a1ts}, {@code run-wp14hu72}). The protocol is therefore removed
 * too, so with SDL's {@code input = False} hint the window wants no input at all. Game tests drive the client
 * programmatically and never need keyboard focus.
 */
public final class BackgroundWindow {
    public static final boolean ENABLED = !Boolean.getBoolean("unified.test.visible");
    /** SDL3 window flags (SDL_video.h). */
    public static final long HIDDEN = 0x8L;
    public static final long NOT_FOCUSABLE = 0x80000000L;

    private BackgroundWindow() {
    }

    public static void prepare(long window, boolean show) {
        int props = SDLVideo.SDL_GetWindowProperties(window);
        long display = SDLProperties.SDL_GetPointerProperty(props, "SDL.window.x11.display", 0L);
        long xwindow = SDLProperties.SDL_GetNumberProperty(props, "SDL.window.x11.window", 0L);
        String result;
        if (display != 0L && xwindow != 0L) {
            result = (noActivationOnMap(display, xwindow) ? "_NET_WM_USER_TIME=0 set" : "X11 call failed") + ", "
                    + noTakeFocus(display, xwindow);
        } else {
            result = "not an X11 window: no activation hint available";
        }
        if (show) {
            SDLVideo.SDL_ShowWindow(window);
        }
        System.out.println("[unified_test_background] test window not focusable, " + result + " (AT4)");
    }

    private static boolean noActivationOnMap(long display, long xwindow) {
        try (Arena arena = Arena.ofConfined()) {
            Linker linker = Linker.nativeLinker();
            SymbolLookup x11 = SymbolLookup.libraryLookup("libX11.so.6", arena);
            MethodHandle intern = linker.downcallHandle(x11.find("XInternAtom").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT));
            MethodHandle change = linker.downcallHandle(x11.find("XChangeProperty").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG,
                            ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT,
                            ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            MethodHandle flush = linker.downcallHandle(x11.find("XFlush").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            MemorySegment dpy = MemorySegment.ofAddress(display);
            long atom = (long) intern.invokeExact(dpy, arena.allocateFrom("_NET_WM_USER_TIME"), 0);
            // Format 32 data is an array of C longs; XA_CARDINAL is atom 6; PropModeReplace is 0.
            MemorySegment zero = arena.allocate(ValueLayout.JAVA_LONG);
            int ignored = (int) change.invokeExact(dpy, xwindow, atom, 6L, 32, 0, zero, 1);
            ignored = (int) flush.invokeExact(dpy);
            return atom != 0L;
        } catch (Throwable t) {
            System.out.println("[unified_test_background] X11 call failed: " + t);
            return false;
        }
    }

    /** Removes {@code WM_TAKE_FOCUS} from the window's {@code WM_PROTOCOLS}, keeping every other protocol. */
    private static String noTakeFocus(long display, long xwindow) {
        try (Arena arena = Arena.ofConfined()) {
            Linker linker = Linker.nativeLinker();
            SymbolLookup x11 = SymbolLookup.libraryLookup("libX11.so.6", arena);
            MethodHandle intern = linker.downcallHandle(x11.find("XInternAtom").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                            ValueLayout.JAVA_INT));
            MethodHandle get = linker.downcallHandle(x11.find("XGetWMProtocols").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle set = linker.downcallHandle(x11.find("XSetWMProtocols").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            MethodHandle free = linker.downcallHandle(x11.find("XFree").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            MethodHandle flush = linker.downcallHandle(x11.find("XFlush").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            MemorySegment dpy = MemorySegment.ofAddress(display);
            long takeFocus = (long) intern.invokeExact(dpy, arena.allocateFrom("WM_TAKE_FOCUS"), 1);
            MemorySegment listOut = arena.allocate(ValueLayout.ADDRESS);
            MemorySegment countOut = arena.allocate(ValueLayout.JAVA_INT);
            int status = (int) get.invokeExact(dpy, xwindow, listOut, countOut);
            if (status == 0) {
                return "WM_PROTOCOLS unreadable";
            }
            int count = countOut.get(ValueLayout.JAVA_INT, 0);
            MemorySegment list = listOut.get(ValueLayout.ADDRESS, 0).reinterpret(8L * count);
            MemorySegment kept = arena.allocate(ValueLayout.JAVA_LONG, Math.max(1, count));
            int n = 0;
            for (int i = 0; i < count; i++) {
                long atom = list.getAtIndex(ValueLayout.JAVA_LONG, i);
                if (takeFocus == 0L || atom != takeFocus) {
                    kept.setAtIndex(ValueLayout.JAVA_LONG, n++, atom);
                }
            }
            int ignored = (int) free.invokeExact(listOut.get(ValueLayout.ADDRESS, 0));
            if (n == count) {
                return "WM_TAKE_FOCUS not advertised";
            }
            ignored = (int) set.invokeExact(dpy, xwindow, kept, n);
            ignored = (int) flush.invokeExact(dpy);
            return "WM_TAKE_FOCUS removed";
        } catch (Throwable t) {
            System.out.println("[unified_test_background] X11 protocol call failed: " + t);
            return "WM_TAKE_FOCUS call failed";
        }
    }
}
