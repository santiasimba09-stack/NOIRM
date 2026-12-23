package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Yasakani: a red cord wound round two bodies and hung between them, strung with curved beads of polished stone. When
 * the one who tied it is hurt the pain can be seen going across, bead by bead.
 */
final class SoulCord {
    private static final int STEPS = 11, SIDES = 9;
    /** The bead, once: points and outward directions, ring by ring from the round head to the tip of the tail. */
    private static final Vector3f[][] SKIN = new Vector3f[STEPS + 1][SIDES], OUT = new Vector3f[STEPS + 1][SIDES];
    private static final int STONE = 0xC4102A, STONE_DARK = 0x3C040E, STONE_LIGHT = 0xFFC9C4, THREAD = 0xB8152A, THREAD_DARK = 0x560512;

    static {
        for (int i = 0; i <= STEPS; i++) {
            // the middle line: a hook, wide at its head; the first rings close the head into a ball
            float s = i / (float) STEPS, bend = Mth.lerp(s, 2.0f, -1.35f), arc = 0.58f;
            float cx = Mth.cos(bend) * arc, cy = Mth.sin(bend) * arc;
            float head = Mth.sqrt(Mth.clamp(1f - (float) Math.pow(1f - Math.min(1f, s / 0.28f), 2), 0f, 1f));
            float wide = 0.44f * head * (float) Math.pow(1f - s * 0.97f, 0.62);
            Vector3f flat = new Vector3f(Mth.cos(bend), Mth.sin(bend), 0), deep = new Vector3f(0, 0, 1);
            for (int j = 0; j < SIDES; j++) {
                float a = Mth.TWO_PI * j / SIDES;
                Vector3f way = new Vector3f(flat).mul(Mth.cos(a)).add(new Vector3f(deep).mul(Mth.sin(a) * 0.72f));
                SKIN[i][j] = new Vector3f(cx, cy, 0).add(new Vector3f(way).mul(wide));
                OUT[i][j] = new Vector3f(flat).mul(Mth.cos(a) * 0.72f).add(new Vector3f(deep).mul(Mth.sin(a))).normalize();
            }
        }
    }

    private SoulCord() {}

    static void draw(PoseStack stack, VertexConsumer out, Entity a, Entity b, ClientEyeArts.Held held, Camera camera, float partial, float time) {
        float alpha = Mth.clamp((held.until() - time) / 10f, 0f, 1f), ties = Mth.clamp((time - held.since()) / 12f, 0f, 1f);
        if (alpha <= 0) {
            return;
        }
        List<Vec3> line = line(a, b, partial, time, ties);
        Vec3 eye = camera.getPosition();
        Matrix4f m = stack.last().pose();
        float pain = pain(a, partial);
        for (int strand = 0; strand < 2; strand++) {
            Vec3 last = null, side = null;
            for (int i = 0; i < line.size(); i++) {
                Vec3 along = line.get(Math.min(i + 1, line.size() - 1)).subtract(line.get(Math.max(0, i - 1))).normalize();
                Vec3 u = along.cross(new Vec3(0.13, 1, 0.09)).normalize(), v = along.cross(u);
                float wind = i * 0.75f + strand * Mth.PI;
                Vec3 p = line.get(i).add(u.scale(Mth.cos(wind) * 0.022)).add(v.scale(Mth.sin(wind) * 0.022));
                Vec3 wide = along.cross(eye.subtract(p)).normalize().scale(0.021);
                if (last != null) {
                    float lit = glow(i / (float) line.size(), pain);
                    int c = EyeArtsRenderer.tone(mix(Mth.cos(wind) > 0 ? THREAD : THREAD_DARK, 0xFFE0D8, lit), alpha * EyeArtsRenderer.clear(p, eye));
                    EyeArtsRenderer.ribbon(out, m, last.add(side), last.subtract(side), p.subtract(wide), p.add(wide), c);
                }
                last = p;
                side = wide;
            }
        }
        double walked = 0, next = 0.3;
        int n = 0;
        for (int i = 1; i < line.size(); i++) {
            Vec3 p = line.get(i - 1), q = line.get(i);
            walked += p.distanceTo(q);
            if (walked < next) {
                continue;
            }
            boolean big = n % 4 == 0;
            next += 0.42;
            float lit = glow(i / (float) line.size(), pain);
            float r = (big ? 0.19f : 0.115f) * (1f + 0.35f * lit) * EyeArtsRenderer.clear(q, eye);
            if (r > 0.02f) {
                stack.pushPose();
                stack.translate(q.x, q.y, q.z);
                Vec3 along = q.subtract(p);
                stack.mulPose(Axis.YP.rotation((float) Math.atan2(along.x, along.z) + Mth.HALF_PI + 0.5f * Mth.sin(time * 0.07f + n * 1.3f)));
                stack.mulPose(Axis.ZP.rotation(0.22f * Mth.sin(time * 0.13f + n * 1.7f) + lit * 0.8f * Mth.sin(time * 1.9f + n)));
                stack.scale(r, r, r);
                stack.translate(0.22f, -0.55f, 0); // it hangs from the hole in its head
                bead(stack, out, alpha, lit, big);
                stack.popPose();
            }
            n++;
        }
    }

