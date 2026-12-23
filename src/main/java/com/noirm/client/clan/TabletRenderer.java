package com.noirm.client.clan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.clanlife.NakaLore;
import com.noirm.clanlife.NakaTabletBlock;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The old stone under the Naka shrine: a slab with a broken top, covered in signs that are only scratches until a Sharingan
 * opens; then every stroke turns into its place and five figures show, each with a spark where its line begins
 * ({@link TabletReading}). To a Mangekyō the hall looks back: eyes open in the walls and follow whoever walks there.
 */
public final class TabletRenderer implements BlockEntityRenderer<NakaTabletBlock.Stone> {
    /** How far in front of the block's middle the slab's face is. */
    static final float FACE = 0.17f;
    private static final float BACK = -0.2f, W = 1.45f;
    private static final ResourceLocation STONE = Noirm.id("textures/block/naka_tablet.png");
    private static final int COLUMNS = 14;
    private static final Vec2[] HEARTS = {new Vec2(-0.72f, 2.42f), new Vec2(0.72f, 2.42f), new Vec2(0, 1.5f), new Vec2(-0.72f, 0.64f), new Vec2(0.72f, 0.64f)};

    public TabletRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(NakaTabletBlock.Stone stone) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 48;
    }

    /** The slab's top edge: a low arch with a piece broken out of its right shoulder. */
    private static float top(float x) {
        float arch = 3.12f - 0.16f * x * x;
        return x > 0.75f ? arch - 0.22f - 0.35f * (x - 0.75f) + 0.05f * Mth.sin(x * 23) : arch + 0.03f * Mth.sin(x * 17);
    }

    @Override
    public void render(NakaTabletBlock.Stone stone, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || stone.getLevel() == null || !(stone.getBlockState().getBlock() instanceof NakaTabletBlock)) {
            return;
        }
        Direction front = stone.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        TabletReading.near(stone.getBlockPos(), front, stone.getLevel().getGameTime());
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        float time = (stone.getLevel().getGameTime() % 240000) + partial, clear = Mth.lerp(partial, TabletReading.clearBefore, TabletReading.clear);
        stack.pushPose();
        stack.translate(0.5, 0, 0.5);
        stack.mulPose(Axis.YP.rotation((float) Math.atan2(front.getStepX(), front.getStepZ())));
        slab(stack, buffers.getBuffer(RenderType.entitySolid(STONE)), light, overlay);
        Matrix4f m = stack.last().pose();
        VertexConsumer ink = buffers.getBuffer(RenderType.debugQuads());
        signs(m, ink, time, clear, light);
        figures(m, ink, time, clear, data);
        if (TabletReading.red && clear > 0.05f) {
            Vec3 eye = player.getEyePosition(partial).subtract(stone.getBlockPos().getX() + 0.5, stone.getBlockPos().getY(), stone.getBlockPos().getZ() + 0.5);
            Vec3 look = player.getViewVector(partial);
            int fx = front.getStepX(), fz = front.getStepZ();
            walls(m, ink, time, clear, new Vec3(eye.x * fz - eye.z * fx, eye.y, eye.x * fx + eye.z * fz),
                    new Vec3(look.x * fz - look.z * fx, look.y, look.x * fx + look.z * fz), data != null && data.eyes().isEternal());
        }
        stack.popPose();
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(RenderType.debugQuads());
        }
    }

    // ================================================================ the stone

    private static void slab(PoseStack stack, VertexConsumer out, int light, int overlay) {
        Matrix4f m = stack.last().pose();
        Matrix3f n = stack.last().normal();
        for (int i = 0; i < COLUMNS; i++) {
            float x0 = Mth.lerp(i / (float) COLUMNS, -W, W), x1 = Mth.lerp((i + 1) / (float) COLUMNS, -W, W), t0 = top(x0), t1 = top(x1);
            float u0 = (x0 + W) / (2 * W), u1 = (x1 + W) / (2 * W);
            face(out, m, n, x0, 0, FACE, x1, 0, FACE, x1, t1, FACE, x0, t0, FACE, u0, u1, 1, 1 - t1 / 3.2f, 1 - t0 / 3.2f, 0, 0, 1, light, overlay);
            face(out, m, n, x1, 0, BACK, x0, 0, BACK, x0, t0, BACK, x1, t1, BACK, u1, u0, 1, 1 - t0 / 3.2f, 1 - t1 / 3.2f, 0, 0, -1, light, overlay);
            face(out, m, n, x0, t0, FACE, x1, t1, FACE, x1, t1, BACK, x0, t0, BACK, u0, u1, 0.1f, 0, 0, 0, 1, 0, light, overlay);
        }
        face(out, m, n, W, 0, FACE, W, 0, BACK, W, top(W), BACK, W, top(W), FACE, 0, 0.12f, 1, 0.1f, 0.1f, 1, 0, 0, light, overlay);
        face(out, m, n, -W, 0, BACK, -W, 0, FACE, -W, top(-W), FACE, -W, top(-W), BACK, 0.88f, 1, 1, 0.1f, 0.1f, -1, 0, 0, light, overlay);
    }

    private static void face(VertexConsumer out, Matrix4f m, Matrix3f n, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float u0, float u1, float low, float v2, float v3, float nx, float ny, float nz, int light, int overlay) {
        vertex(out, m, n, x0, y0, z0, u0, low, nx, ny, nz, light, overlay);
        vertex(out, m, n, x1, y1, z1, u1, low, nx, ny, nz, light, overlay);
        vertex(out, m, n, x2, y2, z2, u1, v2, nx, ny, nz, light, overlay);
        vertex(out, m, n, x3, y3, z3, u0, v3, nx, ny, nz, light, overlay);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, int overlay) {
        out.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(overlay).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    // ================================================================ what is written on it

    /** Rows of small signs of our own making round the figures; without the eyes their strokes lie about like scratches. */
    private static void signs(Matrix4f m, VertexConsumer out, float time, float clear, int light) {
        float lit = 0.35f + 0.65f * Math.max(light >> 4 & 15, light >> 20 & 15) / 15f;
        for (int c = 0; c < 15; c++) {
            for (int r = 0; r < 20; r++) {
                float x = -1.3f + c * 0.186f, y = 0.16f + r * 0.145f;
                if (y > top(x) - 0.14f || taken(x, y)) {
                    continue;
                }
                int strokes = 3 + (int) (hash(c, r) * 3.4f);
                float wave = 0.5f + 0.5f * Mth.sin(time * 0.05f + r * 0.5f - c * 0.23f);
                for (int s = 0; s < strokes; s++) {
                    float h1 = hash(c * 31 + s, r), h2 = hash(c, r * 37 + s), h3 = hash(c * 7 + s * 3, r * 11);
                    float lost = 1 - smooth(Mth.clamp(clear * 1.6f - 0.6f * h1, 0f, 1f));
                    float angle = (h1 < 0.42f ? 0 : h1 < 0.8f ? Mth.HALF_PI : h2 < 0.5f ? 0.8f : -0.8f) + lost * (h3 - 0.5f) * 4.5f;
                    float px = x + (h2 - 0.5f) * 0.07f + lost * (h1 - 0.5f) * 0.16f, py = y + (h3 - 0.5f) * 0.09f + lost * (h2 - 0.5f) * 0.14f;
                    float half = 0.022f + 0.03f * h3;
                    int color = mix(shade(0x121216, lit), 0xA01624, clear * (0.35f + 0.5f * wave));
                    stroke(m, out, px - Mth.cos(angle) * half, py - Mth.sin(angle) * half, px + Mth.cos(angle) * half, py + Mth.sin(angle) * half, 0.009f,
                            FACE + 0.003f, tone(color, 0.55f + 0.35f * clear));
                }
            }
        }
    }

    private static boolean taken(float x, float y) {
        for (int i = 0; i < HEARTS.length; i++) {
            float dx = (x - HEARTS[i].x) / (i == 2 ? 1.12f : 0.54f), dy = (y - HEARTS[i].y) / (i == 2 ? 0.42f : 0.52f);
            if (dx * dx + dy * dy < 1) {
                return true;
            }
        }
        return false;
    }

    private static void figures(Matrix4f m, VertexConsumer out, float time, float clear, ShinobiData data) {
        int deepest = TabletReading.stage(data);
        for (int c = 0; c < NakaLore.CHAPTERS; c++) {
            Vec2[] line = TabletReading.FIGURES[c];
            boolean mine = c <= deepest, read = data != null && data.eyes().growth().hasRead(c), now = TabletReading.chapter == c;
            float lit = now ? TabletReading.at : 0, flare = TabletReading.flared == c ? Math.min(1f, TabletReading.flare / 40f) : 0;
            for (int i = 0; i < line.length - 1; i++) {
                Vec2 a = line[i], b = line[i + 1];
                float jx = 0, jy = 0;
                if (!mine) { // these eyes can't hold it still
                    jx = clear * 0.035f * Mth.sin(time * 0.6f + i * 1.7f + c);
                    jy = clear * 0.035f * Mth.cos(time * 0.47f + i * 2.3f);
                }
                stroke(m, out, a.x + jx, a.y + jy, b.x + jx, b.y + jy, 0.021f, FACE + 0.004f, tone(0x0B0A0D, mine ? 0.9f : 0.9f - 0.6f * clear));
                float glow = !mine ? 0 : flare > 0 ? flare : i < lit ? 1 : read ? 0.42f : 0.2f + 0.1f * Mth.sin(time * 0.12f - i * 0.2f);
                if (glow * clear > 0.02f) {
                    int color = flare > 0 || i < lit ? mix(0xFF2A20, 0xFFE2B0, flare > 0 ? flare : Mth.clamp(1 - (lit - i) / 14f, 0f, 1f)) : read ? 0xB8863A : 0xC01A28;
                    if (i < lit || flare > 0) {
                        stroke(m, out, a.x, a.y, b.x, b.y, 0.05f, FACE + 0.005f, tone(0xE01818, 0.28f * glow * clear));
                    }
                    stroke(m, out, a.x, a.y, b.x, b.y, 0.012f, FACE + 0.006f, tone(color, glow * clear));
                }
            }
            if (mine && clear > 0.6f && flare == 0) { // where to look first, or where the light is now
                Vec2 p = line[Math.min(line.length - 1, (int) lit)];
                float beat = now ? 1 : 0.6f + 0.4f * Mth.sin(time * 0.2f + c), size = (now ? 0.05f : 0.034f) * (0.8f + 0.4f * beat);
                diamond(m, out, p.x, p.y, size * 2f, FACE + 0.007f, tone(0xFF3020, 0.3f * beat * clear));
                diamond(m, out, p.x, p.y, size, FACE + 0.008f, tone(0xFFE8C8, beat * clear));
            }
        }
    }

    // ================================================================ the walls

    /** Eyes in the hall's side walls and behind the stone. They close when looked at; to an Eternal Mangekyō they don't. */
    private static void walls(Matrix4f m, VertexConsumer out, float time, float clear, Vec3 eye, Vec3 look, boolean eternal) {
        int id = 0;
        for (int side = -1; side <= 1; side += 2) {
            for (int bay = 0; bay < 3; bay++) {
                for (int k = 0; k < 4; k++, id++) {
                    float z = 15 - 4 * bay + (hash(id, 3) - 0.5f) * 2f, y = 0.4f + k * 1.25f + hash(id, 5) * 0.7f;
                    if (eternal || k % 2 == 0) {
                        one(m, out, id, new Vec3(side * 9.47, y, z), new Vec3(0, 0, side), new Vec3(-side, 0, 0), 0.3f + 0.42f * hash(id, 7), time, clear, eye, look, eternal);
                    }
                }
            }
        }
        for (int k = 0; k < 10; k++, id++) {
            float x = (k % 2 == 0 ? -1 : 1) * (2.3f + (k / 2) * 1.35f), y = 1.4f + 4.2f * hash(id, 5);
            if (eternal || k % 3 != 0) {
                one(m, out, id, new Vec3(x, y, -1.47), new Vec3(1, 0, 0), new Vec3(0, 0, 1), 0.28f + 0.5f * hash(id, 7), time, clear, eye, look, eternal);
            }
        }
    }

    private static void one(Matrix4f m, VertexConsumer out, int id, Vec3 at, Vec3 across, Vec3 normal, float half, float time, float clear, Vec3 eye, Vec3 look, boolean eternal) {
        Vec3 to = eye.subtract(at);
        double looked = look.dot(to.normalize().scale(-1));
        float shy = eternal ? 0 : (float) Mth.clamp((looked - 0.965) / 0.025, 0, 1);
        float blink = Mth.clamp(Math.abs(Mth.sin(time * 0.013f + id * 2.1f)) * 26f, 0f, 1f);
        float open = Mth.clamp(clear * 2.2f - hash(id, 9), 0f, 1f) * blink * (1 - shy);
        if (open < 0.03f) {
            return;
        }
        // the iris leans toward whoever is there
        double depth = Math.max(0.6, to.dot(normal));
        float ix = (float) Mth.clamp(to.dot(across) / depth * 0.3, -0.42, 0.42) * half, iy = (float) Mth.clamp(to.y / depth * 0.2, -0.12, 0.12) * half;
        float iris = half * 0.42f, spin = time * 0.02f + id;
        int n = 22;
        for (int i = 0; i < n; i++) {
            float a = Mth.lerp(i / (float) n, -1f, 1f), b = Mth.lerp((i + 1) / (float) n, -1f, 1f), c = (a + b) / 2;
            float up = 0.52f * half * open * (1 - c * c), down = 0.38f * half * open * (1 - c * c), rim = 0.05f * half + 0.05f * half * (1 - c * c);
            strip(m, out, at, across, normal, a * half, b * half, -down - rim, up + rim * 1.6f, 0f, tone(0x08050A, 0.92f));
            strip(m, out, at, across, normal, a * half, b * half, -down, up, 0.004f, tone(0x5E1018, 0.95f));
            float x = c * half - ix;
            if (Math.abs(x) < iris) {
                float h = Mth.sqrt(iris * iris - x * x);
                strip(m, out, at, across, normal, a * half, b * half, Math.max(-down, iy - h), Math.min(up, iy + h), 0.008f, tone(0xE02028, 1f));
                if (Math.abs(x) < iris * 0.3f) {
                    float p = Mth.sqrt(iris * iris * 0.09f - x * x);
                    strip(m, out, at, across, normal, a * half, b * half, Math.max(-down, iy - p), Math.min(up, iy + p), 0.012f, tone(0x050305, 1f));
                }
            }
        }
        for (int t = 0; t < 3; t++) {
            float ang = spin + t * Mth.TWO_PI / 3, x = ix + Mth.cos(ang) * iris * 0.62f, y = iy + Mth.sin(ang) * iris * 0.62f, r = iris * 0.17f;
            float lid = 1 - (x / half) * (x / half);
            if (y + r < 0.52f * half * open * lid && y - r > -0.38f * half * open * lid) {
                strip(m, out, at, across, normal, x - r, x + r, y - r, y + r, 0.014f, tone(0x050305, 1f));
            }
        }
    }

    private static void strip(Matrix4f m, VertexConsumer out, Vec3 at, Vec3 across, Vec3 normal, float a, float b, float low, float high, float off, int color) {
        if (high <= low) {
            return;
        }
        float ax = (float) (at.x + across.x * a + normal.x * off), az = (float) (at.z + across.z * a + normal.z * off);
        float bx = (float) (at.x + across.x * b + normal.x * off), bz = (float) (at.z + across.z * b + normal.z * off), y = (float) at.y;
        point(out, m, ax, y + low, az, color);
        point(out, m, bx, y + low, bz, color);
        point(out, m, bx, y + high, bz, color);
        point(out, m, ax, y + high, az, color);
    }

    // ================================================================ strokes

    private static void stroke(Matrix4f m, VertexConsumer out, float x0, float y0, float x1, float y1, float half, float z, int color) {
        float dx = x1 - x0, dy = y1 - y0, len = Math.max(1e-4f, Mth.sqrt(dx * dx + dy * dy)), nx = -dy / len * half, ny = dx / len * half, ex = dx / len * half * 0.4f, ey = dy / len * half * 0.4f;
        point(out, m, x0 - ex - nx, y0 - ey - ny, z, color);
        point(out, m, x1 + ex - nx, y1 + ey - ny, z, color);
        point(out, m, x1 + ex + nx, y1 + ey + ny, z, color);
        point(out, m, x0 - ex + nx, y0 - ey + ny, z, color);
    }

    private static void diamond(Matrix4f m, VertexConsumer out, float x, float y, float r, float z, int color) {
        point(out, m, x, y - r, z, color);
        point(out, m, x + r, y, z, color);
        point(out, m, x, y + r, z, color);
        point(out, m, x - r, y, z, color);
    }

    private static void point(VertexConsumer out, Matrix4f m, float x, float y, float z, int argb) {
        out.vertex(m, x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).endVertex();
    }

    private static int tone(int rgb, float alpha) {
        return (int) (Mth.clamp(alpha, 0f, 1f) * 255) << 24 | rgb & 0xFFFFFF;
    }

    private static int shade(int rgb, float k) {
        return (int) ((rgb >> 16 & 255) * k) << 16 | (int) ((rgb >> 8 & 255) * k) << 8 | (int) ((rgb & 255) * k);
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        return (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(t, a & 255, b & 255);
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263 + 77;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }
}
