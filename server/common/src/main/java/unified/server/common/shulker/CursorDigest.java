package unified.server.common.shulker;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedPatchMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HashOps;
import net.minecraft.world.item.ItemStack;

/**
 * The cursor binding of Shulker Access (shulker-access-protocol-v1-draft.md §4.2). Vanilla sends the cursor
 * ({@code ClientboundSetCursorItemPacket}) without advancing the menu's state id, so the state id alone does not prove
 * the client saw the server's cursor. Both sides fold the item, the count and vanilla's own per-component hashes (the
 * {@link HashedPatchMap} that vanilla click packets already compare) into one int, in a fixed order. The client uses
 * its connection's hash generator; the server builds the same one vanilla builds for its remote slots.
 */
public final class CursorDigest {
    private CursorDigest() {
    }

    /** The digest of {@code stack}; 0 for an empty stack. */
    public static int of(ItemStack stack, HashedPatchMap.HashGenerator hashes) {
        if (stack.isEmpty()) {
            return 0;
        }
        int h = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().hashCode();
        h = h * 31 + stack.getCount();
        HashedPatchMap patch = HashedPatchMap.create(stack.getComponentsPatch(), hashes);
        List<String[]> added = new ArrayList<>();
        for (Map.Entry<DataComponentType<?>, Integer> e : patch.addedComponents().entrySet()) {
            added.add(new String[] {key(e.getKey()), Integer.toString(e.getValue())});
        }
        added.sort((a, b) -> a[0].compareTo(b[0]));
        for (String[] e : added) {
            h = h * 31 + e[0].hashCode();
            h = h * 31 + Integer.parseInt(e[1]);
        }
        List<String> removed = new ArrayList<>();
        for (DataComponentType<?> type : patch.removedComponents()) {
            removed.add(key(type));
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

    /** The server's hash generator for {@code player}, as vanilla builds it for remote slots. */
    public static HashedPatchMap.HashGenerator server(ServerPlayer player) {
        var ops = player.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
        return component -> component.encodeValue(ops)
                .getOrThrow(message -> new IllegalArgumentException("cannot hash " + component + ": " + message))
                .asInt();
    }
}
