package unified.test.background;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeX11;

/**
 * The GLFW counterpart of tests/background-window (AT4, MV2.3): marks a freshly created, still hidden window as one the
 * window manager does not activate, then shows it. Minecraft chooses GLFW's X11 platform itself. Development only.
 */
public final class BackgroundWindow {
    public static final boolean ENABLED = !Boolean.getBoolean("unified.test.visible");

    private BackgroundWindow() {
    }

    /** Before the window is created: hidden, and neither created nor shown with focus. */
    public static void hints() {
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
    }

    public static void prepare(long window) {
        String result = "not an X11 window: no activation hint available";
        if (GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_X11) {
            long display = GLFWNativeX11.glfwGetX11Display();
            long xwindow = GLFWNativeX11.glfwGetX11Window(window);
            result = (X11Window.noActivationOnMap(display, xwindow) ? "_NET_WM_USER_TIME=0 set" : "X11 call failed")
                    + ", " + X11Window.noTakeFocus(display, xwindow) + ", " + X11Window.noInput(display, xwindow);
        }
        GLFW.glfwShowWindow(window);
        System.out.println("[unified_test_background] test window not focusable, " + result + " (AT4)");
    }
}
