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
    /** The Gentle Fist's (docs/WAVE_BOTH_EYES.md): the turning dome, a line of light, a dead line, a stroke thin at both ends, a carved figure. */
    public static final int SPIN = 10, LINE = 11, DEAD_LINE = 12, STROKE = 13, FIGURE = 14;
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
    /** Seen through everything (the Byakugan): over what is there, and as light on top of it. Flush with {@link #flushSeen}. */
    public static final RenderType SEEN = Types.make("noirm_chakra_seen", false, false, true);
    public static final RenderType SEEN_GLOW = Types.make("noirm_chakra_seen_glow", false, true, true);

    private Chakra() {}

    /**
     * Buffers of our own for these types: vanilla's shared source holds one type at a time, so two of them can't be filled side
     * by side there. {@link com.noirm.client.eyes.HyugaView} draws it after the clouds; layers may queue into it only while
     * {@link #inWorld} (a body in a screen is drawn outside the world).
     */
    public static final net.minecraft.client.renderer.MultiBufferSource.BufferSource WORLD = net.minecraft.client.renderer.MultiBufferSource.immediateWithBuffers(
            Map.of(SHEET, new com.mojang.blaze3d.vertex.BufferBuilder(1 << 16), GLOW, new com.mojang.blaze3d.vertex.BufferBuilder(1 << 16),
                    SEEN, new com.mojang.blaze3d.vertex.BufferBuilder(1 << 16), SEEN_GLOW, new com.mojang.blaze3d.vertex.BufferBuilder(1 << 16)),
            new com.mojang.blaze3d.vertex.BufferBuilder(256));
    private static boolean inWorld;

    public static boolean inWorld() {
        return inWorld;
    }

    /** The world's bodies are about to be drawn, or everything has been. */
    public static void world(boolean open) {
        inWorld = open;
    }

    /** Draws what is queued in {@link #SEEN} and {@link #SEEN_GLOW}, through walls. */
    public static void flushSeen(net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers) {
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest(); // vanilla's "no depth test" state only works when it's off already
        buffers.endBatch(SEEN);
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        buffers.endBatch(SEEN_GLOW);
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
    }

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

    /**
     * A ribbon from {@code a} to {@code b} (view space, or the space of {@code pose} with the eye at its origin) that turns its
     * face to the eye. {@code va/vb}: how far along it is, for the shader.
     */
    public static void ribbon(VertexConsumer vc, Matrix4f pose, float ax, float ay, float az, float bx, float by, float bz, float wa, float wb,
                              float va, float vb, int row, int mode, float param, float alphaA, float alphaB, int seed) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float mx = (ax + bx) / 2, my = (ay + by) / 2, mz = (az + bz) / 2;
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-7f) {
            return;
        }
        sx /= len;
        sy /= len;
        sz /= len;
        vertex(vc, pose, null, ax - sx * wa, ay - sy * wa, az - sz * wa, 0, va, 0, 0, 1, row, mode, param, alphaA, 0, seed);
        vertex(vc, pose, null, ax + sx * wa, ay + sy * wa, az + sz * wa, 1, va, 0, 0, 1, row, mode, param, alphaA, 0, seed);
        vertex(vc, pose, null, bx + sx * wb, by + sy * wb, bz + sz * wb, 1, vb, 0, 0, 1, row, mode, param, alphaB, 0, seed);
        vertex(vc, pose, null, bx - sx * wb, by - sy * wb, bz - sz * wb, 0, vb, 0, 0, 1, row, mode, param, alphaB, 0, seed);
    }

    /** A curved ribbon: points along it, joined without gaps (each joint has one side vector, shared by both pieces). */
    public static final class Strip {
        private static final int MOST = 48;
        private final float[] at = new float[MOST * 3], side = new float[MOST * 3];
        private int count;

        public Strip clear() {
            count = 0;
            return this;
        }

        public void add(float x, float y, float z) {
            if (count < MOST) {
                at[count * 3] = x;
                at[count * 3 + 1] = y;
                at[count * 3 + 2] = z;
                count++;
            }
        }

        /** Draws it, {@code half} wide to each side, its {@code v} running 0 to 1 from the first point to the last. */
        public void draw(VertexConsumer vc, Matrix4f pose, float half, int row, int mode, float param, float alpha, int seed) {
            draw(vc, pose, half, row, mode, param, alpha, seed, 1f);
        }

        /** How far from the eye it starts (its points in view space). */
        public float off() {
            return count == 0 ? 0 : (float) Math.sqrt(at[0] * at[0] + at[1] * at[1] + at[2] * at[2]);
        }

        /** Its length in the units of its points. */
        public float length() {
            float all = 0;
            for (int i = 3; i < count * 3; i += 3) {
                float dx = at[i] - at[i - 3], dy = at[i + 1] - at[i - 2], dz = at[i + 2] - at[i - 1];
                all += (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            }
            return all;
        }

        /** As above, {@code v} running 0 to {@code far}. */
        public void draw(VertexConsumer vc, Matrix4f pose, float half, int row, int mode, float param, float alpha, int seed, float far) {
            for (int i = 0; i < count; i++) {
                int lo = Math.max(0, i - 1) * 3, hi = Math.min(count - 1, i + 1) * 3, k = i * 3;
                float dx = at[hi] - at[lo], dy = at[hi + 1] - at[lo + 1], dz = at[hi + 2] - at[lo + 2];
                float sx = dy * at[k + 2] - dz * at[k + 1], sy = dz * at[k] - dx * at[k + 2], sz = dx * at[k + 1] - dy * at[k];
                float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
                if (len < 1e-7f) {
                    len = 1;
                }
                side[k] = sx / len * half;
                side[k + 1] = sy / len * half;
                side[k + 2] = sz / len * half;
                if (i > 0 && side[k] * side[k - 3] + side[k + 1] * side[k - 2] + side[k + 2] * side[k - 1] < 0) { // don't twist where it turns away
                    side[k] = -side[k];
                    side[k + 1] = -side[k + 1];
                    side[k + 2] = -side[k + 2];
                }
            }
            for (int i = 0; i + 1 < count; i++) {
                end(vc, pose, i, -1, far * i / (count - 1), row, mode, param, alpha, seed);
                end(vc, pose, i, 1, far * i / (count - 1), row, mode, param, alpha, seed);
                end(vc, pose, i + 1, 1, far * (i + 1) / (count - 1), row, mode, param, alpha, seed);
                end(vc, pose, i + 1, -1, far * (i + 1) / (count - 1), row, mode, param, alpha, seed);
            }
        }

        private void end(VertexConsumer vc, Matrix4f pose, int i, int s, float v, int row, int mode, float param, float alpha, int seed) {
            int k = i * 3;
            vertex(vc, pose, null, at[k] + side[k] * s, at[k + 1] + side[k + 1] * s, at[k + 2] + side[k + 2] * s, s < 0 ? 0 : 1, v, 0, 0, 1, row, mode, param,
                    alpha, 0, seed);
        }
    }

    private static final class Types extends RenderType {
        private static final ShaderStateShard SHADER = new ShaderStateShard(() -> shader);

        static RenderType make(String name, boolean cull, boolean additive) {
            return make(name, cull, additive, false);
        }

        static RenderType make(String name, boolean cull, boolean additive, boolean through) {
            return create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 4096, false, !additive && !through,
                    CompositeState.builder()
                            .setShaderState(SHADER)
                            .setTextureState(new TextureStateShard(RAMP_ID, true, false))
                            .setTransparencyState(additive ? LIGHTNING_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                            .setCullState(cull ? CULL : NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .setDepthTestState(through ? NO_DEPTH_TEST : LEQUAL_DEPTH_TEST)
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
