package unified.test.background;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/** The X11 hints that keep a test window from ever being activated (BackgroundWindow; AT4, SA4.1). */
public final class X11Window {
    private X11Window() {
    }

    /** Sets {@code _NET_WM_USER_TIME = 0} before the window is mapped. */
    public static boolean noActivationOnMap(long display, long xwindow) {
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
    public static String noTakeFocus(long display, long xwindow) {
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

    /** Tells the window manager the window wants no keyboard input: {@code WM_HINTS.input = False}. */
    public static String noInput(long display, long xwindow) {
        try (Arena arena = Arena.ofConfined()) {
            Linker linker = Linker.nativeLinker();
            SymbolLookup x11 = SymbolLookup.libraryLookup("libX11.so.6", arena);
            MethodHandle set = linker.downcallHandle(x11.find("XSetWMHints").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG,
                            ValueLayout.ADDRESS));
            MethodHandle flush = linker.downcallHandle(x11.find("XFlush").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            MemorySegment dpy = MemorySegment.ofAddress(display);
            // XWMHints: long flags, int input, int initial_state, then pixmap and window fields left at zero (56 bytes).
            MemorySegment hints = arena.allocate(56, 8);
            hints.set(ValueLayout.JAVA_LONG, 0, 3L); // InputHint | StateHint
            hints.set(ValueLayout.JAVA_INT, 8, 0);   // input = False
            hints.set(ValueLayout.JAVA_INT, 12, 1);  // NormalState
            int ignored = (int) set.invokeExact(dpy, xwindow, hints);
            ignored = (int) flush.invokeExact(dpy);
            return "WM_HINTS input off";
        } catch (Throwable t) {
            System.out.println("[unified_test_background] X11 hints call failed: " + t);
            return "WM_HINTS call failed";
        }
    }
}
