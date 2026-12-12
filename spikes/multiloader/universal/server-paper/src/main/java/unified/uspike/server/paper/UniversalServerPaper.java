package unified.uspike.server.paper;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import unified.uspike.server.ServerCore;

/** Paper's only entry into the universal server: the main class named in paper-plugin.yml (load: POSTWORLD). */
public final class UniversalServerPaper extends JavaPlugin {
    static {
        System.setProperty("unified_userver.adapter.paper", "initialized");
    }

    @Override
    public void onEnable() {
        String mc = Bukkit.getMinecraftVersion();
        ServerCore.start("paper", UniversalServerPaper.class, getDataPath(), mc, "server");
        ServerCore.serverStarted(mc, Bukkit.getWorlds().size(), Bukkit.getMaxPlayers());
        // R4-S0 isolation probes: the extracted library is visible to this plugin only, and the JAR's foreign
        // adapters cannot link here (their loaders' APIs are absent).
        ServerCore.observe("isolation.plugin_sees_shared", visible("unified.uspike.shared.SharedCopy",
                UniversalServerPaper.class.getClassLoader()));
        ServerCore.observe("isolation.server_sees_shared", visible("unified.uspike.shared.SharedCopy",
                Bukkit.class.getClassLoader()));
        ServerCore.observe("isolation.server_sees_plugin", visible(UniversalServerPaper.class.getName(),
                Bukkit.class.getClassLoader()));
        ServerCore.observe("isolation.fabric_loader_present", visible("net.fabricmc.api.ModInitializer",
                UniversalServerPaper.class.getClassLoader()));
        ServerCore.observe("isolation.neoforge_present", visible("net.neoforged.fml.common.Mod",
                UniversalServerPaper.class.getClassLoader()));
        ServerCore.observe("isolation.mixin_present", visible("org.spongepowered.asm.mixin.Mixin",
                UniversalServerPaper.class.getClassLoader()));
    }

    private static String visible(String name, ClassLoader loader) {
        try {
            Class.forName(name, false, loader);
            return "true";
        } catch (ClassNotFoundException | LinkageError e) {
            return "false";
        }
    }

    @Override
    public void onDisable() {
        ServerCore.serverStopping();
        ServerCore.shutdown();
    }
}
