package unified.test.forge;

import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.fabricmc.fabric.impl.client.gametest.util.GameTestSyncPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.RegisterEvent;
import unified.client.forge.DevelopmentAdditions;
import unified.qol.dev.DevFixtures;
import unified.qol.dev.DevKeyMappings;
import unified.qol.dev.DevSearchItems;
import unified.qol.dev.DevStats;
import unified.qol.preview.PreviewFeatures;

/**
 * The start-up registrations of Fabric's client game tests and of the scenarios, through Forge's events, as
 * {@code tests/neoforge-gametest} does on NeoForge. Development only.
 */
@Mod("unified_forge_gametest")
public final class GameTests {
    private static final Channel<CustomPacketPayload> SYNC = ChannelBuilder.named(GameTestSyncPayload.TYPE.id())
            .networkProtocolVersion(1).optional().payloadChannel().play().bidirectional()
            .addMain(GameTestSyncPayload.TYPE, GameTestSyncPayload.CODEC.<RegistryFriendlyByteBuf>cast(),
                    (payload, context) -> ThreadingImpl.networkSyncReceived = true).build();

    private static RegisterKeyMappingsEvent keys;

    private boolean registered;

    public GameTests(FMLJavaModLoadingContext context) {
        if (System.getProperty("qol_unified.dev.scenario") != null) {
            DevelopmentAdditions.add("qol_unified:dev_features", new DevFixtures());
            DevelopmentAdditions.add("qol_unified:preview_features", new PreviewFeatures());
        }
        RegisterKeyMappingsEvent.BUS.addListener(event -> {
            ThreadingImpl.unsafeClientInstance = Minecraft.getInstance();
            if (System.getProperty("qol_unified.dev.scenario") != null) {
                keys = event;
                new DevKeyMappings().onInitializeClient();
                keys = null;
            }
        });
        // Every registry is open while Forge asks for the first one, as in a Fabric initializer.
        RegisterEvent.getBus(context.getModBusGroup()).addListener(event -> {
            if (!registered) {
                registered = true;
                for (ModInitializer initializer : List.of(new DevStats(), new DevSearchItems())) {
                    initializer.onInitialize();
                }
            }
        });
        CreativeModeTabEvents.install();
    }

    public static void registerKey(KeyMapping mapping) {
        keys.register(mapping);
    }

    public static void toServer(CustomPacketPayload payload) {
        SYNC.send(payload, PacketDistributor.SERVER.noArg());
    }

    public static void toPlayer(ServerPlayer player, CustomPacketPayload payload) {
        SYNC.send(payload, PacketDistributor.PLAYER.with(player));
    }
}
