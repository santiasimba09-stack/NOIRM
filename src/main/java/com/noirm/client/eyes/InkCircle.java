package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.dojutsu.ForbiddenPackets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Izanami's circle: one brush stroke on the ground, drawn by the feet of the one who can't leave it, again and again over
 * itself, darker every time round. Where they strike the same blow a stroke stays hanging in the air. When they accept it
 * the circle opens and the ink lifts off the ground.
 */
public final class InkCircle {
    private static final int PARTS = 72, HAIRS = 7, LEAVES = 40;

    private static final class Drawn {
        ForbiddenPackets.Loop loop;
        float since, gone = -1;
    }

    private static final Map<Integer, Drawn> CIRCLES = new HashMap<>();

    private InkCircle() {}

    public static void accept(ForbiddenPackets.Loop loop) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == loop.entity()) {
            DreamView.loop(loop.lap(), loop.ticks());
        }
        Drawn drawn = CIRCLES.computeIfAbsent(loop.entity(), k -> new Drawn());
        if (loop.ticks() <= 0) {
            if (drawn.loop == null) {
                CIRCLES.remove(loop.entity());
            } else if (drawn.gone < 0) {
                drawn.gone = ClientEyeArts.now();
            }
            return;
        }
        drawn.loop = loop;
        drawn.since = ClientEyeArts.now();
        drawn.gone = -1;
    }

    static void clear() {
        CIRCLES.clear();
    }

    static void draw(PoseStack stack, VertexConsumer out, float time) {
        for (Iterator<Drawn> it = CIRCLES.values().iterator(); it.hasNext(); ) {
            Drawn d = it.next();
            float t = time - d.since;
            if (d.gone < 0 && t > d.loop.ticks()) {
                d.gone = d.since + d.loop.ticks();
            }
            float leaving = d.gone < 0 ? 0 : (time - d.gone - 12) / LEAVES;
            if (leaving >= 1) {
                it.remove();
                continue;
            }
            stack.pushPose();
            Vec3 c = d.loop.centre();
            stack.translate(c.x, c.y + 0.03, c.z);
            Matrix4f m = stack.last().pose();
            float walked = Math.min(t, d.gone < 0 ? t : d.gone - d.since);
            int laps = Mth.ceil(walked / d.loop.lap());
            for (int i = 0; i < laps; i++) {
                float sweep = Mth.clamp(walked / d.loop.lap() - i, 0f, 1f);
                ring(m, out, d.loop, i, sweep, Math.max(0, leaving));
                if (sweep > 0.5f) {
                    slash(m, out, d.loop, i, Mth.clamp((sweep - 0.5f) * d.loop.lap() / 4f, 0f, 1f), Math.max(0, leaving));
                }
            }
            stack.popPose();
        }
    }

    /** One time round with a wide brush: seven bundles of hairs, wet at first, running dry toward the end. */
    private static void ring(Matrix4f m, VertexConsumer out, ForbiddenPackets.Loop loop, int lap, float sweep, float leaving) {
        float wide = 0.17f + 0.03f * (lap % 3), r0 = loop.radius() * (1f + 0.035f * (lap % 2 == 0 ? lap : -lap) * 0.6f), lift = leaving * leaving;
        int upto = Mth.ceil(PARTS * sweep);
        for (int i = 0; i < upto; i++) {
            float s = i / (float) PARTS, e = Math.min(sweep, (i + 1) / (float) PARTS);
            if (s < leaving * 1.05f - 0.05f * hash(i, lap)) {
                continue; // the circle opens where it began
            }
            float a = loop.from() + Mth.TWO_PI * s, b = loop.from() + Mth.TWO_PI * e;
            float full = Math.min(1f, s * 9f + 0.35f) * (1f - 0.45f * s), next = Math.min(1f, e * 9f + 0.35f) * (1f - 0.45f * e);
            for (int h = 0; h < HAIRS; h++) {
                float dry = s * 0.95f - 0.25f;
                if (hash(i / 3 + h * 31, lap * 17 + h) < dry * dry * (h % 2 == 0 ? 0.9f : 1.3f)) {
                    continue;
                }
                float at = (h / (float) (HAIRS - 1) - 0.5f) * 2f, hair = wide / HAIRS * 1.25f;
                float ra = r0 + at * wide * full + 0.03f * Mth.sin(a * 3 + lap * 2f), rb = r0 + at * wide * next + 0.03f * Mth.sin(b * 3 + lap * 2f);
                float y = 0.004f * lap + 0.0015f * h + lift * (0.5f + 1.6f * hash(i, h)), alpha = (0.66f + 0.3f * hash(h, lap)) * (1f - leaving);
                int ink = lap > 0 && h == 3 ? 0x4A0610 : 0x090507;
                quad(m, out, a, b, ra - hair, ra + hair, rb - hair, rb + hair, y, EyeArtsRenderer.tone(ink, alpha));
            }
        }
    }

    private static void quad(Matrix4f m, VertexConsumer out, float a, float b, float a0, float a1, float b0, float b1, float y, int c) {
        EyeArtsRenderer.quad(out, m, Mth.cos(a) * a0, y, Mth.sin(a) * a0, Mth.cos(a) * a1, y, Mth.sin(a) * a1,
                Mth.cos(b) * b1, y, Mth.sin(b) * b1, Mth.cos(b) * b0, y, Mth.sin(b) * b0, c);
    }

    /** The blow, left hanging: a crescent of ink across the path, half a round from where it began. */
    private static void slash(Matrix4f m, VertexConsumer out, ForbiddenPackets.Loop loop, int lap, float cut, float leaving) {
        float at = loop.from() + Mth.PI + 0.05f * lap, cx = Mth.cos(at) * loop.radius(), cz = Mth.sin(at) * loop.radius();
        float dx = Mth.cos(at + Mth.HALF_PI), dz = Mth.sin(at + Mth.HALF_PI), ox = Mth.cos(at), oz = Mth.sin(at);
        int n = 20;
        for (int i = 0; i < n * cut; i++) {
            float s = i / (float) n, e = (i + 1) / (float) n;
            for (int h = 0; h < 3; h++) {
                float k = 0.62f + 0.035f * h + 0.03f * lap, p = Mth.lerp(s, -1.15f, 1.15f), q = Mth.lerp(e, -1.15f, 1.15f);
                float wa = 0.05f * Mth.sin(s * Mth.PI) * (1.3f - 0.4f * h), wb = 0.05f * Mth.sin(e * Mth.PI) * (1.3f - 0.4f * h);
                float fall = leaving * (0.4f + hash(i, h));
                Vec3 a = new Vec3(cx + dx * Mth.cos(p) * k + ox * Mth.sin(p) * k, 1.25 + Mth.sin(p) * 0.42 + fall, cz + dz * Mth.cos(p) * k + oz * Mth.sin(p) * k);
                Vec3 b = new Vec3(cx + dx * Mth.cos(q) * k + ox * Mth.sin(q) * k, 1.25 + Mth.sin(q) * 0.42 + fall, cz + dz * Mth.cos(q) * k + oz * Mth.sin(q) * k);
                int c = EyeArtsRenderer.tone(h == 1 ? 0x5A0814 : 0x090507, (0.35f + 0.14f * lap) * (1f - leaving));
                EyeArtsRenderer.ribbon(out, m, a.add(0, wa, 0), a.add(0, -wa, 0), b.add(0, -wb, 0), b.add(0, wb, 0), c);
            }
        }
    }

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }
}
