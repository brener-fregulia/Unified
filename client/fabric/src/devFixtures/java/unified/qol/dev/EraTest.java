package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import com.terraformersmc.modmenu.gui.widget.entries.ModListEntry;
import java.util.UUID;
import net.fabricmc.fabric.mixin.client.gametest.input.KeyboardHandlerAccessor;
import net.minecraft.SharedConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import unified.test.era.TestEra;

/** What the scenarios ask of Minecraft in a form that differs between releases (version adapter). */
final class EraTest {
    static final int SHIFT = InputConstants.MOD_SHIFT;
    static final int CONTROL = InputConstants.MOD_CONTROL;

    private EraTest() {
    }

    /** A key event with modifier keys: Fabric's test input sends none. */
    static void key(Minecraft mc, int key, int code, int modifiers, int action) {
        ((KeyboardHandlerAccessor) mc.keyboardHandler).invokeKeyPress(mc.getWindow().handle(), action,
                TestEra.key(key, code, modifiers));
    }

    /** The members of {@code pack.mcmeta} that say a test pack is for this Minecraft. */
    static String packFormat() {
        PackFormat format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
        String version = "[" + format.major() + ", " + format.minor() + "]";
        return "\"min_format\": " + version + ", \"max_format\": " + version;
    }

    static EntityReference<LivingEntity> owner(UUID id) {
        return EntityReference.of(id);
    }

    static ChatScreen chat() {
        return new ChatScreen("", false);
    }

    /** The middle of a Mod Menu row, in window pixels. */
    static double[] rowCenter(Minecraft mc, ModListWidget list, ModListEntry entry) {
        int scale = mc.getWindow().getGuiScale();
        return new double[] {(entry.getX() + entry.getWidth() / 2.0) * scale,
                (entry.getY() + entry.getHeight() / 2.0) * scale};
    }

    /** A group of mappings this test mod creates itself, so the Keyboard Map finds this mod as their creator. */
    record Group(KeyMapping.Category category) {
        static Group of(String namespace, String path) {
            return new Group(KeyMapping.Category.register(Identifier.fromNamespaceAndPath(namespace, path)));
        }

        KeyMapping key(String name, InputConstants.Type type, int code) {
            return new KeyMapping(name, type, code, category);
        }
    }
}
