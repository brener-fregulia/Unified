package unified.mv1probe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SoundInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.mv1probe.mixin.SoundEngineInvoker;
import unified.mv1probe.mixin.SoundManagerAccessor;

/**
 * The Minecraft-facing part of the MV1 anchor probe, run once on the first title screen: the configuration round
 * trip, then Sound Control's factor measured through the per-era volume Mixin without playing any sound. Writes the
 * report and closes the game when {@code -Dunified_mv1probe.autoExit=true}.
 */
public final class Probe {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_mv1probe");
    private static int titleTicks;
    private static boolean done;

    private Probe() {
    }

    public static void onTitleScreen() {
        // Wait for the title screen to render before capturing the framebuffer.
        if (done || ++titleTicks < 60) {
            return;
        }
        done = true;
        boolean pass = false;
        try {
            ProbeCore.put("title_screen", "reached");
            boolean config = ProbeCore.configurationRoundTrip();
            boolean sound = soundFactor();
            pass = config && sound;
        } catch (RuntimeException | LinkageError e) {
            LOGGER.error("MV1 probe failed", e);
            ProbeCore.put("error", e.getClass().getName() + ": " + e.getMessage());
        }
        try {
            ProbeCore.writeReport(pass);
        } catch (java.io.IOException e) {
            LOGGER.error("MV1 probe report could not be written", e);
        }
        LOGGER.info("MV1 probe finished: {}", pass ? "PASS" : "FAIL");
        if (Boolean.getBoolean("unified_mv1probe.autoExit")) {
            Minecraft minecraft = Minecraft.getInstance();
            Screenshot.grab(minecraft.gameDirectory, EraFramebuffer.main(minecraft),
                    message -> minecraft.execute(minecraft::stop));
        }
    }

    /** Volume of the UI click without rules and with the seeded 40 % rule; no sound is played. */
    private static boolean soundFactor() {
        Minecraft minecraft = Minecraft.getInstance();
        SoundInstance click = EraSounds.resolvedClick(minecraft);
        SoundEngineInvoker engine = (SoundEngineInvoker) ((SoundManagerAccessor) minecraft.getSoundManager())
                .unified_mv1probe$soundEngine();
        float withRules = engine.unified_mv1probe$calculateVolume(click);
        ProbeCore.clearRules();
        float vanilla = engine.unified_mv1probe$calculateVolume(click);
        ProbeCore.put("sound.id", SoundIds.of(click));
        ProbeCore.put("sound.vanilla", vanilla);
        ProbeCore.put("sound.with_rule", withRules);
        return vanilla > 0 && Math.abs(withRules - vanilla * 0.4F) < 1e-4F;
    }
}
