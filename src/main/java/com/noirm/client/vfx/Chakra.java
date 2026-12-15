package com.noirm.client.vfx;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * How NOIRM draws big chakra effects (docs/WAVE_UNIQUE_RUNS.md wave 4): one core shader, {@code rendertype_noirm_chakra},
 * that turns vertex data into cel-shaded chakra with a soft edge, boiling noise and an ink line, coloured from a palette
 * ramp (a small texture, one row per set of {@link Tones}: edge → mid → core). Three render types: {@link #SHELL}
 * (see-through, one-sided: shells and tails), {@link #SHEET} (two-sided: flame tongues, wings) and {@link #GLOW}
 * (additive: halos and shockwave rings). {@link #vertex} writes one vertex in the shader's own language.
 */
public final class Chakra {
    /** The shader's modes (vertex colour green). */
    public static final int SHELL_MODE = 0, FLAME = 1, TUBE = 2, HALO = 3, RING = 4, FLAT = 5;
    /** The beast cloak's flame shroud: this plus the style's index ({@code CloakDef.Flame#styleIndex}, 0–3). */
    public static final int SHROUD = 6;
    /** Flags (the overlay coordinate). */
    public static final int INK = 1;

    static final int ROWS = 64;
    static final int WIDTH = 32;
    static final ResourceLocation RAMP_ID = Noirm.id("dynamic/chakra_ramp");

    private static ShaderInstance shader;
    private static DynamicTexture ramp;
    private static final Map<Tones, Integer> ROW_OF = new HashMap<>();
    private static final Vector3f POS = new Vector3f();
    private static final Vector3f NRM = new Vector3f();

    public static final RenderType SHELL = Types.make("noirm_chakra_shell", true, false);
    public static final RenderType SHEET = Types.make("noirm_chakra_sheet", false, false);
    public static final RenderType GLOW = Types.make("noirm_chakra_glow", false, true);

    private Chakra() {}

    /** The ramp row for {@code tones} (painted on first use; the texture holds {@link #ROWS} palettes). */
    public static int row(Tones tones) {
        Integer row = ROW_OF.get(tones);
        if (row != null) {
            return row;
        }
        if (ramp == null) {
            ramp = new DynamicTexture(WIDTH, ROWS, true);
            Minecraft.getInstance().getTextureManager().register(RAMP_ID, ramp);
        }
        if (ROW_OF.size() >= ROWS) {
            ROW_OF.clear();
        }
        int r = ROW_OF.size();
        ROW_OF.put(tones, r);
        paint(ramp.getPixels(), r, tones);
        ramp.upload();
        return r;
    }

    private static void paint(NativeImage image, int row, Tones tones) {
        for (int x = 0; x < WIDTH; x++) {
            float t = x / (WIDTH - 1f);
            int c = t < 0.5f ? lerp(tones.edge(), tones.mid(), t * 2f) : lerp(tones.mid(), tones.core(), (t - 0.5f) * 2f);
            int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
            image.setPixelRGBA(x, row, 0xFF000000 | b << 16 | g << 8 | r); // NativeImage is ABGR
        }
    }

    public static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = (int) ((a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
        int g = (int) ((a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
        int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return r << 16 | g << 8 | bl;
    }

    /**
     * One vertex: {@code x/y/z} and the normal through {@code pose}/{@code normal} (null: already in view space),
     * {@code u/v} the surface coordinates the noise sticks to.
     */
    public static void vertex(VertexConsumer vc, Matrix4f pose, Matrix3f normal, float x, float y, float z, float u, float v,
                              float nx, float ny, float nz, int row, int mode, float param, float alpha, int flags, int seed) {
        POS.set(x, y, z);
        NRM.set(nx, ny, nz);
        if (pose != null) {
            pose.transformPosition(POS);
        }
        if (normal != null) {
            normal.transform(NRM);
        }
        vc.vertex(POS.x, POS.y, POS.z,
                (row & 0xFF) / 255f, (mode & 0xFF) / 255f, Math.max(0f, Math.min(1f, param)), Math.max(0f, Math.min(1f, alpha)),
                u, v, flags & 0xFFFF, seed & 0xFFFF, NRM.x, NRM.y, NRM.z);
    }

    private static final class Types extends RenderType {
        private static final ShaderStateShard SHADER = new ShaderStateShard(() -> shader);

        static RenderType make(String name, boolean cull, boolean additive) {
            return create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 4096, false, !additive,
                    CompositeState.builder()
                            .setShaderState(SHADER)
                            .setTextureState(new TextureStateShard(RAMP_ID, true, false))
                            .setTransparencyState(additive ? LIGHTNING_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                            .setCullState(cull ? CULL : NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(false));
        }

        private Types(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                      Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ChakraShaderRegistration {
        private ChakraShaderRegistration() {}

        @SubscribeEvent
        public static void registerChakraShader(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("rendertype_noirm_chakra"),
                    DefaultVertexFormat.NEW_ENTITY), loaded -> shader = loaded);
        }
    }
}
