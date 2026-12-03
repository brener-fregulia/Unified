package unified.protocol.wire;

/**
 * Anything that carries one encoded protocol frame. Each Fabric mod (Unified: QoL, Unified Server Fabric) declares its
 * own Minecraft payload type implementing this interface, and both register the shared channel only if it is not yet
 * registered. In one process (singleplayer) the codec and the payload objects may therefore come from either mod;
 * handlers read frames through this interface, which exists once because Fabric loads a single copy of this nested
 * library. Plain Java: Paper does not use it.
 */
public interface FrameCarrier {
    /** The frame bytes, at most the direction's limit; a copy, never modified by readers. */
    byte[] frame();
}
