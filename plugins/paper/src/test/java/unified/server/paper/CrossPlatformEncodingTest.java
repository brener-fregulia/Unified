package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import unified.protocol.Revision;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.server.Extracted;

/**
 * The Paper provider produces the protocol's interoperability vectors ({@code vectors-v1.txt}, shared with the
 * library and the Fabric companion) byte for byte, with the same revision rule, so a client cannot tell the platforms
 * apart by their answers.
 */
class CrossPlatformEncodingTest {
    private static Map<String, String> vectors() throws IOException {
        try (InputStream in = CrossPlatformEncodingTest.class.getResourceAsStream("/unified/protocol/vectors-v1.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> l.startsWith("valid "))
                    .map(l -> l.split(" "))
                    .collect(Collectors.toMap(p -> p[1], p -> p[3]));
        }
    }

    @Test
    void coolingAndIdleAnswersMatchTheSharedVectors() throws IOException {
        Map<String, String> v = vectors();
        Extracted cooling = TrialSpawnerReader.of(true, 1_000, 1_600, false);
        assertArrayEquals(HexFormat.of().parseHex(v.get("cooldown_cooling")), cooling.data());
        assertArrayEquals(HexFormat.of().parseHex(v.get("cooldown_idle")), TrialSpawnerReader.of(false, 0, 0, false)
                .data());
    }

    @Test
    void revisionsFollowTheCapabilityRule() {
        assertEquals(TrialSpawnerCooldown.revision(true, 1_600, false), TrialSpawnerReader.of(true, 1_000, 1_600,
                false).revision());
        assertEquals(Revision.of(1_600 * 2 + 1), TrialSpawnerReader.of(true, 1_000, 1_600, true).revision());
        assertEquals(Revision.of(-1), TrialSpawnerReader.of(false, 0, 0, false).revision());
        assertEquals(TrialSpawnerReader.of(true, 1_000, 1_600, false).revision(),
                TrialSpawnerReader.of(true, 1_400, 1_600, false).revision(), "same cooldown, later reference tick");
    }

    @Test
    void anEndInThePastIsZeroRemainingNotNegative() {
        TrialSpawnerCooldown decoded = TrialSpawnerCooldown.decode(TrialSpawnerReader.of(true, 2_000, 1_600, false)
                .data());
        assertEquals(0, decoded.snapshot().remainingTicks());
    }

    @Test
    void theBundledCodecReadsEverySharedFrameVector() throws IOException {
        Map<String, String> v = vectors();
        assertInstanceOf(Message.Hello.class, Codec.decode(HexFormat.of().parseHex(v.get("hello_v1")),
                Direction.SERVERBOUND));
        assertInstanceOf(Message.Query.class, Codec.decode(HexFormat.of().parseHex(v.get("query_block")),
                Direction.SERVERBOUND));
        for (String name : List.of("welcome", "busy", "failure", "result_mixed", "version_mismatch")) {
            byte[] frame = HexFormat.of().parseHex(v.get(name));
            assertArrayEquals(frame, Codec.encode(Codec.decode(frame, Direction.CLIENTBOUND), Direction.CLIENTBOUND),
                    name);
        }
    }
}
