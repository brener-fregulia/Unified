package net.fabricmc.fabric.api.entity;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;

/** Facade over NeoForge's fake player. */
public class FakePlayer extends net.neoforged.neoforge.common.util.FakePlayer {
    private static final GameProfile DEFAULT =
            new GameProfile(UUID.fromString("41c82c87-7afb-4024-ba57-13d2c99cae77"), "[Minecraft]");

    protected FakePlayer(ServerLevel level, GameProfile profile) {
        super(level, profile);
    }

    public static FakePlayer get(ServerLevel level) {
        return get(level, DEFAULT);
    }

    public static FakePlayer get(ServerLevel level, GameProfile profile) {
        return new FakePlayer(level, profile);
    }
}
