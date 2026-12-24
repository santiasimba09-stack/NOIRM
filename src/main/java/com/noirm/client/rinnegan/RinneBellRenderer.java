package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinneBell;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The great bell ({@link RinneBell}), one surface turned round an axis with a face pressed out of it. A ring opens in the air, a
 * shadow hangs out of it and opens its eyes, the bronze comes down, a beam swings against it, and in the end it goes from the top
 * down. Its pictures come from tools/rinnegen.
 */
public class RinneBellRenderer extends EntityRenderer<RinneBell> {
    private static final ResourceLocation OUT = Noirm.id("textures/entity/rinne/bell.png"), IN = Noirm.id("textures/entity/rinne/bell_in.png"),
            WARM = Noirm.id("textures/entity/rinne/bell_warm.png"), EYES = Noirm.id("textures/entity/rinne/bell_eyes.png"), RUNES = Noirm.id("textures/entity/rinne/bell_runes.png");
    private static final int COLS = 64, ROWS = 36;
    private static final float CROWN = 0.13f, TALL = RinneBell.TALL;
    /** The surface, half a bell wide = 1: places and which way they look, outside and (without the face) inside. */
    private static final float[][][] SHELL = shell(true), LINING = shell(false);
    private static final BlockState BEAM = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);

    public RinneBellRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0f;
    }

    @Override
    public ResourceLocation getTextureLocation(RinneBell bell) {
        return OUT;
    }

    @Override
    public boolean shouldRender(RinneBell bell, Frustum frustum, double x, double y, double z) {
        return true;
    }

    // ---------------------------------------------------------------- its shape

    private static float radius(float v) {
        if (v < CROWN) {
            float t = 1 - v / CROWN;
            return 0.80f * Mth.sqrt(Math.max(0f, 1 - t * t));
        }
        float t = (v - CROWN) / (1 - CROWN);
        return 0.80f + 0.14f * (float) Math.pow(t, 1.6) + 0.06f * hill((v - 0.965f) / 0.05f);
    }

    private static float hill(float d) {
        float t = Mth.clamp(1 - Math.abs(d), 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private static float hill(float x, float y, float cx, float cy, float rx, float ry) {
        return hill(Mth.sqrt((x - cx) * (x - cx) / (rx * rx) + (y - cy) * (y - cy) / (ry * ry)));
    }

    /** How far the face stands out (the same places as in tools/rinnegen, {@code bell_height}). */
    private static float relief(float u, float v) {
        float x = Math.abs(u - 0.5f) * 512, y = v * 256 - 128;
        float f = 0.030f * Mth.clamp((1 - Mth.sqrt(x * x / 6400 + y * y / 8464)) * 4, 0f, 1f);
        f += 0.045f * hill(x, y, 33, 22, 30, 28);
        f += 0.075f * hill(Math.max(0, x - 10) / 44, (y + 30 - (30 - Math.min(x, 60)) * 0.34f) / 14, 0, 0, 1, 1);
        f += 0.105f * hill(x / 13, Math.max(0, Math.abs(y - 6) - 22) / 14, 0, 0, 1, 1);
        f += 0.04f * hill(x, y, 11, 27, 12, 10);
        f += 0.045f * hill(x, y, 0, 57, 34, 18);
        f += 0.055f * hill(x, y, 0, 79, 24, 15);
        f -= 0.018f * hill(x, y, 34, 2, 26, 9);
        return f;
    }

    private static float[][][] shell(boolean face) {
        float[][][] at = new float[ROWS + 1][COLS + 1][6];
        for (int j = 0; j <= ROWS; j++) {
            for (int i = 0; i <= COLS; i++) {
                float u = i / (float) COLS, v = j / (float) ROWS, a = (u - 0.5f) * Mth.TWO_PI;
                float r = (radius(v) + (face ? relief(u, v) : 0f)) * (face ? 1f : 1f - RinneBell.WALL);
                float y = (1 - v) * TALL * (face ? 1f : 0.985f);
                at[j][i][0] = Mth.sin(a) * r;
                at[j][i][1] = y;
                at[j][i][2] = Mth.cos(a) * r;
            }
        }
        for (int j = 0; j <= ROWS; j++) {
            for (int i = 0; i <= COLS; i++) {
                float[] l = at[j][i == 0 ? COLS - 1 : i - 1], r = at[j][i == COLS ? 1 : i + 1], up = at[Math.max(0, j - 1)][i], down = at[Math.min(ROWS, j + 1)][i];
                float ax = r[0] - l[0], ay = r[1] - l[1], az = r[2] - l[2], bx = up[0] - down[0], by = up[1] - down[1], bz = up[2] - down[2];
                float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, n = Mth.sqrt(nx * nx + ny * ny + nz * nz);
                if (n < 1e-5f) {
                    nx = 0;
                    ny = n = 1;
                    nz = 0;
                }
                float s = face ? 1 / n : -1 / n;
                at[j][i][3] = nx * s;
                at[j][i][4] = ny * s;
                at[j][i][5] = nz * s;
            }
        }
        return at;
    }

    /** The colour of one place on it, and how much of it is there: rgba 0-1 into {@code out}. */
    private interface Tint {
        void at(float u, float v, float[] out);
    }

    /** Draws columns {@code i0}-{@code i1} and rows {@code j0}-{@code j1} of it. */
    private static void sheet(VertexConsumer out, PoseStack pose, float[][][] shell, int i0, int i1, int j0, int j1, float puff, int light, Tint tint) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float[] c = new float[4];
        for (int j = j0; j < j1; j++) {
            for (int i = i0; i < i1; i++) {
                corner(out, m, n, shell, i, j, puff, light, tint, c);
                corner(out, m, n, shell, i, j + 1, puff, light, tint, c);
                corner(out, m, n, shell, i + 1, j + 1, puff, light, tint, c);
                corner(out, m, n, shell, i + 1, j, puff, light, tint, c);
            }
        }
    }

    private static void corner(VertexConsumer out, Matrix4f m, Matrix3f n, float[][][] shell, int i, int j, float puff, int light, Tint tint, float[] c) {
        float[] p = shell[j][i];
        float u = i / (float) COLS, v = j / (float) ROWS;
        tint.at(u, v, c);
        out.vertex(m, p[0] + p[3] * puff, p[1] + p[4] * puff, p[2] + p[5] * puff).color(Mth.clamp(c[0], 0f, 1f), Mth.clamp(c[1], 0f, 1f), Mth.clamp(c[2], 0f, 1f), Mth.clamp(c[3], 0f, 1f))
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, p[3], p[4], p[5]).endVertex();
    }

    // ---------------------------------------------------------------- its hour

    @Override
    public void render(RinneBell bell, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (bell.isHome()) {
            home(bell, partial, pose, buffers, light);
            return;
        }
        float age = bell.age(partial), size = bell.size(), broken = bell.broken(partial);
        boolean mends = bell.mends();
        int bright = LightTexture.pack(Math.max(LightTexture.block(light), 5), Math.max(LightTexture.sky(light), 3));
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-bell.face()));
        if (broken >= 0) {
            pieces(bell, pose, buffers, broken, size, bright);
            pose.popPose();
            return;
        }
        float lift = bell.lift(age), down = 1 - lift / (size * RinneBell.HANGS + 3f);
        float rings = mends ? RinneBell.M_RINGS : RinneBell.RINGS, fades = mends ? RinneBell.M_FADES : RinneBell.FADES, gone = mends ? RinneBell.M_GONE : RinneBell.GONE;
        float leaves = Mth.clamp((age - fades) / (gone - fades), 0f, 1f);
        gate(bell, pose, buffers, age, size, lift, mends);
        if (!mends && age < rings) { // it takes the light away under it before it comes
            shade(pose, buffers, size, Mth.clamp((age - 6) / 12f, 0f, 1f) * (0.55f + 0.35f * down));
        }
        float comes = mends ? Mth.clamp(age / 6f, 0f, 1f) : Mth.clamp((age - 7) / 7f, 0f, 1f);
        if (comes > 0 && leaves < 1) {
            pose.pushPose();
            pose.translate(0, lift, 0);
            pose.scale(size, size, size);
            float since = age - rings;
            if (since > 0) { // struck, it swings and shivers
                float sway = (mends ? 1.2f : 3.4f) * (float) Math.exp(-since / 15f) * Mth.sin(since * 0.62f);
                pose.translate(0, TALL + 0.3f, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(sway));
                pose.translate(0, -TALL - 0.3f, 0);
                float shiver = 0.006f * (float) Math.exp(-since / 22f);
                pose.translate(shiver * Mth.sin(age * 9.1f), 0, shiver * Mth.cos(age * 7.7f));
            } else if (bell.asks() != 0) { // it waits, and leans a little to hear better
                float time = bell.level().getGameTime() + partial;
                pose.translate(0, TALL + 0.3f, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(1.5f * Mth.sin(time * 0.07f)));
                pose.mulPose(Axis.XP.rotationDegrees(1.1f * Mth.sin(time * 0.05f + 1)));
                pose.translate(0, -TALL - 0.3f, 0);
            }
            body(bell, pose, buffers, age, since, comes, down, leaves, mends, bright);
            pose.popPose();
        }
        if (!mends) {
            beam(pose, buffers, age - rings, size, bright);
        }
        pose.popPose();
    }

    private void body(RinneBell bell, PoseStack pose, MultiBufferSource buffers, float age, float since, float comes, float down, float leaves, boolean mends, int light) {
        float ring = since < 0 ? 0f : (float) Math.exp(-since / 9f);
        float lit = mends ? 1.12f : 0.05f + 0.95f * Mth.clamp((down - 0.12f) / 0.7f, 0f, 1f);
        boolean whole = comes >= 1 && leaves <= 0;
        Tint bronze = (u, v, c) -> {
            c[0] = lit * (mends ? 1.0f : 1f) + ring * 0.5f;
            c[1] = lit * (mends ? 0.97f : 1f) + ring * 0.42f;
            c[2] = lit * (mends ? 0.80f : 1f) + ring * 0.36f;
            c[3] = comes * left(u, v, leaves);
        };
        sheet(buffers.getBuffer(whole ? RenderType.entityCutoutNoCull(OUT) : RenderType.entityTranslucent(OUT)), pose, SHELL, 0, COLS, 0, ROWS, 0f, light, bronze);
        handle(buffers.getBuffer(whole ? RenderType.entityCutoutNoCull(OUT) : RenderType.entityTranslucent(OUT)), pose, light, bronze);
        // the polished inside: dark, and then one picture after the other lights up
        float hum = Math.max(0f, since);
        Tint polished = (u, v, c) -> {
            float shines;
            if (mends) {
                shines = 0.62f + 0.12f * Mth.sin(u * 12.6f + age * 0.09f) + 0.7f * ring + 0.34f * Mth.clamp(age / RinneBell.M_RINGS, 0f, 1f);
            } else {
                float k = u * 8, nth = Mth.floor(k), at = hum / 7f - (nth * 3 % 8);
                shines = since < 0 ? 0.03f : 0.10f + 0.75f * ring + (at > 0 ? (0.32f + 0.85f * (float) Math.exp(-at * 0.55f)) * hill((k - nth - 0.5f) / 0.8f) * hill((v - 0.6f) / 0.6f) : 0f);
            }
            c[0] = shines;
            c[1] = shines * (mends ? 0.98f : 0.86f);
            c[2] = shines * (mends ? 0.92f : 0.95f);
            c[3] = comes * left(u, v, leaves);
        };
        ResourceLocation inside = mends ? WARM : IN;
        sheet(buffers.getBuffer(whole ? RenderType.entityCutoutNoCull(inside) : RenderType.entityTranslucent(inside)), pose, LINING, 0, COLS, 0, ROWS, 0f,
                since < 0 && !mends ? light : LightTexture.FULL_BRIGHT, polished);
        lip(buffers.getBuffer(whole ? RenderType.entityCutoutNoCull(OUT) : RenderType.entityTranslucent(OUT)), pose, light, bronze);
        // the writing lights when it is struck, and with every breath of the hum
        float runes = mends ? Mth.clamp(age / RinneBell.M_RINGS, 0f, 1f) * (since < 0 ? 0.8f : (float) Math.exp(-since / 26f) + 0.2f)
                : since < 0 ? 0.25f * down : Math.max((float) Math.exp(-since / 30f), 0.55f * (float) Math.exp(-(since % 10) / 5f)) * (1 - leaves);
        boolean asks = bell.asks() != 0;
        float time = bell.level().getGameTime() + Minecraft.getInstance().getFrameTime();
        if (runes > 0.02f || asks) {
            float written = asks ? 0.75f + 0.25f * Mth.sin(time * 0.24f) : runes;
            Tint words = (u, v, c) -> {
                float turn = asks ? 0.35f + 0.65f * Mth.clamp(1.6f * Mth.sin(u * Mth.TWO_PI * 2 - time * 0.16f), 0f, 1f) : 0.75f + 0.25f * Mth.sin(u * Mth.TWO_PI * 3 - age * 0.22f);
                c[0] = 1f;
                c[1] = mends ? 0.92f : 0.88f;
                c[2] = mends ? 0.66f : 1f;
                c[3] = written * turn * left(u, v, leaves);
            };
            VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(RUNES));
            sheet(glow, pose, SHELL, 0, COLS, 3, 5, 0.006f, LightTexture.FULL_BRIGHT, words);
            sheet(glow, pose, SHELL, 0, COLS, 31, 35, 0.006f, LightTexture.FULL_BRIGHT, words);
        }
        if (!mends) {
            float open = Mth.clamp((age - 12) / 4f, 0f, 1f);
            open *= 1 - 0.92f * hill((age - RinneBell.RINGS - 1.5f) / 3f); // it blinks when it is struck
            eyes(pose, buffers, open * (1 - Mth.clamp(leaves * 2.2f, 0f, 1f)));
            crack(bell, pose, buffers, age, leaves);
        }
    }

    // ---------------------------------------------------------------- the one at home

    /** A small warm bell in a frame of dark wood with a little roof. It swings when somebody has touched it, and hums light. */
    private void home(RinneBell bell, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float since = bell.age(partial), time = bell.level().getGameTime() + partial, size = bell.size(), struck = (float) Math.exp(-since / 26f);
        light = LightTexture.pack(Math.max(LightTexture.block(light), 9), LightTexture.sky(light)); // it lights its own frame
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-bell.face()));
        BlockState post = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), plank = Blocks.DARK_OAK_PLANKS.defaultBlockState(), stone = Blocks.POLISHED_ANDESITE.defaultBlockState();
        for (int side = -1; side <= 1; side += 2) {
            block(post, pose, buffers, light, side * 0.66f, 0.08f, 0, 0.13f, 2.22f, 0.13f, 0);
            block(stone, pose, buffers, light, side * 0.66f, 0, 0, 0.24f, 0.12f, 0.24f, 0);
            for (int way = -1; way <= 1; way += 2) { // the roof
                block(plank, pose, buffers, light, side * 0.46f, 2.34f, way * 0.17f, 0.94f, 0.06f, 0.40f, way * 24f);
            }
        }
        block(post, pose, buffers, light, 0, 2.06f, 0, 1.62f, 0.12f, 0.12f, 0);
        block(post, pose, buffers, light, 0, 2.24f, 0, 1.36f, 0.08f, 0.10f, 0);
        block(plank, pose, buffers, light, 0, 2.44f, 0, 1.96f, 0.07f, 0.12f, 0);
        pose.translate(0, RinneBell.HOME_LIFT, 0);
        pose.scale(size, size, size);
        float sway = 9f * struck * Mth.sin(since * 0.21f) + 0.7f * Mth.sin(time * 0.03f);
        pose.translate(0, TALL + 0.3f, 0);
        pose.mulPose(Axis.XP.rotationDegrees(sway));
        pose.translate(0, -TALL - 0.3f, 0);
        body(bell, pose, buffers, RinneBell.M_RINGS + since, since, 1f, 1f, 0f, true, light);
        pose.popPose();
        glow(pose, buffers, 0.42f + 0.5f * struck + 0.05f * Mth.sin(time * 0.08f));
    }

    /** Light on the ground under it. */
    private static void glow(PoseStack pose, MultiBufferSource buffers, float strong) {
        pose.pushPose();
        pose.translate(0, 0.02, 0);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        LittleMoonRenderer.ring(buffers.getBuffer(RenderType.lightning()), pose.last().pose(), 0f, 1.7f, 0xFFD98A, 0.34f * strong, 0xFFB050, 0f);
        pose.popPose();
    }

    /** A block squeezed into a bar: its middle at x and z, its foot at y; {@code tilt} degrees about its length. */
    private static void block(BlockState state, PoseStack pose, MultiBufferSource buffers, int light, float x, float y, float z, float wide, float high, float deep, float tilt) {
        pose.pushPose();
        pose.translate(x, y, z);
        if (tilt != 0) {
            pose.mulPose(Axis.XP.rotationDegrees(tilt));
        }
        pose.scale(wide, high, deep);
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** What is left of it while it goes: from the top down, in tatters. */
    private static float left(float u, float v, float leaves) {
        if (leaves <= 0) {
            return 1f;
        }
        float torn = 0.10f * Mth.sin(u * 37.7f + 3 * Mth.sin(v * 9)) + 0.07f * Mth.sin(u * 81.7f - v * 23);
        return Mth.clamp((v + torn - leaves * 1.35f + 0.22f) / 0.2f, 0f, 1f);
    }

    /** The loop it hangs from. */
    private static void handle(VertexConsumer out, PoseStack pose, int light, Tint tint) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float[] c = new float[4];
        tint.at(0.5f, 0f, c);
        int around = 12, sides = 6;
        for (int i = 0; i < around; i++) {
            for (int k = 0; k < sides; k++) {
                for (int q = 0; q < 4; q++) {
                    int ii = i + (q == 1 || q == 2 ? 1 : 0), kk = k + (q >= 2 ? 1 : 0);
                    float a = Mth.PI * ii / around, b = Mth.TWO_PI * kk / sides, thick = 0.075f + 0.03f * Mth.sin(a);
                    float r = 0.24f + thick * Mth.cos(b);
                    float nx = Mth.cos(a) * Mth.cos(b), ny = Mth.sin(a) * Mth.cos(b), nz = Mth.sin(b);
                    out.vertex(m, Mth.cos(a) * r, TALL - 0.02f + Mth.sin(a) * r * 1.25f, thick * nz * 1.3f).color(Mth.clamp(c[0], 0f, 1f), Mth.clamp(c[1], 0f, 1f), Mth.clamp(c[2], 0f, 1f), c[3])
                            .uv(ii / 24f, 0.84f + 0.1f * kk / sides).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
                }
            }
        }
    }

    /** The rim between outside and inside. */
    private static void lip(VertexConsumer out, PoseStack pose, int light, Tint tint) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float[] c = new float[4];
        for (int i = 0; i < COLS; i++) {
            for (int q = 0; q < 4; q++) {
                int ii = i + (q == 1 || q == 2 ? 1 : 0);
                float[] p = (q >= 2 ? LINING : SHELL)[ROWS][ii];
                tint.at(ii / (float) COLS, 1f, c);
                out.vertex(m, p[0], 0f, p[2]).color(Mth.clamp(c[0] * 0.7f, 0f, 1f), Mth.clamp(c[1] * 0.7f, 0f, 1f), Mth.clamp(c[2] * 0.7f, 0f, 1f), c[3])
                        .uv(ii / (float) COLS, q >= 2 ? 0.99f : 0.96f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, -1, 0).endVertex();
            }
        }
    }

    /** The lids open over rings. */
    private static void eyes(PoseStack pose, MultiBufferSource buffers, float open) {
        if (open < 0.03f) {
            return;
        }
        int i0 = COLS / 2 - 9, i1 = COLS / 2 + 9, j0 = 15, j1 = 21;
        float middle = 126f / 256f;
        VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(EYES));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        for (int j = j0; j < j1; j++) {
            for (int i = i0; i < i1; i++) {
                for (int q = 0; q < 4; q++) {
                    int ii = i + (q >= 2 ? 1 : 0), jj = j + (q == 1 || q == 2 ? 1 : 0);
                    float[] p = SHELL[jj][ii];
                    float v = jj / (float) ROWS, seen = middle + (v - middle) / Math.max(0.05f, open); // the lid moves, the eye behind it doesn't
                    boolean shut = Math.abs(v - middle) > 11.5f / 256f * open + 1f / ROWS;
                    glow.vertex(m, p[0] + p[3] * 0.012f, p[1] + p[4] * 0.012f, p[2] + p[5] * 0.012f).color(1f, 1f, 1f, shut ? 0f : 1f)
                            .uv(ii / (float) COLS, open > 0.98f ? v : seen).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(n, p[3], p[4], p[5]).endVertex();
                }
            }
        }
    }

    /** Its one weak place: a line that runs up from the lip and lets light through. */
    private static void crack(RinneBell bell, PoseStack pose, MultiBufferSource buffers, float age, float leaves) {
        float shows = Mth.clamp((age - RinneBell.FALLS) / 10f, 0f, 1f) * (1 - Mth.clamp(leaves * 3, 0f, 1f));
        if (shows <= 0) {
            return;
        }
        float at = (float) Math.toRadians(bell.face() - bell.crack()), pulse = 0.72f + 0.28f * Mth.sin(age * 0.33f);
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        for (int branch = 0; branch < 4; branch++) {
            RandomSource random = RandomSource.create(bell.getId() * 31L + branch);
            float a = at, v = 1f;
            if (branch > 0) {
                v = 1f - 0.13f * branch;
                a += 0.05f * (branch % 2 == 0 ? 1 : -1);
            }
            int steps = branch == 0 ? 11 : 4;
            for (int k = 0; k < steps; k++) {
                float a1 = a + (random.nextFloat() - 0.5f) * 0.26f + (branch == 0 ? (at - a) * 0.5f : 0.10f * (branch % 2 == 0 ? 1 : -1)), v1 = v - 0.035f - 0.02f * random.nextFloat();
                float thick = (branch == 0 ? 0.030f : 0.016f) * (1 - k / (float) steps), next = (branch == 0 ? 0.030f : 0.016f) * (1 - (k + 1) / (float) steps);
                for (int side = 0; side < 2; side++) { // through the wall: it shows inside as well
                    float puff = side == 0 ? 1.014f : 1 - RinneBell.WALL - 0.014f;
                    strip(glow, m, a, v, a1, v1, thick, next, puff, 0xF4EEFF, shows * pulse);
                    strip(glow, m, a, v, a1, v1, thick * 4.5f, next * 4.5f, puff, 0x8A5CFF, shows * pulse * 0.33f);
                }
                a = a1;
                v = v1;
            }
        }
    }

    private static void strip(VertexConsumer out, Matrix4f m, float a0, float v0, float a1, float v1, float w0, float w1, float puff, int color, float alpha) {
        float[][] p = {{a0 - w0, v0}, {a1 - w1, v1}, {a1 + w1, v1}, {a0 + w0, v0}};
        for (int way = 0; way < 2; way++) {
            for (int q = 0; q < 4; q++) {
                float[] c = p[way == 0 ? q : 3 - q];
                float u = 0.5f + c[0] / Mth.TWO_PI, r = (radius(Math.min(c[1], 1f)) + (puff > 1 ? relief(u - Mth.floor(u), c[1]) : 0f)) * puff;
                out.vertex(m, Mth.sin(c[0]) * r, (1 - c[1]) * TALL, Mth.cos(c[0]) * r).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (Mth.clamp(alpha, 0f, 1f) * 255)).endVertex();
            }
        }
    }

    /** A ring opens in the air like an eye that looks down, and the bell hangs out of it. */
    private static void gate(RinneBell bell, PoseStack pose, MultiBufferSource buffers, float age, float size, float lift, boolean mends) {
        float shuts = mends ? RinneBell.M_DOWN + 4 : RinneBell.RINGS + 5;
        float open = Mth.clamp((age - (mends ? 0 : 5)) / 8f, 0f, 1f) * (1 - Mth.clamp((age - shuts) / 10f, 0f, 1f));
        if (open <= 0) {
            return;
        }
        open = open * open * (3 - 2 * open);
        float high = size * RinneBell.HANGS + 3f + size * TALL * 0.8f, r = size * 1.75f * open;
        int light = mends ? 0xFFE3A0 : 0xCDBBFF, deep = mends ? 0xC98A3C : 0x5A3CC0;
        pose.pushPose();
        pose.translate(0, high, 0);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        Matrix4f m = pose.last().pose();
        LittleMoonRenderer.ring(buffers.getBuffer(RenderType.debugQuads()), m, 0f, r, mends ? 0x3A2408 : 0x050308, mends ? 0.75f : 0.97f, mends ? 0x3A2408 : 0x050308, mends ? 0.6f : 0.9f);
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        LittleMoonRenderer.ring(glow, m, r, r * 1.05f, 0xFFFFFF, 0.95f, light, 0.6f);
        LittleMoonRenderer.ring(glow, m, r * 1.05f, r * 1.7f, light, 0.38f, deep, 0f);
        for (int k = 0; k < 4; k++) {
            float t = Mth.frac(age * 0.03f + k / 4f), at = r * (1 - t);
            LittleMoonRenderer.ring(glow, m, at, at + size * 0.05f, light, 0.7f * open * t, light, 0.25f * t);
        }
        pose.popPose();
        if (lift + size * (TALL + 0.3f) < high) { // what it hangs from
            pose.pushPose();
            pose.translate(0, lift + size * (TALL + 0.25f), 0);
            float long_ = high - lift - size * (TALL + 0.25f), wide = size * 0.05f * open;
            for (int side = 0; side < 4; side++) {
                pose.mulPose(Axis.YP.rotationDegrees(90));
                Matrix4f r4 = pose.last().pose();
                rope(glow, r4, wide, long_, light, 0.75f * open);
                rope(glow, r4, wide * 3, long_, deep, 0.28f * open);
            }
            pose.popPose();
        }
    }

    private static void rope(VertexConsumer out, Matrix4f m, float wide, float tall, int color, float alpha) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255, a = (int) (alpha * 255);
        out.vertex(m, -wide, 0, 0).color(r, g, b, a).endVertex();
        out.vertex(m, wide, 0, 0).color(r, g, b, a).endVertex();
        out.vertex(m, wide, tall, 0).color(r, g, b, a).endVertex();
        out.vertex(m, -wide, tall, 0).color(r, g, b, a).endVertex();
    }

    /** The light goes out on the ground where it will stand. */
    private static void shade(PoseStack pose, MultiBufferSource buffers, float size, float dark) {
        if (dark <= 0) {
            return;
        }
        pose.pushPose();
        pose.translate(0, 0.06, 0);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        LittleMoonRenderer.ring(out, pose.last().pose(), 0f, size * 0.8f, 0x050308, dark, 0x050308, dark);
        LittleMoonRenderer.ring(out, pose.last().pose(), size * 0.8f, size * 1.35f, 0x050308, dark, 0x050308, 0f);
        pose.popPose();
    }

    /** It has no tongue: a beam on two ropes swings against it from its left. {@code since}: ticks since they met. */
    private static void beam(PoseStack pose, MultiBufferSource buffers, float since, float size, int light) {
        if (since < -13 || since > 22) {
            return;
        }
        float here = Mth.clamp((since + 13) / 5f, 0f, 1f) * (1 - Mth.clamp((since - 12) / 10f, 0f, 1f));
        float far;
        if (since < 0) {
            float t = Mth.clamp((since + 11) / 11f, 0f, 1f);
            far = size * (0.25f + 1.55f * Mth.cos(t * t * Mth.HALF_PI)); // drawn back, then let go
        } else {
            far = size * (0.25f + 0.75f * Mth.sin(Math.min(1f, since / 18f) * Mth.HALF_PI));
        }
        far -= size * 0.25f;
        float thick = size * 0.46f * here;
        int logs = 5;
        pose.pushPose();
        pose.translate(-(size * 1.03f + far), size * 0.72f + 0.05f * far * far / size, 0);
        for (int i = 0; i < logs; i++) {
            pose.pushPose();
            pose.scale(thick, thick, thick);
            pose.translate(-i - 1, -0.5, -0.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(BEAM, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (float along : new float[] {1.1f, 3.9f}) { // two bands of light hold it, and go up into nothing
            pose.pushPose();
            pose.translate(-along * thick, thick * 0.5f, 0);
            for (int side = 0; side < 4; side++) {
                pose.mulPose(Axis.YP.rotationDegrees(90));
                rope(glow, pose.last().pose(), size * 0.03f, size * 2.6f, 0xCDBBFF, 0.55f * here);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    /** One blow, and all of it goes. */
    private static void pieces(RinneBell bell, PoseStack pose, MultiBufferSource buffers, float t, float size, int light) {
        float left = 1 - Mth.clamp((t - RinneBell.PIECES + 24) / 22f, 0f, 1f);
        if (left <= 0) {
            return;
        }
        RandomSource random = RandomSource.create(bell.getId());
        VertexConsumer bronze = buffers.getBuffer(RenderType.entityCutoutNoCull(OUT)), polished = buffers.getBuffer(RenderType.entityCutoutNoCull(IN));
        float hot = (float) Math.exp(-t / 6f);
        Tint tint = (u, v, c) -> {
            c[0] = 1f;
            c[1] = 0.96f;
            c[2] = 1f;
            c[3] = 1f;
        };
        int wide = 8, tall = 6;
        for (int j = 0; j < ROWS; j += tall) {
            for (int i = 0; i < COLS; i += wide) {
                float[] p = SHELL[j + tall / 2][i + wide / 2];
                float x = p[0] * size, y = p[1] * size, z = p[2] * size, away = 0.10f + 0.20f * random.nextFloat();
                float vx = p[0] * away * (0.7f + 0.3f * size), vz = p[2] * away * (0.7f + 0.3f * size), vy = 0.12f + 0.34f * random.nextFloat();
                float floor = size * 0.10f, lands = (vy + Mth.sqrt(vy * vy + 2 * 0.045f * Math.max(0f, y - floor))) / 0.045f, s = Math.min(t, lands);
                float turnX = (random.nextFloat() - 0.5f) * 34, turnZ = (random.nextFloat() - 0.5f) * 34;
                pose.pushPose();
                pose.translate(x + vx * s, Math.max(floor, y + vy * s - 0.0225f * s * s), z + vz * s);
                pose.mulPose(Axis.XP.rotationDegrees(turnX * s));
                pose.mulPose(Axis.ZP.rotationDegrees(turnZ * s));
                pose.scale(size * left, size * left, size * left);
                pose.translate(-p[0], -p[1], -p[2]);
                sheet(bronze, pose, SHELL, i, i + wide, j, j + tall, 0f, light, tint);
                sheet(polished, pose, LINING, i, i + wide, j, j + tall, 0f, light, tint);
                pose.popPose();
            }
        }
        if (hot > 0.03f) { // the light that was in it
            pose.pushPose();
            pose.translate(0, size, 0);
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            for (int k = 0; k < 3; k++) {
                pose.mulPose(Axis.YP.rotationDegrees(60));
                LittleMoonRenderer.ring(glow, pose.last().pose(), 0f, size * (0.6f + t * 0.35f), 0xF4EEFF, hot, 0x8A5CFF, 0f);
            }
            pose.popPose();
        }
    }
}
