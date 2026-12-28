package unified.qol.feature.chatheads;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.SheetGlyphInfo;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * The font of one player's head: every character is the face and hat of the skin the player has now, eight pixels wide
 * like vanilla's later player glyph. {@code FontHeadsMixin} hands it to vanilla's text renderer for its private id.
 * Render thread only.
 */
public final class HeadFont extends FontSet {
    static final String CHARACTER = "\uE000";
    private static final String NAMESPACE = "unified_client";
    private static final String PREFIX = "head/";
    /** More players than chat, its history and the player list show at once; the least recently drawn goes first. */
    private static final int CAPACITY = 1024;
    private static final Map<ResourceLocation, Supplier<Supplier<ResourceLocation>>> SKINS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ResourceLocation, Supplier<Supplier<ResourceLocation>>> eldest) {
            if (size() <= CAPACITY) {
                return false;
            }
            FONTS.remove(eldest.getKey());
            return true;
        }
    };
    private static final Map<ResourceLocation, HeadFont> FONTS = new java.util.HashMap<>();

    private final Supplier<ResourceLocation> skin;
    private Glyph glyph;

    private HeadFont(ResourceLocation id, Supplier<ResourceLocation> skin) {
        super(Minecraft.getInstance().getTextureManager(), id);
        this.skin = skin;
    }

    /** The font's id; {@code skin} is asked for its source when the head is first drawn or measured. */
    static ResourceLocation of(String path, Supplier<Supplier<ResourceLocation>> skin) {
        var id = ResourceLocation.fromNamespaceAndPath(NAMESPACE, PREFIX + path);
        synchronized (SKINS) {
            SKINS.putIfAbsent(id, skin);
        }
        return id;
    }

    /** The head font with this id, or null: then vanilla looks the font up as always. */
    public static FontSet find(ResourceLocation id) {
        if (!NAMESPACE.equals(id.getNamespace()) || !id.getPath().startsWith(PREFIX)) {
            return null;
        }
        synchronized (SKINS) {
            var skin = SKINS.get(id);
            return skin == null ? null : FONTS.computeIfAbsent(id, i -> new HeadFont(i, skin.get()));
        }
    }

    static String skinForDevelopment(ResourceLocation id) {
        return find(id) instanceof HeadFont font ? font.skin.get().toString() : null;
    }

    @Override
    public GlyphInfo getGlyphInfo(int character, boolean filterFishyGlyphs) {
        return HeadInfo.INSTANCE;
    }

    @Override
    public BakedGlyph getGlyph(int character) {
        ResourceLocation now = skin.get();
        if (glyph == null || !glyph.skin.equals(now)) {
            glyph = new Glyph(now);
        }
        return glyph;
    }

    @Override
    public BakedGlyph getRandomGlyph(GlyphInfo info) {
        return getGlyph(0); // obfuscated text around it never scrambles a head
    }

    private enum HeadInfo implements GlyphInfo {
        INSTANCE;

        @Override
        public float getAdvance() {
            return 8;
        }

        @Override
        public BakedGlyph bake(Function<SheetGlyphInfo, BakedGlyph> stitcher) {
            throw new UnsupportedOperationException("a head is drawn from its skin"); // getGlyph never bakes
        }
    }

    /** The face, and over it the hat, both 8 × 8 of the skin's 64 × 64. */
    private static final class Glyph extends BakedGlyph {
        private final ResourceLocation skin;
        private final BakedGlyph hat;

        Glyph(ResourceLocation skin) {
            this(skin, GlyphRenderTypes.createForColorTexture(skin));
        }

        private Glyph(ResourceLocation skin, GlyphRenderTypes types) {
            super(types, null, 8 / 64f, 16 / 64f, 8 / 64f, 16 / 64f, 0, 8, -1, 7);
            this.skin = skin;
            this.hat = new BakedGlyph(types, null, 40 / 64f, 48 / 64f, 8 / 64f, 16 / 64f, 0, 8, -1, 7);
        }

        /** Asked for each time: the texture is another one after a resource reload. */
        @Override
        public GpuTextureView textureView() {
            return Minecraft.getInstance().getTextureManager().getTexture(skin).getTextureView();
        }

        @Override
        public void renderChar(GlyphInstance at, Matrix4f matrix, VertexConsumer vertices, int light, boolean gui) {
            if (at.shadowColor() != 0) { // under both layers, as vanilla's own player glyph
                both(new GlyphInstance(at.x() + at.shadowOffset(), at.y() + at.shadowOffset(), at.shadowColor(), 0, this,
                        at.style(), 0, 0), matrix, vertices, light, gui);
            }
            both(new GlyphInstance(at.x(), at.y(), at.color(), 0, this, at.style(), 0, 0), matrix, vertices, light, gui);
        }

        private void both(GlyphInstance at, Matrix4f matrix, VertexConsumer vertices, int light, boolean gui) {
            super.renderChar(at, matrix, vertices, light, gui);
            hat.renderChar(at, matrix, vertices, light, gui);
        }
    }
}
