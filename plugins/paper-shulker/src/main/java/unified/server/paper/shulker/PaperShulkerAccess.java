package unified.server.paper.shulker;

import io.papermc.paper.ServerBuildInfo;
import java.util.Collections;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;
import unified.protocol.message.Message.SaAction;
import unified.protocol.message.Message.SaSpread;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.server.ShulkerDesk;
import unified.server.common.shulker.ShulkerEngine;

/**
 * Shulker Access on Paper (SA4, alternative A2 approved by the PO 2026-12-19): the one authoritative engine of
 * server/common ({@link ShulkerEngine}, its storage resolution and callback-free publication), attached to Paper's
 * players through CraftBukkit's {@code getHandle()}, with {@link PaperMenus} for what differs on Paper.
 *
 * <p><b>Qualification.</b> The engine reads and writes Minecraft's own inventory objects, so it runs only on a Paper
 * build whose classes were inspected and tested ({@link #QUALIFIED_BUILDS}); everywhere else {@link #incompatibility()}
 * says why and the plugin keeps Shulker Access off, offering nothing. Compilation against another build proves
 * nothing. Qualifying a build: docs/qa/sa4.md#qualifying-another-paper-build.
 *
 * <p>The public signatures here use the Paper API and the protocol only, so Unified Server Paper's API-only code can
 * call them; nothing of this package is loaded until {@link #attach} runs on a qualified build.
 */
public final class PaperShulkerAccess {
    /** The Bukkit permission for interactive Shulker Access (paper-plugin.yml: default false). */
    public static final String PERMISSION = "unified.shulker_access";
    /** The Minecraft release of the qualified builds. */
    public static final String MINECRAFT = "26.3";
    /** Paper 26.3 builds whose classes this adapter was qualified on, one by one: never a range (docs/qa/sa4.md). */
    public static final SortedSet<Integer> QUALIFIED_BUILDS =
            Collections.unmodifiableSortedSet(new TreeSet<>(List.of(273, 277, 278)));

    private final PaperMenus menus;
    private final ShulkerEngine engine;
    private final Backend backend;

    private PaperShulkerAccess(PaperMenus menus, ShulkerEngine engine) {
        this.menus = menus;
        this.engine = engine;
        this.backend = new Backend();
    }

    /** Why Shulker Access cannot run on this server, or {@code null} when the running build is qualified. */
    public static String incompatibility() {
        return incompatibility(ServerBuildInfo.buildInfo());
    }

    /** {@link #incompatibility()} for {@code info}: brand, Minecraft release and exact build. API only. */
    public static String incompatibility(ServerBuildInfo info) {
        if (!info.brandId().equals(ServerBuildInfo.BRAND_PAPER_ID)) {
            return "not Paper (" + info.brandName() + "); only qualified Paper builds are supported";
        }
        if (!MINECRAFT.equals(info.minecraftVersionId())) {
            return "Minecraft " + info.minecraftVersionId() + " is not qualified (only " + MINECRAFT + ")";
        }
        var build = info.buildNumber();
        if (build.isEmpty() || !QUALIFIED_BUILDS.contains(build.getAsInt())) {
            return "Paper " + MINECRAFT + " build " + (build.isEmpty() ? "unknown" : build.getAsInt())
                    + " is not qualified (qualified: " + QUALIFIED_BUILDS + ")";
        }
        return null;
    }

    /**
     * Attaches the engine on a qualified build: registers {@link PaperMenus}' listeners with {@code owner} and returns
     * the access whose {@link #backend()} the companion endpoint offers. {@code policy} is the live provider switch;
     * the permission is checked on every frame and every tick.
     *
     * @throws IllegalStateException when {@link #incompatibility()} is not null or the storage primitives are missing
     */
    public static PaperShulkerAccess attach(Plugin owner, Logger log, BooleanSupplier policy) {
        String reason = incompatibility();
        if (reason != null) throw new IllegalStateException(reason);
        if (!ShulkerEngine.storageAvailable()) {
            throw new IllegalStateException("the inventory storage of this build differs from the qualified one");
        }
        PaperMenus menus = new PaperMenus();
        ShulkerEngine engine = new ShulkerEngine(player -> policy.getAsBoolean()
                && player.getBukkitEntity().hasPermission(PERMISSION), log, true, menus);
        owner.getServer().getPluginManager().registerEvents(menus, owner);
        return new PaperShulkerAccess(menus, engine);
    }

    /** What the companion endpoint attaches ({@code CompanionEndpoint.attachShulkerAccess}). */
    public ShulkerDesk.Backend<Player> backend() {
        return backend;
    }

    /** Detaching: unregisters the listeners and removes every menu listener; call after the endpoint detached it. */
    public void close() {
        HandlerList.unregisterAll(menus);
        menus.close();
    }

    private static ServerPlayer handle(Player player) {
        return ((CraftPlayer) player).getHandle();
    }

    /** The protocol's backend for Bukkit players: every call goes to the one engine. */
    private final class Backend implements ShulkerDesk.Backend<Player> {
        @Override
        public boolean allowed(Player player) {
            return player.isOnline() && engine.allowed(handle(player));
        }

        @Override
        public boolean observations() {
            return engine.observations();
        }

        @Override
        public boolean singleTransfers() {
            return engine.singleTransfers();
        }

        @Override
        public boolean playerSwaps() {
            return engine.playerSwaps();
        }

        @Override
        public boolean spreads() {
            return engine.spreads();
        }

        @Override
        public boolean current(Player player, Object binding) {
            return engine.current(handle(player), binding);
        }

        @Override
        public ShulkerDesk.Issue issue(Player player, SaStateRequest request) {
            return engine.issue(handle(player), request);
        }

        @Override
        public ShulkerDesk.Outcome apply(Player player, Object binding, SaAction action) {
            return engine.apply(handle(player), binding, action);
        }

        @Override
        public ShulkerDesk.Outcome spread(Player player, Object binding, SaSpread spread) {
            return engine.spread(handle(player), binding, spread);
        }
    }
}
