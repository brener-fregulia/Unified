import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Loads the spike JAR as an automatic named module in a child {@link ModuleLayer}, the way NeoForge's FML 12 loads
 * mods (FMLLoader, ModuleClassLoader), and opens the bridge from there. Must run from the class path (unnamed module)
 * with the spike JAR NOT on the class path.
 *
 * <pre>java [flags] -cp build/probe LayerProbe &lt;spike.jar&gt; &lt;library&gt; plain|controller</pre>
 *
 * "controller" calls {@link ModuleLayer.Controller#enableNativeAccess(Module)} for the spike module, which a loader
 * could do for its mods; "plain" does not.
 */
public final class LayerProbe {
    public static void main(String[] args) throws Exception {
        Path jar = Path.of(args[0]);
        Path library = Path.of(args[1]);
        boolean controller = args[2].equals("controller");
        Configuration configuration = ModuleLayer.boot().configuration()
            .resolve(ModuleFinder.of(jar), ModuleFinder.of(), Set.of("unified.spike"));
        ModuleLayer.Controller layer = ModuleLayer.defineModulesWithOneLoader(
            configuration, List.of(ModuleLayer.boot()), ClassLoader.getSystemClassLoader());
        Module module = layer.layer().findModule("unified.spike").orElseThrow();
        if (controller) {
            layer.enableNativeAccess(module);
        }
        Class<?> bridge = Class.forName("unified.spike.nativeffm.NativeBridge", true, module.getClassLoader());
        Object load = bridge.getMethod("open", Path.class).invoke(null, library);
        System.out.println("module " + module.getName() + " (named: " + module.isNamed() + ", native access: "
            + module.isNativeAccessEnabled() + ") -> " + load.getClass().getSimpleName()
            + (load.toString().contains("denied") ? " (native access denied)" : ""));
        if (load.getClass().getSimpleName().equals("Loaded")) {
            ((AutoCloseable) load.getClass().getMethod("bridge").invoke(load)).close();
        }
    }
}
