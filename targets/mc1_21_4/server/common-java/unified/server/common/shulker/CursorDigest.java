package unified.server.common.shulker;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;
import java.util.zip.CRC32C;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The cursor binding of Shulker Access (shulker-access-protocol-v1-draft.md §4.2). Vanilla sends the cursor
 * ({@code ClientboundSetCursorItemPacket}) without advancing the menu's state id, so the state id alone does not prove
 * the client saw the server's cursor. Both sides fold the item, the count and a hash of every changed component into one
 * int, in a fixed order. Vanilla hashes components only since 1.21.5, so before it this class does: CRC32C, as vanilla's
 * own, over the component's saved form as text, whose keys vanilla sorts and whose numbers carry their type. Both sides
 * of a connection run the same Minecraft version, so they always agree on the method.
 */
public final class CursorDigest {
    private CursorDigest() {
    }

    /** The digest of {@code stack}; 0 for an empty stack. */
    public static int of(ItemStack stack, ToIntFunction<TypedDataComponent<?>> hashes) {
        if (stack.isEmpty()) {
            return 0;
        }
        int h = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().hashCode();
        h = h * 31 + stack.getCount();
        List<String[]> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        for (Map.Entry<DataComponentType<?>, Optional<?>> e : stack.getComponentsPatch().entrySet()) {
            if (e.getValue().isPresent()) {
                added.add(new String[] {key(e.getKey()), Integer.toString(hashes.applyAsInt(
                        TypedDataComponent.createUnchecked(e.getKey(), e.getValue().get())))});
            } else {
                removed.add(key(e.getKey()));
            }
        }
        added.sort((a, b) -> a[0].compareTo(b[0]));
        for (String[] e : added) {
            h = h * 31 + e[0].hashCode();
            h = h * 31 + Integer.parseInt(e[1]);
        }
        removed.sort(String::compareTo);
        for (String r : removed) {
            h = h * 31 + ~r.hashCode();
        }
        return h == 0 ? 1 : h; // 0 means empty
    }

    private static String key(DataComponentType<?> type) {
        return String.valueOf(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type));
    }

    /** The server's component hashes for {@code player}. */
    public static ToIntFunction<TypedDataComponent<?>> server(ServerPlayer player) {
        return with(player.registryAccess());
    }

    /** The component hashes under these registries, the same on both sides of a connection. */
    public static ToIntFunction<TypedDataComponent<?>> with(RegistryAccess registries) {
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        return component -> {
            CRC32C crc = new CRC32C();
            crc.update(component.encodeValue(ops)
                    .getOrThrow(message -> new IllegalArgumentException("cannot hash " + component + ": " + message))
                    .getAsString().getBytes(StandardCharsets.UTF_8));
            return (int) crc.getValue();
        };
    }
}
