package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import com.terraformersmc.modmenu.gui.widget.entries.ModListEntry;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;
import unified.test.era.TestEra;

/** What the scenarios ask of Minecraft in a form that differs between releases (1.21.8). */
final class EraTest {
    /** Whether the game tells its sound listeners about a sound of volume zero; it does from 1.21.6 on. */
    static final boolean TELLS_SILENT_SOUNDS = true;

    static final int SHIFT = GLFW.GLFW_MOD_SHIFT;
    static final int CONTROL = GLFW.GLFW_MOD_CONTROL;

    private EraTest() {
    }

    /** A skin as the settings previews report it (1.21.8: heads are drawn from the texture alone). */
    static String skin(String texture, String model) {
        return texture;
    }

    static void key(Minecraft mc, int key, int code, int modifiers, int action) {
        TestEra.key(mc, key, code, modifiers, action);
    }

    static String packFormat() {
        return "\"pack_format\": " + SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
    }

    static EntityReference<LivingEntity> owner(UUID id) {
        return new EntityReference<>(id);
    }

    static ChatScreen chat() {
        return new ChatScreen("");
    }

    /** The middle of a Mod Menu row, in window pixels. */
    static double[] rowCenter(Minecraft mc, ModListWidget list, ModListEntry entry) {
        int scale = (int) mc.getWindow().getGuiScale(); // a whole number
        int index = list.children().indexOf(entry);
        return new double[] {(list.getRowLeft() + list.getRowRight()) / 2.0 * scale,
                (list.getRowTop(index) + list.getRowBottom(index)) / 2.0 * scale};
    }

    /** A group of mappings this test mod creates itself, so the Keyboard Map finds this mod as their creator. */
    record Group(String category) {
        static Group of(String namespace, String path) {
            return new Group("key.category." + namespace + "." + path);
        }

        KeyMapping key(String name, InputConstants.Type type, int code) {
            return new KeyMapping(name, type, code, category);
        }
    }

    /** Plays the sound; whether the engine started it. */
    static boolean starts(net.minecraft.client.sounds.SoundManager sounds,
            net.minecraft.client.resources.sounds.SoundInstance sound) {
        return sounds.play(sound) == net.minecraft.client.sounds.SoundEngine.PlayResult.STARTED;
    }

    static void load(net.minecraft.world.entity.Entity entity, net.minecraft.nbt.CompoundTag tag) {
        entity.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING,
                entity.registryAccess(), tag));
    }

    static boolean overlap(net.minecraft.client.gui.navigation.ScreenRectangle a,
            net.minecraft.client.gui.navigation.ScreenRectangle b) {
        return a.intersects(b);
    }
}