    /** The light that goes over with the pain. */
    static void light(PoseStack stack, VertexConsumer glow, Entity a, Entity b, ClientEyeArts.Held held, Camera camera, float partial, float time) {
        float pain = pain(a, partial), alpha = Mth.clamp((held.until() - time) / 10f, 0f, 1f);
        if (alpha <= 0) {
            return;
        }
        List<Vec3> line = line(a, b, partial, time, Mth.clamp((time - held.since()) / 12f, 0f, 1f));
        Vec3 eye = camera.getPosition(), last = null, side = null;
        Matrix4f m = stack.last().pose();
        int none = 0xFF2038;
        for (int i = 0; i < line.size(); i += 2) {
            Vec3 p = line.get(i);
            Vec3 along = line.get(Math.min(i + 1, line.size() - 1)).subtract(line.get(Math.max(0, i - 1)));
            float lit = glow(i / (float) line.size(), pain);
            Vec3 wide = along.cross(eye.subtract(p)).normalize().scale(0.10 + 0.22 * lit);
            if (last != null) {
                int c = EyeArtsRenderer.tone(mix(0xE01830, 0xFFC0A8, lit), alpha * (0.16f + 0.75f * lit) * EyeArtsRenderer.clear(p, eye));
                for (int s = -1; s <= 1; s += 2) {
                    face(glow, m, last, p, p.add(wide.scale(s)), last.add(side.scale(s)), c, none);
                }
            }
            last = p;
            side = wide;
        }
    }

    private static void face(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int core, int edge) {
        for (int way = 0; way < 2; way++) {
            Vec3[] p = way == 0 ? new Vec3[] {a, b, c, d} : new Vec3[] {d, c, b, a};
            for (int i = 0; i < 4; i++) {
                boolean in = way == 0 ? i < 2 : i > 1;
                EyeArtsRenderer.vertex(out, m, (float) p[i].x, (float) p[i].y, (float) p[i].z, in ? core : edge);
            }
        }
    }

    /** Where a pulse is on its way across: 0-1, or -1 when nothing hurts. */
    private static float pain(Entity from, float partial) {
        return from instanceof LivingEntity living && living.hurtTime > 0 ? 1f - (living.hurtTime - partial) / 10f : -1f;
    }

    private static float glow(float at, float pain) {
        return pain < 0 ? 0f : Mth.clamp(1f - Math.abs(at - pain * 1.15f) * 7f, 0f, 1f);
    }

