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
    }

    @Override
    public void onDisable() {
        ServerCore.serverStopping();
        ServerCore.shutdown();
    }
}
