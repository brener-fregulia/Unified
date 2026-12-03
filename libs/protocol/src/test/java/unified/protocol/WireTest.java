package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import unified.protocol.ProtocolException.Reason;
import unified.protocol.wire.WireReader;
import unified.protocol.wire.WireWriter;

class WireTest {
    private static byte[] varint(int value) {
        return new WireWriter(5).varint(value).toByteArray();
    }

    @Test
    void varintsAreMinimalAndMatchMinecraftLayout() {
        assertEquals("00", HexFormat.of().formatHex(varint(0)));
        assertEquals("7f", HexFormat.of().formatHex(varint(127)));
        assertEquals("8001", HexFormat.of().formatHex(varint(128)));
        assertEquals("ac02", HexFormat.of().formatHex(varint(300)));
        assertEquals("ffffffff07", HexFormat.of().formatHex(varint(Integer.MAX_VALUE)));
        for (int value : new int[] {0, 1, 127, 128, 16_383, 16_384, 2_097_151, 2_097_152, Integer.MAX_VALUE}) {
            WireReader in = new WireReader(varint(value));
            assertEquals(value, in.varint());
            in.end();
        }
        assertEquals(Reason.BAD_VARINT, assertThrows(ProtocolException.class, () -> varint(-1)).reason());
    }

    @Test
    void fixedWidthValuesAreBigEndianLikeFriendlyByteBuf() {
        UUID id = UUID.fromString("00112233-4455-6677-8899-aabbccddeeff");
        byte[] bytes = new WireWriter(32).i32(-2).i64(1L).uuid(id).toByteArray();
        assertEquals("fffffffe" + "0000000000000001" + "00112233445566778899aabbccddeeff",
                HexFormat.of().formatHex(bytes));
        WireReader in = new WireReader(bytes);
        assertEquals(-2, in.i32());
        assertEquals(1L, in.i64());
        assertEquals(id, in.uuid());
    }

    @Test
    void stringsUseUtf8ByteLengths() {
        byte[] bytes = new WireWriter(16).string("F♯", 8).toByteArray();
        assertArrayEquals(new byte[] {4, 'F', (byte) 0xE2, (byte) 0x99, (byte) 0xAF}, bytes);
        assertEquals("F♯", new WireReader(bytes).string(8));
        assertEquals(Reason.BAD_LENGTH,
                assertThrows(ProtocolException.class, () -> new WireWriter(16).string("F♯", 3)).reason());
    }

    @Test
    void writerGrowsOnDemandUpToItsLimit() {
        int limit = ProtocolLimits.MAX_CLIENTBOUND_FRAME;
        WireWriter out = new WireWriter(limit);
        byte[] chunk = new byte[100];
        java.util.Arrays.fill(chunk, (byte) 7);
        for (int i = 0; i < 40; i++) {
            out.bytes(chunk, 100); // 101 bytes each, crossing every growth step
        }
        for (int i = 1; out.size() < limit; i++) {
            out.u8(i & 0xFF);
        }
        assertEquals(limit, out.size(), "filled exactly to the limit");
        byte[] bytes = out.toByteArray();
        assertEquals(100, bytes[0]);
        assertEquals(7, bytes[100]);
        assertEquals((byte) (limit - 4040), bytes[limit - 1]);
        assertEquals(Reason.TOO_LARGE, assertThrows(ProtocolException.class, () -> out.u8(0)).reason());
    }

    @Test
    void writerNeverGrowsPastItsLimit() {
        WireWriter out = new WireWriter(3);
        out.u8(1).u8(2).u8(3);
        assertEquals(Reason.TOO_LARGE, assertThrows(ProtocolException.class, () -> out.u8(4)).reason());
        assertEquals(Reason.TOO_LARGE, assertThrows(ProtocolException.class,
                () -> new WireWriter(4).i64(0)).reason());
    }

    @Test
    void hostileLengthsAndCountsAreRejectedBeforeAllocating() {
        byte[] maxLength = varint(Integer.MAX_VALUE);
        assertEquals(Reason.BAD_LENGTH,
                assertThrows(ProtocolException.class, () -> new WireReader(maxLength).bytes(448)).reason());
        // within the maximum but beyond the bytes present
        assertEquals(Reason.TRUNCATED,
                assertThrows(ProtocolException.class, () -> new WireReader(varint(400)).bytes(448)).reason());
        assertEquals(Reason.TOO_MANY,
                assertThrows(ProtocolException.class, () -> new WireReader(varint(1_000_000)).count(8, 1)).reason());
        assertEquals(Reason.TRUNCATED,
                assertThrows(ProtocolException.class, () -> new WireReader(varint(8)).count(8, 2)).reason());
    }

    @Test
    void booleansAreZeroOrOne() {
        assertEquals(Reason.BAD_ENUM,
                assertThrows(ProtocolException.class, () -> new WireReader(new byte[] {2}).bool()).reason());
    }

    @Test
    void identifiersFollowMinecraftCharacterRules() {
        assertEquals("unified:trial_spawner_cooldown", Capabilities.TRIAL_SPAWNER_COOLDOWN.toString());
        assertEquals(NamespacedId.of("minecraft", "textures/block.png"),
                NamespacedId.parse("minecraft:textures/block.png"));
        for (String bad : new String[] {"", ":path", "ns:", "noColon", "NS:path", "ns:Path", "n/s:path", "ns:pa th",
                "ns:" + "a".repeat(62)}) {
            assertEquals(Reason.BAD_ID, assertThrows(ProtocolException.class, () -> NamespacedId.parse(bad)).reason(),
                    bad);
        }
        NamespacedId.parse("ns:" + "a".repeat(61)); // exactly 64 bytes
    }
}
