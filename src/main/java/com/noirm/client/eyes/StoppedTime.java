package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Tokoyo, the hour that doesn't pass: a clock of glass and old gold stands up behind the body with its wheels racing,
 * and everything in it stops at once, dust and all. When time comes back the hands run wild, the glass goes white along
 * its cracks and the whole face falls apart into its twelve hours.
 */
final class StoppedTime {
    /** Ticks its pieces keep falling after the body is let go. */
    static final int AFTER = 18;
    /** How long the wheels take to stop, and how long the hands run before it breaks. */
    private static final float STOPS = 11f, RUNS = 13f;
    private static final String[] HOURS = "午未申酉戌亥子丑寅卯辰巳".split("");
    private static final int GLASS = 0x120B24, GLASS_EDGE = 0x33204A, GOLD = 0xD9B15E, PALE = 0xFFF0C2, BRONZE = 0x6B4A20, SHADOW = 0x2A1A0C, RED = 0xE8202C;

    private StoppedTime() {}

    private static float in(ClientEyeArts.Held held, float time) {
        return Mth.clamp((time - held.since()) / 5f, 0f, 1f);
    }

    /** 0 while it holds, up to 1 when the last piece is gone. */
    private static float broken(ClientEyeArts.Held held, float time) {
        return Mth.clamp((time - held.until()) / AFTER, 0f, 1f);
    }

    /** How far the wheels have turned: racing, then dead still, then racing again. */
    private static float turned(ClientEyeArts.Held held, float time) {
        float age = Mth.clamp((time - held.since()) / STOPS, 0f, 1f), rest = 1f - age;
        float run = Math.max(0f, RUNS - (held.until() - time));
        float strain = age < 1f || run > 0 ? 0f : Mth.sin(time * 2.7f) * 0.012f + Mth.sin(time * 7.1f) * 0.006f;
        return 9f * (1f - rest * rest * rest) + run * run * 0.05f + strain;
    }

