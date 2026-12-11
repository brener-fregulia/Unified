import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import unified.protocol.*;
import unified.protocol.capability.*;
import unified.protocol.message.*;
import unified.protocol.negotiation.*;

public class Sc9dExperiments {
    public static void main(String[] a) throws Exception {
        // E1: V1 negotiation picks the highest common version; disjoint ranges give 0 (VERSION_MISMATCH).
        System.out.println("E1 choose [1,2]x[1,1]=" + Negotiation.chooseProtocol(1, 2, 1, 1)
                + " [1,2]x[1,2]=" + Negotiation.chooseProtocol(1, 2, 1, 2)
                + " [2,3]x[1,1]=" + Negotiation.chooseProtocol(2, 3, 1, 1)
                + " [1,1]x[1,3]=" + Negotiation.chooseProtocol(1, 1, 1, 3));
        // E2: a WELCOME advertising one capability under two schemas cannot be built or decoded in V1.
        Grant s1 = ShulkerBoxSummary.GRANT;
        Grant s2 = new Grant(s1.id(), 2, s1.kind());
        try {
            new Message.Welcome(1, 7L, List.of(s1, s2), new ServerLimits(4, 8, 8));
            System.out.println("E2 duplicate-id WELCOME: accepted");
        } catch (ProtocolException e) {
            System.out.println("E2 duplicate-id WELCOME: rejected (" + e.reason() + ")");
        }
        // E3: a WELCOME with schema 2 only: a client that reads schema 1 keeps the session but not the capability.
        byte[] w = Codec.encode(new Message.Welcome(1, 7L, List.of(TrialSpawnerCooldown.GRANT, s2),
                new ServerLimits(4, 8, 8)), Direction.CLIENTBOUND);
        ClientHandshake h = new ClientHandshake(1, 1, Map.of(s1.id(), 1, TrialSpawnerCooldown.ID, 1),
                MonotonicClock.system());
        h.start(true);
        h.receive(Codec.decode(w, Direction.CLIENTBOUND));
        ClientSession cs = h.session().orElseThrow();
        System.out.println("E3 schema-2 grant: session=" + h.state() + " trial=" + cs.supports(TrialSpawnerCooldown.ID)
                + " shulker=" + cs.supports(s1.id()) + " welcomeBytes=" + w.length);
        // E4: unknown clientbound frame codes (a future V2 frame) are rejected by the V1 decoder, which the client logs and ignores.
        for (int code : new int[] {0x20, 0x30, 0x31}) {
            try {
                Codec.decode(new byte[] {(byte) code, 0}, Direction.CLIENTBOUND);
                System.out.println("E4 0x" + Integer.toHexString(code) + ": decoded");
            } catch (ProtocolException e) {
                System.out.println("E4 0x" + Integer.toHexString(code) + ": rejected " + e.reason());
            }
        }
        // E5: HELLO for a V2-capable client is still the 3-byte V1 frame; a V1 server answers WELCOME(1).
        byte[] hello = Codec.encode(new Message.Hello(1, 2), Direction.SERVERBOUND);
        Message.Hello parsed = (Message.Hello) Codec.decode(hello, Direction.SERVERBOUND);
        System.out.println("E5 HELLO(1,2) bytes=" + hello.length + " v1-server answer=" + Negotiation.answer(parsed,
                new ServerOffer(1, 1, List.of(TrialSpawnerCooldown.GRANT), new ServerLimits(4, 8, 8)), 9L).type());
        // E6: JDK-only Ed25519 detached signature over canonical manifest bytes; tampering and wrong key fail.
        KeyPairGenerator g = KeyPairGenerator.getInstance("Ed25519");
        KeyPair k = g.generateKeyPair(), other = g.generateKeyPair();
        byte[] manifest = "{\"schema\":1,\"sequence\":42,\"expires\":\"2027-01-11T00:00:00Z\",\"artifacts\":[]}"
                .getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(k.getPrivate());
        s.update(manifest);
        byte[] sig = s.sign();
        byte[] tampered = manifest.clone();
        tampered[tampered.length - 3] ^= 1;
        System.out.println("E6 sig=" + sig.length + "B pub=" + k.getPublic().getEncoded().length + "B valid="
                + verify(k.getPublic(), manifest, sig) + " tampered=" + verify(k.getPublic(), tampered, sig)
                + " otherKey=" + verify(other.getPublic(), manifest, sig));
        // E7: SHA-256 is in the JDK.
        System.out.println("E7 sha256 len=" + MessageDigest.getInstance("SHA-256").digest(manifest).length);
    }

    static boolean verify(PublicKey key, byte[] data, byte[] sig) throws Exception {
        Signature v = Signature.getInstance("Ed25519");
        v.initVerify(key);
        v.update(data);
        return v.verify(sig);
    }
}
