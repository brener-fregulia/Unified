package unified.test.background;

import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.APIUtil;

/**
 * The X11 hints that keep a test window from ever being activated, as tests/background-window's class of the same name
 * sets them. Through LWJGL instead of java.lang.foreign, which Java 21 (Minecraft 1.21.11) has only as a preview.
 * 64-bit Linux: a C long and a pointer are both a Java long.
 */
public final class X11Window {
    private static final int XA_CARDINAL = 6;

    private X11Window() {
    }

    /** Sets {@code _NET_WM_USER_TIME = 0} before the window is mapped. */
    public static boolean noActivationOnMap(long display, long xwindow) {
        try (SharedLibrary x11 = library(); MemoryStack stack = MemoryStack.stackPush()) {
            long atom = JNI.invokePPP(display, MemoryUtil.memAddress(stack.ASCII("_NET_WM_USER_TIME")), 0,
                    call(x11, "XInternAtom"));
            // XTextProperty: value, encoding (the property's type), int format, item count. Format 32 is an array of
            // C longs. XSetTextProperty replaces the property with exactly these.
            long text = stack.ncalloc(8, 1, 32);
            MemoryUtil.memPutAddress(text, stack.ncalloc(8, 1, 8));
            MemoryUtil.memPutLong(text + 8, XA_CARDINAL);
            MemoryUtil.memPutInt(text + 16, 32);
            MemoryUtil.memPutLong(text + 24, 1);
            JNI.invokePPPPI(display, xwindow, text, atom, call(x11, "XSetTextProperty"));
            JNI.invokePI(display, call(x11, "XFlush"));
            return atom != 0L;
        } catch (RuntimeException | LinkageError e) {
            System.out.println("[unified_test_background] X11 call failed: " + e);
            return false;
        }
    }

    /** Removes {@code WM_TAKE_FOCUS} from the window's {@code WM_PROTOCOLS}, keeping every other protocol. */
    public static String noTakeFocus(long display, long xwindow) {
        try (SharedLibrary x11 = library(); MemoryStack stack = MemoryStack.stackPush()) {
            long takeFocus = JNI.invokePPP(display, MemoryUtil.memAddress(stack.ASCII("WM_TAKE_FOCUS")), 1,
                    call(x11, "XInternAtom"));
            long listOut = stack.ncalloc(8, 1, 8);
            long countOut = stack.ncalloc(4, 1, 4);
            if (JNI.invokePPPPI(display, xwindow, listOut, countOut, call(x11, "XGetWMProtocols")) == 0) {
                return "WM_PROTOCOLS unreadable";
            }
            int count = MemoryUtil.memGetInt(countOut);
            long list = MemoryUtil.memGetAddress(listOut);
            long kept = stack.ncalloc(8, Math.max(1, count), 8);
            int n = 0;
            for (int i = 0; i < count; i++) {
                long atom = MemoryUtil.memGetLong(list + 8L * i);
                if (takeFocus == 0L || atom != takeFocus) {
                    MemoryUtil.memPutLong(kept + 8L * n++, atom);
                }
            }
            JNI.invokePI(list, call(x11, "XFree"));
            if (n == count) {
                return "WM_TAKE_FOCUS not advertised";
            }
            JNI.invokePPPI(display, xwindow, kept, n, call(x11, "XSetWMProtocols"));
            JNI.invokePI(display, call(x11, "XFlush"));
            return "WM_TAKE_FOCUS removed";
        } catch (RuntimeException | LinkageError e) {
            System.out.println("[unified_test_background] X11 protocol call failed: " + e);
            return "WM_TAKE_FOCUS call failed";
        }
    }

    /** Tells the window manager the window wants no keyboard input: {@code WM_HINTS.input = False}. */
    public static String noInput(long display, long xwindow) {
        try (SharedLibrary x11 = library(); MemoryStack stack = MemoryStack.stackPush()) {
            // XWMHints: long flags, int input, int initial_state, then pixmap and window fields left at zero (56 bytes).
            long hints = stack.ncalloc(8, 1, 56);
            MemoryUtil.memPutLong(hints, 3L);     // InputHint | StateHint
            MemoryUtil.memPutInt(hints + 8, 0);   // input = False
            MemoryUtil.memPutInt(hints + 12, 1);  // NormalState
            JNI.invokePPPI(display, xwindow, hints, call(x11, "XSetWMHints"));
            JNI.invokePI(display, call(x11, "XFlush"));
            return "WM_HINTS input off";
        } catch (RuntimeException | LinkageError e) {
            System.out.println("[unified_test_background] X11 hints call failed: " + e);
            return "WM_HINTS call failed";
        }
    }

    private static SharedLibrary library() {
        return APIUtil.apiCreateLibrary("libX11.so.6");
    }

    private static long call(SharedLibrary library, String name) {
        long address = library.getFunctionAddress(name);
        if (address == 0L) {
            throw new IllegalStateException("libX11 has no " + name);
        }
        return address;
    }
}