    /** Sets the stack where the face stands (always turned to whoever looks) and returns its radius. */
    private static float stand(PoseStack stack, Entity entity, ClientEyeArts.Held held, Camera camera, float partial, float time) {
        float in = in(held, time), ease = 1f - (1f - in) * (1f - in);
        Vec3 middle = entity.getPosition(partial).add(0, entity.getBbHeight() * 0.66, 0);
        Vec3 away = middle.subtract(camera.getPosition()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : away.normalize();
        Vec3 at = middle.add(away.scale(entity.getBbWidth() * 0.5 + 0.55));
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(Axis.YP.rotation((float) Math.atan2(-away.x, -away.z)));
        return Math.max(1.4f, entity.getBbHeight() * 0.86f) * (0.6f + 0.4f * ease);
    }

    /** Moves the stack to where hour {@code i}'s piece of the face has got to. */
    private static void piece(PoseStack stack, int i, float r, float broken) {
        if (broken <= 0) {
            return;
        }
        float t = middleOf(i), odd = Mth.sin(i * 7.7f) * 0.5f + 0.5f, out = (float) Math.pow(broken, 0.6) * r * (0.5f + 0.7f * odd);
        stack.translate(Mth.cos(t) * out, Mth.sin(t) * out + broken * r * 0.35f - broken * broken * r * (1.6f + odd), broken * r * (odd - 0.2f) * 1.4f);
        float cx = Mth.cos(t) * r * 0.6f, cy = Mth.sin(t) * r * 0.6f;
        stack.translate(cx, cy, 0);
        stack.mulPose(Axis.of(new org.joml.Vector3f(Mth.sin(i * 3.1f), Mth.cos(i * 5.3f), 0.4f).normalize()).rotation(broken * (2.5f + 3f * odd)));
        stack.scale(1f - 0.4f * broken, 1f - 0.4f * broken, 1f);
        stack.translate(-cx, -cy, 0);
    }

    private static float middleOf(int hour) {
        return Mth.HALF_PI - hour * Mth.TWO_PI / 12f;
    }

    static void draw(PoseStack stack, VertexConsumer out, Entity entity, ClientEyeArts.Held held, Camera camera, float partial, float time) {
        float broken = broken(held, time), in = in(held, time) * (1f - broken * broken), turn = turned(held, time), left = held.until() - time;
        if (in <= 0) {
            return;
        }
        dust(stack, out, entity, held, camera, partial, time, in, broken);
        stack.pushPose();
        float r = stand(stack, entity, held, camera, partial, time);
        if (broken <= 0) {
            gear(stack, out, -r * 0.52f, -r * 0.60f, r * 0.62f, 16, turn * 0.5f, in, -0.16f);
            gear(stack, out, r * 0.70f, r * 0.42f, r * 0.44f, 12, -turn * 0.72f, in, -0.11f);
            gear(stack, out, -r * 0.78f, r * 0.50f, r * 0.30f, 9, -turn * 1.05f, in, -0.13f);
        }
        float white = Mth.clamp(1f - left / RUNS, 0f, 1f);
        for (int i = 0; i < 12; i++) {
            stack.pushPose();
            piece(stack, i, r, broken);
            hour(out, stack.last().pose(), i, r, in, white);
            stack.popPose();
        }
        if (broken <= 0) {
            Matrix4f m = stack.last().pose();
            hand(out, m, middleOf(0) - turn * 0.085f + 0.4f, r * 0.44f, r * 0.06f, 0.05f, in, GOLD);
            hand(out, m, middleOf(0) - turn, r * 0.66f, r * 0.045f, 0.075f, in, GOLD);
            hand(out, m, middleOf(0) - turn * 3.1f, r * 0.80f, r * 0.018f, 0.10f, in, RED);
            for (int i = 0; i < 12; i++) {
                float t0 = Mth.TWO_PI * i / 12, t1 = Mth.TWO_PI * (i + 1) / 12;
                EyeArtsRenderer.plane(out, m, t0, t1, 0, r * 0.055f, 0.11f, tone(RED, in), tone(0x700810, in));
                EyeArtsRenderer.plane(out, m, t0, t1, r * 0.055f, r * 0.085f, 0.09f, tone(PALE, in), tone(BRONZE, in));
            }
            cracks(out, m, r, Mth.clamp((time - held.since() - STOPS + 3f) / 3f, 0f, 1f), white, in);
        }
        stack.popPose();
    }

    /** One of the twelve: a wedge of dark glass, its stretch of the rim, its marks. */
    private static void hour(VertexConsumer out, Matrix4f m, int hour, float r, float in, float white) {
        float from = middleOf(hour) - Mth.TWO_PI / 24f;
        int parts = 5;
        for (int k = 0; k < parts; k++) {
            float t0 = from + Mth.TWO_PI / 12f * k / parts, t1 = from + Mth.TWO_PI / 12f * (k + 1) / parts;
            EyeArtsRenderer.plane(out, m, t0, t1, 0, r * 0.86f, 0f, tone(mix(GLASS, 0xFFFFFF, white * 0.5f), (0.55f + 0.2f * white) * in), tone(mix(GLASS_EDGE, 0xFFFFFF, white * 0.7f), 0.8f * in));
            EyeArtsRenderer.plane(out, m, t0, t1, r * 0.86f, r * 0.885f, 0.03f, tone(SHADOW, in), tone(BRONZE, in));
            // the rim stands out from the glass: a slope up, a flat, a slope down
            slope(out, m, t0, t1, r * 0.885f, 0.03f, r * 0.915f, 0.07f, tone(lit(BRONZE, t0, -1), in), tone(lit(GOLD, t0, -1), in));
            slope(out, m, t0, t1, r * 0.915f, 0.07f, r * 0.965f, 0.07f, tone(lit(GOLD, t0, 0), in), tone(lit(PALE, t0, 0), in));
            slope(out, m, t0, t1, r * 0.965f, 0.07f, r, 0f, tone(lit(GOLD, t0, 1), in), tone(lit(SHADOW, t0, 1), in));
            slope(out, m, t0, t1, r, 0f, r * 0.95f, -0.08f, tone(SHADOW, in), tone(SHADOW, in));
            float t = from + Mth.TWO_PI / 12f * (k + 0.5f) / parts;
            boolean whole = k == 2;
            float w = whole ? 0.028f : 0.008f;
            EyeArtsRenderer.plane(out, m, t - w, t + w, r * (whole ? 0.77f : 0.81f), r * 0.85f, 0.012f, tone(whole ? PALE : 0x9A8660, in), tone(whole ? GOLD : 0x9A8660, in));
        }
        for (int k = 0; k < 3; k++) { // a thin inner ring the hours are written round
            float t0 = from + Mth.TWO_PI / 36f * k, t1 = from + Mth.TWO_PI / 36f * (k + 1);
            EyeArtsRenderer.plane(out, m, t0, t1, r * 0.475f, r * 0.49f, 0.012f, tone(GOLD, 0.7f * in), tone(GOLD, 0.7f * in));
            EyeArtsRenderer.plane(out, m, t0, t1, r * 0.20f, r * 0.21f, 0.012f, tone(GOLD, 0.5f * in), tone(GOLD, 0.5f * in));
        }
    }

    /** Lit from above and the left. */
    private static int lit(int color, float t, int side) {
        float light = 0.72f + 0.38f * Mth.cos(t - 2.2f) * (side == 0 ? 0.6f : side);
        return mix(0x000000, color, Mth.clamp(light, 0.25f, 1f));
    }

    private static void slope(VertexConsumer out, Matrix4f m, float t0, float t1, float in, float zIn, float ex, float zEx, int inner, int outer) {
        float x0 = Mth.cos(t0), y0 = Mth.sin(t0), x1 = Mth.cos(t1), y1 = Mth.sin(t1);
        EyeArtsRenderer.vertex(out, m, x0 * in, y0 * in, zIn, inner);
        EyeArtsRenderer.vertex(out, m, x1 * in, y1 * in, zIn, inner);
        EyeArtsRenderer.vertex(out, m, x1 * ex, y1 * ex, zEx, outer);
        EyeArtsRenderer.vertex(out, m, x0 * ex, y0 * ex, zEx, outer);
    }

    private static void hand(VertexConsumer out, Matrix4f m, float turn, float far, float wide, float z, float in, int color) {
        float c = Mth.cos(turn), s = Mth.sin(turn), mid = far * 0.74f, back = -far * 0.2f;
        int bright = tone(mix(color, 0xFFFFFF, 0.35f), in), dim = tone(mix(0x000000, color, 0.6f), in);
        for (int side = -1; side <= 1; side += 2) { // a ridge down its length: one half in light, one in shade
            float w = wide * side;
            EyeArtsRenderer.quad(out, m, c * back, s * back, z, c * mid - s * w, s * mid + c * w, z, c * far, s * far, z, c * mid * 0.5f, s * mid * 0.5f, z + 0.02f, side > 0 ? bright : dim);
        }
        float cx = c * far * 0.52f, cy = s * far * 0.52f; // and a ring let into it
        if (wide > 0.03f) {
            for (int i = 0; i < 12; i++) {
                float t0 = Mth.TWO_PI * i / 12, t1 = Mth.TWO_PI * (i + 1) / 12, a = wide * 1.1f, b = wide * 1.7f;
                EyeArtsRenderer.quad(out, m, cx + Mth.cos(t0) * a, cy + Mth.sin(t0) * a, z + 0.012f, cx + Mth.cos(t1) * a, cy + Mth.sin(t1) * a, z + 0.012f,
                        cx + Mth.cos(t1) * b, cy + Mth.sin(t1) * b, z + 0.012f, cx + Mth.cos(t0) * b, cy + Mth.sin(t0) * b, z + 0.012f, i < 6 ? bright : dim);
            }
        }
    }

    private static void gear(PoseStack stack, VertexConsumer out, float x, float y, float r, int teeth, float turn, float in, float z) {
        stack.pushPose();
        stack.translate(x, y, z);
        stack.mulPose(Axis.ZP.rotation(turn));
        Matrix4f m = stack.last().pose();
        for (int i = 0; i < teeth; i++) {
            float step = Mth.TWO_PI / teeth, t0 = i * step, t1 = t0 + step * 0.5f, t2 = t0 + step;
            int face = tone(lit(BRONZE, t0 + turn, 0), 0.95f * in), edge = tone(lit(GOLD, t0 + turn, 0), 0.95f * in);
            EyeArtsRenderer.plane(out, m, t0, t1, r * 0.66f, r, 0f, face, edge);
            EyeArtsRenderer.plane(out, m, t1, t2, r * 0.66f, r * 0.84f, 0f, face, edge);
            EyeArtsRenderer.plane(out, m, t0, t2, r * 0.60f, r * 0.68f, 0.01f, tone(SHADOW, in), face);
            EyeArtsRenderer.plane(out, m, t0, t2, r * 0.14f, r * 0.24f, 0.01f, edge, face);
        }
        for (int i = 0; i < 5; i++) { // spokes
            float t = Mth.TWO_PI * i / 5, c = Mth.cos(t), s = Mth.sin(t), w = r * 0.045f;
            EyeArtsRenderer.quad(out, m, c * r * 0.2f - s * w, s * r * 0.2f + c * w, 0, c * r * 0.64f - s * w, s * r * 0.64f + c * w, 0,
                    c * r * 0.64f + s * w, s * r * 0.64f - c * w, 0, c * r * 0.2f + s * w, s * r * 0.2f - c * w, 0, tone(BRONZE, 0.95f * in));
        }
        stack.popPose();
    }

    private static void cracks(VertexConsumer out, Matrix4f m, float r, float grown, float white, float in) {
        for (int arm = 0; arm < 7; arm++) {
            float t = arm * 0.93f + 0.3f, x = 0, y = 0;
            for (int j = 1; j <= 6 && j <= grown * 3 + white * 3 + 0.01f; j++) {
                float bend = t + Mth.sin(arm * 7.3f + j * 4.1f) * 0.4f, far = r * 0.145f * j, thin = r * (0.007f + 0.009f * white) * (1.3f - j * 0.14f);
                float nx = Mth.cos(bend) * far, ny = Mth.sin(bend) * far, sx = Mth.sin(bend) * thin, sy = -Mth.cos(bend) * thin;
                EyeArtsRenderer.quad(out, m, x - sx, y - sy, 0.03f, x + sx, y + sy, 0.03f, nx + sx * 0.7f, ny + sy * 0.7f, 0.03f, nx - sx * 0.7f, ny - sy * 0.7f, 0.03f,
                        tone(0xF2F6FF, (0.7f + 0.3f * white) * in));
                x = nx;
                y = ny;
            }
        }
    }

    /** What was in the air when it stopped still hangs there: grains of dust and slips of light, falling again only at the end. */
    private static void dust(PoseStack stack, VertexConsumer out, Entity entity, ClientEyeArts.Held held, Camera camera, float partial, float time, float in, float broken) {
        Vec3 feet = entity.getPosition(partial);
        float age = Mth.clamp((time - held.since()) / STOPS, 0f, 1f), rest = (1f - age) * (1f - age), wide = entity.getBbWidth() * 0.5f + 1.3f, tall = entity.getBbHeight() + 0.9f;
        for (int i = 0; i < 54; i++) {
            float a = hash(i, 1) * Mth.TWO_PI, d = wide * Mth.sqrt(0.12f + 0.88f * hash(i, 2)), y = tall * hash(i, 3);
            float fall = broken * broken * (1.2f + hash(i, 4)) - rest * (1.5f + hash(i, 5) * 2f);
            Vec3 at = feet.add(Mth.cos(a + rest * 1.6f) * d, Math.max(0.03f, y - fall), Mth.sin(a + rest * 1.6f) * d);
            boolean slip = i % 5 == 0;
            float s = slip ? 0.016f : 0.014f + 0.016f * hash(i, 6);
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            stack.mulPose(camera.rotation());
            if (slip) {
                stack.mulPose(Axis.ZP.rotation(hash(i, 7) * 6f));
            }
            float len = slip ? s * 6f : s;
            EyeArtsRenderer.quad(out, stack.last().pose(), -s, 0, 0, 0, -len, 0, s, 0, 0, 0, len, 0, tone(i % 3 == 0 ? PALE : i % 3 == 1 ? 0xD8D4F0 : GOLD, 0.85f * in));
            stack.popPose();
        }
    }

    /** The hours written on the face, and the light of the ring that shut in on the body. */
    static void letters(PoseStack stack, MultiBufferSource buffers, Entity entity, ClientEyeArts.Held held, Camera camera, float partial, float time) {
        float broken = broken(held, time), in = in(held, time) * (1f - broken * broken);
        if (in < 0.05f) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        stack.pushPose();
        float r = stand(stack, entity, held, camera, partial, time);
        for (int i = 0; i < 12; i++) {
            stack.pushPose();
            piece(stack, i, r, broken);
            float t = middleOf(i), s = r * 0.021f;
            stack.translate(Mth.cos(t) * r * 0.635f, Mth.sin(t) * r * 0.635f, 0.02);
            stack.scale(s, -s, s);
            font.drawInBatch(HOURS[i], -font.width(HOURS[i]) / 2f + 0.5f, -4f, tone(i % 3 == 0 ? PALE : GOLD, Math.max(0.05f, in)), false, stack.last().pose(), buffers,
                    Font.DisplayMode.NORMAL, 0, 0xF000F0);
            stack.popPose();
        }
        stack.popPose();
    }

    /** On the ground: a sundial's ring, its sixty strokes turning until they stop. */
    static void ground(PoseStack stack, VertexConsumer glow, Entity entity, ClientEyeArts.Held held, float partial, float time) {
        float broken = broken(held, time), in = in(held, time) * (1f - broken), turn = turned(held, time) * 0.4f;
        float r = (entity.getBbWidth() * 0.5f + 1.05f) * (1f + 1.1f * (1f - in(held, time)) + broken * 1.6f);
        Vec3 at = entity.getPosition(partial);
        stack.pushPose();
        stack.translate(at.x, at.y + 0.04, at.z);
        stack.mulPose(Axis.XP.rotation(Mth.HALF_PI));
        Matrix4f m = stack.last().pose();
        EyeArtsRenderer.ring(glow, m, r * 0.93f, r * 0.97f, r * 1.08f, 0xF0D8A0, 0.75f * in, 48, 0f, 0f);
        EyeArtsRenderer.ring(glow, m, r * 0.62f, r * 0.64f, r * 0.68f, 0xF0D8A0, 0.4f * in, 36, 0f, 0f);
        for (int i = 0; i < 60; i++) {
            float t = turn + i * Mth.TWO_PI / 60f;
            boolean hour = i % 5 == 0;
            int c = tone(hour ? 0xFFF0C8 : 0xC8A060, (hour ? 0.8f : 0.35f) * in);
            EyeArtsRenderer.band(glow, m, t - (hour ? 0.016f : 0.006f), t + (hour ? 0.016f : 0.006f), r * (hour ? 0.74f : 0.83f), r * 0.91f, c, c, c, c);
        }
        stack.popPose();
    }

    private static float hash(int i, int k) {
        float v = Mth.sin(i * 12.9898f + k * 78.233f) * 43758.547f;
        return v - Mth.floor(v);
    }

    private static int mix(int a, int b, float t) {
        return Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255)) << 16 | Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255)) << 8 | Math.round(Mth.lerp(t, a & 255, b & 255));
    }

    private static int tone(int rgb, float alpha) {
        return EyeArtsRenderer.tone(rgb, alpha);
    }
}