    /** Round {@code a}, across, round {@code b}: the whole cord, growing from the one who ties it. */
    private static List<Vec3> line(Entity a, Entity b, float partial, float time, float ties) {
        List<Vec3> line = new ArrayList<>();
        Vec3 from = a.getPosition(partial), to = b.getPosition(partial);
        float toB = (float) Math.atan2(to.z - from.z, to.x - from.x);
        coil(line, a, from, toB, time, false);
        List<Vec3> end = new ArrayList<>();
        coil(end, b, to, toB + Mth.PI, time, true);
        Vec3 start = line.get(line.size() - 1), way = end.get(0).subtract(start);
        float sag = (float) Math.min(1.1, way.length() * 0.09) * (1f - 0.35f * Math.max(0f, Mth.sin(time * 0.35f)));
        int parts = Mth.clamp((int) (way.length() * 9), 10, 150);
        for (int i = 1; i < parts; i++) {
            float t = i / (float) parts;
            line.add(start.add(way.scale(t)).add(0, -sag * Mth.sin(t * Mth.PI) + 0.03 * Mth.sin(time * 0.3f + t * 14f), 0));
        }
        line.addAll(end);
        return ties >= 1f ? line : new ArrayList<>(line.subList(0, Math.max(3, Math.round(line.size() * ties))));
    }

    /** Two and a half turns round a body, tightening a little as it breathes; it leaves toward the other. */
    private static void coil(List<Vec3> line, Entity body, Vec3 feet, float toward, float time, boolean arriving) {
        float r = body.getBbWidth() * 0.5f + 0.09f + 0.015f * Mth.sin(time * 0.15f), low = body.getBbHeight() * 0.42f, high = body.getBbHeight() * 0.72f;
        int parts = 46;
        for (int i = 0; i <= parts; i++) {
            float t = i / (float) parts, s = arriving ? t : 1f - t, angle = toward + s * 5f * Mth.PI;
            line.add(feet.add(Mth.cos(angle) * r, Mth.lerp(s, high, low), Mth.sin(angle) * r));
        }
    }

    private static void bead(PoseStack stack, VertexConsumer out, float alpha, float lit, boolean big) {
        Matrix4f m = stack.last().pose();
        int[][] tones = new int[STEPS + 1][SIDES];
        Vector3f n = new Vector3f();
        for (int i = 0; i <= STEPS; i++) {
            for (int j = 0; j < SIDES; j++) {
                stack.last().normal().transform(OUT[i][j], n).normalize();
                float light = Mth.clamp(n.x * -0.42f + n.y * 0.72f + n.z * 0.55f, 0f, 1f), shine = (float) Math.pow(Mth.clamp(n.x * -0.25f + n.y * 0.5f + n.z * 0.83f, 0f, 1f), 14);
                float rim = (float) Math.pow(1f - Math.abs(n.z), 2.5) * 0.35f; // light through the edge of the stone
                int c = mix(STONE_DARK, big ? STONE : 0x9C0C3A, 0.18f + 0.82f * light);
                c = mix(c, 0xFF5A48, rim);
                c = mix(c, STONE_LIGHT, shine);
                tones[i][j] = EyeArtsRenderer.tone(mix(c, 0xFFF0E8, lit * 0.8f), alpha);
            }
        }
        for (int i = 0; i < STEPS; i++) {
            for (int j = 0; j < SIDES; j++) {
                int k = (j + 1) % SIDES;
                put(out, m, SKIN[i][j], tones[i][j]);
                put(out, m, SKIN[i][k], tones[i][k]);
                put(out, m, SKIN[i + 1][k], tones[i + 1][k]);
                put(out, m, SKIN[i + 1][j], tones[i + 1][j]);
            }
        }
        float hx = -0.16f, hy = 0.55f; // the hole the cord runs through
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 8; i++) {
                float t0 = Mth.TWO_PI * i / 8, t1 = Mth.TWO_PI * (i + 1) / 8, r = 0.12f, z = 0.30f * s;
                EyeArtsRenderer.quad(out, m, hx, hy, z, hx + Mth.cos(t0) * r, hy + Mth.sin(t0) * r, z, hx + Mth.cos(t1) * r, hy + Mth.sin(t1) * r, z, hx, hy, z,
                        EyeArtsRenderer.tone(0x1A0206, alpha));
            }
        }
    }

    private static void put(VertexConsumer out, Matrix4f m, Vector3f p, int c) {
        EyeArtsRenderer.vertex(out, m, p.x, p.y, p.z, c);
    }

    private static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        return Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255)) << 16 | Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255)) << 8 | Math.round(Mth.lerp(t, a & 255, b & 255));
    }
}
