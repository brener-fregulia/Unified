package unified.test.background;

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
            result = (X11Window.noActivationOnMap(display, xwindow) ? "_NET_WM_USER_TIME=0 set" : "X11 call failed") + ", "
                    + X11Window.noTakeFocus(display, xwindow);
        } else {
            result = "not an X11 window: no activation hint available";
        }
        if (show) {
            SDLVideo.SDL_ShowWindow(window);
        }
        System.out.println("[unified_test_background] test window not focusable, " + result + " (AT4)");
    }
}
