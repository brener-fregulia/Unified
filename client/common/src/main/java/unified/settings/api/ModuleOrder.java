package unified.settings.api;

/** The approved module order (Q-US5). */
public final class ModuleOrder {
    public static final int QOL = 10;
    public static final int OPTIMIZATIONS = 20;
    /** Unified Server (SC9.3): after Optimizations, before a future Graphics module. */
    public static final int SERVER = 25;
    public static final int GRAPHICS = 30;

    private ModuleOrder() {
    }
}
