package unified.qol.feature.chatheads;

import static com.mojang.brigadier.builder.LiteralArgumentBuilder.literal;
import static com.mojang.brigadier.builder.RequiredArgumentBuilder.argument;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.StringRange;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import org.junit.jupiter.api.Test;

class SuggestionHeadsTest {
    @Test
    void rejectAmbiguityAndNonNames() {
        var player = profile("Alex");
        assertEquals(Map.of("Alex", player), SuggestionHeads.uniqueProfiles(List.of(player,
                profile("Steve"), profile("steve"), profile("STEVE"), profile("@s"), profile("minecraft:stone"))));
        assertTrue(SuggestionHeads.uniqueProfiles(List.of(player, profile("Alex"))).isEmpty());
    }

    private static GameProfile profile(String name) {
        return new GameProfile(UUID.randomUUID(), name);
    }

    @Test
    void customCommandsNeedTypedUnambiguousSlotsAndWholeArgumentRanges() {
        var dispatcher = new CommandDispatcher<>();
        dispatcher.register(literal("visit").then(argument("who", EntityArgument.players()))
                .then(argument("point", Vec3Argument.vec3())));
        dispatcher.register(literal("alias").then(argument("who", GameProfileArgument.gameProfile())));
        dispatcher.register(literal("plain").then(argument("who", StringArgumentType.word())));
        dispatcher.register(literal("mixed").then(argument("who", EntityArgument.players()))
                .then(argument("item", StringArgumentType.word())));
        var slot = StringRange.at(6);
        assertTrue(SuggestionHeads.playerSlot(dispatcher.parse("visit ", this), slot));
        assertTrue(SuggestionHeads.playerSlot(dispatcher.parse("alias ", this), slot));
        assertFalse(SuggestionHeads.playerSlot(dispatcher.parse("plain ", this), slot));
        assertFalse(SuggestionHeads.playerSlot(dispatcher.parse("mixed ", this), slot));
        assertFalse(SuggestionHeads.playerSlot(dispatcher.parse("visit ", this), StringRange.between(5, 6)));
        assertFalse(SuggestionHeads.playerSlot(null, slot));
    }
}
