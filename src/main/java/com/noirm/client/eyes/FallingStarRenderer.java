package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.regent.FallingStar;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A stone out of the sky: a rock with flat broken faces, white-hot where the air meets it and black behind, in a coat of fire
 * that streams off its back. On the ground, a ring that closes until it lands, and the shadow of what is coming.
 */
public class FallingStarRenderer extends EntityRenderer<FallingStar> {
    /** The rock's triangles, 9 numbers each, about as wide as 1. */
    private static final float[][] ROCKS = {rock(3, 2), rock(8, 2), rock(21, 3)};
    private static final int SIDES = 14, ROWS = 9;

    public FallingStarRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0f;
    }

    @Override
    public ResourceLocation getTextureLocation(FallingStar star) {
        return Noirm.id("textures/entity/cloak/white.png");
    }

    @Override
    public boolean shouldRender(FallingStar star, Frustum frustum, double x, double y, double z) {
        return true; // its mark on the ground is somewhere else than it is
    }

    @Override
    public void render(FallingStar star, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float fallen = star.fallen(partial), size = star.size(), time = star.tickCount + partial;
        Vec3 drawn = new Vec3(Mth.lerp(partial, star.xOld, star.getX()), Mth.lerp(partial, star.yOld, star.getY()), Mth.lerp(partial, star.zOld, star.getZ()));
        Vec3 at = star.at(fallen).subtract(drawn), way = star.heading();
        Vector3f dir = way.toVector3f();
        pose.pushPose();
        mark(star, star.target().subtract(drawn), pose, buffers, fallen, size, time);
        pose.translate(at.x, at.y + size * 0.5, at.z);
        Matrix4f m = pose.last().pose();
        rock(buffers.getBuffer(Fire.STONE), m, ROCKS[star.great() ? 2 : star.getId() & 1], size, dir, time, star.getId());
        VertexConsumer fire = buffers.getBuffer(Fire.FLAME);
        coat(fire, m, dir, size, time, 0.62f, 3.4f, 0xFF5A14, 0.55f, 0f);
        coat(fire, m, dir, size, time * 1.3f, 0.54f, 2.3f, 0xFFB040, 0.6f, 2f);
        coat(fire, m, dir, size, time * 1.7f, 0.42f, 1.3f, 0xFFF0C0, 0.55f, 4f);
        pose.popPose();
    }

    private static void rock(VertexConsumer out, Matrix4f m, float[] mesh, float size, Vector3f dir, float time, int seed) {
        Matrix4f turn = new Matrix4f().rotateY(seed * 1.3f + time * 0.09f).rotateX(time * 0.13f + seed);
        Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), n = new Vector3f(), u = new Vector3f();
        for (int i = 0; i < mesh.length; i += 9) {
            turn.transformPosition(mesh[i], mesh[i + 1], mesh[i + 2], a);
            turn.transformPosition(mesh[i + 3], mesh[i + 4], mesh[i + 5], b);
            turn.transformPosition(mesh[i + 6], mesh[i + 7], mesh[i + 8], c);
            b.sub(a, n).cross(c.sub(a, u)).normalize();
            float ahead = n.dot(dir), lit = 0.42f + 0.34f * Math.max(0, n.y) + 0.14f * n.x + 0.1f * n.z;
            float grain = Mth.frac(Mth.sin(i * 12.9f + seed) * 4373.5f);
            float hot = Mth.clamp(ahead * 1.3f + 0.12f + (grain - 0.5f) * 0.5f + 0.1f * Mth.sin(time * 0.7f + i), 0f, 1f);
            int colour = hot > 0.72f ? mix(0xFF9A2A, 0xFFF2C8, (hot - 0.72f) / 0.28f) : hot > 0.34f ? mix(0x8A2408, 0xFF9A2A, (hot - 0.34f) / 0.38f) : mix(shade(0x4A4040, lit), 0x8A2408, hot / 0.34f * 0.7f);
            put(out, m, a, size, colour);
            put(out, m, b, size, colour);
            put(out, m, c, size, colour);
            put(out, m, c, size, colour);
        }
    }

    private static void put(VertexConsumer out, Matrix4f m, Vector3f p, float size, int colour) {
        out.vertex(m, p.x * size, p.y * size, p.z * size).color(colour >> 16 & 0xFF, colour >> 8 & 0xFF, colour & 0xFF, 255).endVertex();
    }

    /** Fire as light, and as colour (against a bright sky light alone goes white). */
    public static RenderType flameType(boolean light) {
        return light ? Fire.FLAME : Fire.SHADE;
    }

    /** A sleeve of fire round it, open behind: tongues of uneven length that never stand still. */
    public static void coat(VertexConsumer out, Matrix4f m, Vector3f dir, float size, float time, float wide, float length, int colour, float strong, float off) {
        Vector3f side = Math.abs(dir.y) > 0.95f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0).cross(dir).normalize(), up = new Vector3f(dir).cross(side);
        float[][] ring = new float[ROWS + 1][SIDES * 4];
        for (int r = 0; r <= ROWS; r++) {
            float t = r / (float) ROWS;
            for (int s = 0; s < SIDES; s++) {
                float a = s * Mth.TWO_PI / SIDES;
                float tongue = 0.62f + 0.38f * Mth.sin(s * 2.4f + off + time * 0.55f) * Mth.sin(s * 5.1f - time * 0.8f + off);
                float back = (-0.52f + t * length * tongue) * size;
                float round = t < 0.18f ? Mth.sqrt(1 - (1 - t / 0.18f) * (1 - t / 0.18f)) : (float) Math.pow(1 - (t - 0.18f) / 0.82f, 0.7);
                float far = wide * size * round * (1 + 0.09f * Mth.sin(time * 1.1f + s * 1.9f + t * 9));
                ring[r][s * 4] = (side.x * Mth.cos(a) + up.x * Mth.sin(a)) * far - dir.x * back;
                ring[r][s * 4 + 1] = (side.y * Mth.cos(a) + up.y * Mth.sin(a)) * far - dir.y * back;
                ring[r][s * 4 + 2] = (side.z * Mth.cos(a) + up.z * Mth.sin(a)) * far - dir.z * back;
                ring[r][s * 4 + 3] = strong * (t < 0.12f ? t / 0.12f * 0.5f + 0.5f : 1 - t) * (0.75f + 0.25f * Mth.sin(time * 1.9f + s * 3 + t * 6));
            }
        }
        for (int r = 0; r < ROWS; r++) {
            for (int s = 0; s < SIDES; s++) {
                int n = (s + 1) % SIDES;
                flame(out, m, ring[r], s, colour);
                flame(out, m, ring[r], n, colour);
                flame(out, m, ring[r + 1], n, colour);
                flame(out, m, ring[r + 1], s, colour);
            }
        }
    }

    private static void flame(VertexConsumer out, Matrix4f m, float[] ring, int s, int colour) {
        out.vertex(m, ring[s * 4], ring[s * 4 + 1], ring[s * 4 + 2]).color(colour >> 16 & 0xFF, colour >> 8 & 0xFF, colour & 0xFF, (int) (255 * Mth.clamp(ring[s * 4 + 3], 0f, 1f))).endVertex();
    }

    private static void mark(FallingStar star, Vec3 at, PoseStack pose, MultiBufferSource buffers, float fallen, float size, float time) {
        float far = star.great() ? FallingStar.GREAT_BLAST : FallingStar.SMALL_BLAST, in = Mth.clamp(fallen * 5, 0f, 1f);
        pose.pushPose();
        pose.translate(at.x, at.y + 0.07, at.z);
        Matrix4f m = pose.last().pose();
        disc(buffers.getBuffer(Fire.SHADE), m, 0, size * (0.4f + 0.6f * fallen), 0x000000, 0.55f * fallen, 0.55f * fallen, 0.02f);
        VertexConsumer glow = buffers.getBuffer(Fire.FLAME);
        float beat = 0.75f + 0.25f * Mth.sin(time * (0.5f + fallen));
        disc(glow, m, 0, far, 0xFF3A10, 0.05f * in, 0.2f * in * beat, 0.03f);
        disc(glow, m, far - 0.12f - far * 0.02f, far, 0xFF6A20, 0.9f * in * beat, 0.9f * in * beat, 0.05f);
        float shut = Mth.lerp(fallen, far * 1.9f, size * 0.4f); // it closes as the stone comes
        disc(glow, m, shut - 0.1f - far * 0.012f, shut, 0xFFD080, 0.95f * in, 0.95f * in, 0.06f);
        pose.popPose();
    }

    /** A flat ring from {@code near} to {@code far}; a0 and a1: how strong it is at its inner and its outer edge. */
    private static void disc(VertexConsumer out, Matrix4f m, float near, float far, int colour, float a0, float a1, float y) {
        int r = colour >> 16 & 0xFF, g = colour >> 8 & 0xFF, b = colour & 0xFF, n = far > 6 ? 64 : 32;
        near = Math.max(0, near);
        for (int i = 0; i < n; i++) {
            float p = i * Mth.TWO_PI / n, q = (i + 1) * Mth.TWO_PI / n;
            out.vertex(m, Mth.cos(p) * near, y, Mth.sin(p) * near).color(r, g, b, (int) (255 * a0)).endVertex();
            out.vertex(m, Mth.cos(p) * far, y, Mth.sin(p) * far).color(r, g, b, (int) (255 * a1)).endVertex();
            out.vertex(m, Mth.cos(q) * far, y, Mth.sin(q) * far).color(r, g, b, (int) (255 * a1)).endVertex();
            out.vertex(m, Mth.cos(q) * near, y, Mth.sin(q) * near).color(r, g, b, (int) (255 * a0)).endVertex();
        }
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        return (int) Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF) << 16 | (int) Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF) << 8 | (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
    }

    private static int shade(int colour, float by) {
        return mix(0x0C0A0C, colour, by * 1.25f);
    }

    // ---------------------------------------------------------------- the stone itself

    /** A ball of triangles beaten out of round: dents, a few planes cut off. */
    private static float[] rock(int seed, int finer) {
        float g = (1 + Mth.sqrt(5)) / 2;
        List<Vector3f> points = new ArrayList<>();
        for (float[] p : new float[][] {{-1, g, 0}, {1, g, 0}, {-1, -g, 0}, {1, -g, 0}, {0, -1, g}, {0, 1, g}, {0, -1, -g}, {0, 1, -g}, {g, 0, -1}, {g, 0, 1}, {-g, 0, -1}, {-g, 0, 1}}) {
            points.add(new Vector3f(p).normalize());
        }
        int[] faces = {0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8, 3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1};
        for (int k = 0; k < finer; k++) {
            Map<Long, Integer> half = new HashMap<>();
            int[] next = new int[faces.length * 4];
            int o = 0;
            for (int i = 0; i < faces.length; i += 3) {
                int a = faces[i], b = faces[i + 1], c = faces[i + 2];
                int ab = middle(points, half, a, b), bc = middle(points, half, b, c), ca = middle(points, half, c, a);
                for (int v : new int[] {a, ab, ca, b, bc, ab, c, ca, bc, ab, bc, ca}) {
                    next[o++] = v;
                }
            }
            faces = next;
        }
        RandomSource random = RandomSource.create(seed);
        List<Vector3f> cuts = new ArrayList<>(), dents = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            cuts.add(new Vector3f((float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian()).normalize());
            dents.add(new Vector3f((float) random.nextGaussian(), (float) random.nextGaussian(), (float) random.nextGaussian()).normalize());
        }
        for (Vector3f p : points) {
            Vector3f way = new Vector3f(p);
            float r = 0.56f + 0.05f * Mth.sin(way.x * 4 + seed) * Mth.cos(way.y * 5 - seed) + 0.03f * Mth.sin(way.z * 11 + way.x * 7);
            for (Vector3f d : dents) {
                float near = Math.max(0, way.dot(d) - 0.8f) / 0.2f;
                r -= 0.09f * near * near * (3 - 2 * near);
            }
            for (int i = 0; i < cuts.size(); i++) {
                float along = way.dot(cuts.get(i));
                r = along > 0.2f ? Math.min(r, (0.44f + 0.02f * i) / along) : r;
            }
            p.set(way).mul(r);
        }
        float[] out = new float[faces.length * 3];
        for (int i = 0; i < faces.length; i++) {
            Vector3f p = points.get(faces[i]);
            out[i * 3] = p.x;
            out[i * 3 + 1] = p.y;
            out[i * 3 + 2] = p.z;
        }
        return out;
    }

    private static int middle(List<Vector3f> points, Map<Long, Integer> half, int a, int b) {
        return half.computeIfAbsent((long) Math.min(a, b) << 32 | Math.max(a, b), k -> {
            points.add(new Vector3f(points.get(a)).add(points.get(b)).normalize());
            return points.size() - 1;
        });
    }

    /** Subclassing gives the shard constants. */
    private static final class Fire extends RenderType {
        static final RenderType STONE = RenderType.create("noirm_star_stone", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, false,
                CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setCullState(NO_CULL).createCompositeState(false));
        static final RenderType FLAME = RenderType.create("noirm_star_fire", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, true,
                CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        static final RenderType SHADE = RenderType.create("noirm_star_shade", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
                CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

        private Fire(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }
}
