package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.eyes.FallingStarRenderer;
import com.noirm.rinnegan.RinneShade;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The unseen shadows ({@link RinneShade}), for whoever wears the rings and nobody else: whoever casts them, in black and white
 * ({@link Doubles}). The edge of yours is white; those of others burn red. (Where the caster can't be seen: a person made of rings.)
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ShadeView {
    private static final int SIDES = 14;
    private static final int MINE = 0xA88CFF, THEIRS = 0xFF5478;

    /** Where every joint of one is, in blocks from its feet, looking along +z. */
    private static final class Bones {
        final Vector3f hip = new Vector3f(), chest = new Vector3f(), neck = new Vector3f(), head = new Vector3f();
        final Vector3f[] shoulder = {new Vector3f(), new Vector3f()}, elbow = {new Vector3f(), new Vector3f()}, hand = {new Vector3f(), new Vector3f()};
        final Vector3f[] leg = {new Vector3f(), new Vector3f()}, knee = {new Vector3f(), new Vector3f()}, foot = {new Vector3f(), new Vector3f()};
    }

    /** How it holds itself: every angle in radians, forward is plus. */
    private record Stance(float lean, float twist, float low, float[] arm, float[] fore, float[] wide, float[] thigh, float[] shin, float nod) {
        Stance to(Stance o, float t) {
            return new Stance(Mth.lerp(t, lean, o.lean), Mth.lerp(t, twist, o.twist), Mth.lerp(t, low, o.low), mix(arm, o.arm, t), mix(fore, o.fore, t), mix(wide, o.wide, t),
                    mix(thigh, o.thigh, t), mix(shin, o.shin, t), Mth.lerp(t, nod, o.nod));
        }

        private static float[] mix(float[] a, float[] b, float t) {
            return new float[] {Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1])};
        }
    }

    static {
        RinneShade.seen = shade -> ClientRinne.open();
        RinneShade.left = shade -> {
            if (shade.drawnAs instanceof Doubles copy) {
                copy.forget();
            }
        };
    }

    private ShadeView() {}

    @SubscribeEvent
    public static void shadesInWorld(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mc.level == null || mc.player == null || !ClientRinne.open()) {
            return;
        }
        java.util.List<RinneShade> shown = new java.util.ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RinneShade shade && event.getFrustum().isVisible(new AABB(shade.position(), shade.position()).inflate(2, 3, 2))) {
                shown.add(shade);
            }
        }
        if (shown.isEmpty()) {
            return;
        }
        float partial = event.getPartialTick();
        WorldDraw.draw(event, (stack, buffers) -> {
            java.util.Set<RinneShade> bodies = new java.util.HashSet<>();
            for (RinneShade shade : shown) {
                Doubles copy = Doubles.of(shade);
                Vec3 at = shade.getPosition(partial);
                stack.pushPose();
                stack.translate(at.x, at.y, at.z);
                if (copy != null && copy.draw(stack, buffers, shade, partial, Mth.clamp((shade.tickCount + partial) / 12f, 0.05f, 1f), shade.ownerId() == mc.player.getId())) {
                    bodies.add(shade);
                }
                stack.popPose();
            }
            buffers.endBatch();
            for (RinneShade shade : shown) {
                if (!bodies.contains(shade)) {
                    draw(mc, stack, buffers.getBuffer(FallingStarRenderer.flameType(false)), shade, partial, false);
                }
            }
            buffers.endBatch();
            for (RinneShade shade : shown) {
                VertexConsumer out = buffers.getBuffer(FallingStarRenderer.flameType(true));
                if (!bodies.contains(shade)) {
                    draw(mc, stack, out, shade, partial, true);
                } else {
                    blow(stack, out, shade, partial);
                    steps(stack, out, shade, shade.getPosition(partial), 0xE8E4F4, shade.tickCount + partial);
                }
            }
        });
    }

    /** Rings leave the hand that struck. */
    private static void blow(PoseStack stack, VertexConsumer out, RinneShade shade, float partial) {
        if (shade.mood() != RinneShade.Mood.STRIKES) {
            return;
        }
        Vec3 at = shade.getPosition(partial);
        stack.pushPose();
        stack.translate(at.x, at.y + 1.25, at.z);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-shade.getYRot()));
        for (int i = 0; i < 3; i++) {
            float t = (shade.moodAge + partial - i * 1.3f) / 7f;
            if (t > 0 && t < 1) {
                disc(out, stack.last().pose(), new Vector3f(0, 0, 0.7f + 1.1f * t), new Vector3f(0, 0, 1), 0.08f + 0.75f * t, 0.07f, 0xFFFFFF, (1 - t) * 0.9f);
            }
        }
        stack.popPose();
    }

    private static void draw(Minecraft mc, PoseStack stack, VertexConsumer out, RinneShade shade, float partial, boolean rings) {
        Vec3 at = shade.getPosition(partial);
        float time = shade.tickCount + partial, born = Mth.clamp(time / 14f, 0f, 1f);
        int color = shade.ownerId() == mc.player.getId() ? MINE : THEIRS;
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-Mth.rotLerp(partial, shade.yRotO, shade.getYRot())));
        Matrix4f m = stack.last().pose();
        Bones b = bones(stance(shade, partial), new Bones());
        Vector3f eye = mc.gameRenderer.getMainCamera().getPosition().subtract(at).toVector3f().rotateY(Mth.rotLerp(partial, shade.yRotO, shade.getYRot()) * Mth.DEG_TO_RAD);
        float up = born >= 1 ? 9f : 2.1f * born; // it grows out of the ground
        // torso, head, then the limbs
        tube(out, m, new Vector3f[] {b.hip, new Vector3f(b.hip).lerp(b.chest, 0.5f), b.chest, new Vector3f(b.chest).lerp(b.neck, 0.55f), b.neck},
                new float[] {0.155f, 0.135f, 0.200f, 0.175f, 0.062f}, 0.68f, rings ? 8 : 9, color, time, 0f, rings, up, eye);
        Vector3f chin = new Vector3f(b.neck).lerp(b.head, 0.30f), crown = new Vector3f(b.head).add(new Vector3f(b.head).sub(b.neck).mul(0.62f));
        tube(out, m, new Vector3f[] {chin, new Vector3f(chin).lerp(b.head, 0.6f), b.head, new Vector3f(b.head).lerp(crown, 0.7f), crown},
                new float[] {0.075f, 0.125f, 0.138f, 0.108f, 0.02f}, 0.95f, rings ? 4 : 8, color, time, 0.4f, rings, up, eye);
        for (int s = 0; s < 2; s++) {
            tube(out, m, new Vector3f[] {b.shoulder[s], new Vector3f(b.shoulder[s]).lerp(b.elbow[s], 0.5f), b.elbow[s], new Vector3f(b.elbow[s]).lerp(b.hand[s], 0.4f), b.hand[s]},
                    new float[] {0.074f, 0.064f, 0.050f, 0.054f, 0.030f}, 1f, rings ? 6 : 8, color, time, -0.2f - s * 0.5f, rings, up, eye);
            tube(out, m, new Vector3f[] {b.leg[s], new Vector3f(b.leg[s]).lerp(b.knee[s], 0.5f), b.knee[s], new Vector3f(b.knee[s]).lerp(b.foot[s], 0.35f), b.foot[s]},
                    new float[] {0.100f, 0.090f, 0.066f, 0.070f, 0.034f}, 1f, rings ? 7 : 9, color, time, -0.6f - s * 0.5f, rings, up, eye);
        }
        if (rings && up > 1.7f) {
            eyes(out, m, b, color, time);
            if (shade.mood() == RinneShade.Mood.STRIKES) { // the blow: rings leave the palm
                for (int i = 0; i < 3; i++) {
                    float t = (shade.moodAge + partial - i * 1.3f) / 7f;
                    if (t > 0 && t < 1) {
                        disc(out, m, new Vector3f(b.hand[1]).add(0, 0, 0.25f + 1.1f * t), new Vector3f(0, 0, 1), 0.08f + 0.75f * t, 0.07f, color, (1 - t) * 0.9f);
                    }
                }
            }
        }
        stack.popPose();
        if (rings) {
            steps(stack, out, shade, at, color, time);
        }
    }

    /** Where it has run, small rings on the ground go out like on water. */
    private static void steps(PoseStack stack, VertexConsumer out, RinneShade shade, Vec3 at, int color, float time) {
        @SuppressWarnings("unchecked")
        java.util.ArrayDeque<float[]> trail = shade.drawn instanceof java.util.ArrayDeque<?> kept ? (java.util.ArrayDeque<float[]>) kept : new java.util.ArrayDeque<>();
        shade.drawn = trail;
        int foot = (int) (shade.run * 2.15f / Mth.PI);
        if (shade.mood() == RinneShade.Mood.RUNS && (trail.isEmpty() || trail.peekLast()[4] != foot)) {
            trail.add(new float[] {(float) (at.x), (float) (at.y + 0.06), (float) (at.z), time, foot});
        }
        while (!trail.isEmpty() && (time - trail.peekFirst()[3] > 16 || trail.size() > 24)) {
            trail.removeFirst();
        }
        for (float[] step : trail) {
            float t = (time - step[3]) / 16f;
            stack.pushPose();
            stack.translate(step[0], step[1], step[2]);
            disc(out, stack.last().pose(), new Vector3f(), new Vector3f(0, 1, 0), 0.10f + 0.65f * Mth.sqrt(Math.max(0, t)), 0.05f, color, 0.7f * (1 - t));
            stack.popPose();
        }
    }

    // ---------------------------------------------------------------- how it moves

    private static final Stance WINDS = new Stance(0.34f, 0.95f, 0.17f, new float[] {0.75f, -0.95f}, new float[] {1.25f, 2.1f}, new float[] {0.20f, 0.28f}, new float[] {0.75f, -0.35f}, new float[] {-1.05f, -0.75f}, 0.10f);
    private static final Stance STRIKE = new Stance(0.52f, -0.75f, 0.24f, new float[] {-0.65f, 1.52f}, new float[] {0.9f, 0.06f}, new float[] {0.35f, 0.02f}, new float[] {-0.72f, 0.98f}, new float[] {-0.25f, -1.05f}, -0.30f);

    private static Stance stance(RinneShade shade, float partial) {
        float age = shade.moodAge + partial, time = shade.tickCount + partial, breath = Mth.sin(time * 0.09f);
        Stance still = new Stance(0.05f + 0.012f * breath, 0f, 0.02f, new float[] {0.04f + 0.02f * breath, -0.03f + 0.02f * breath}, new float[] {0.22f, 0.26f}, new float[] {0.13f, 0.13f},
                new float[] {0.10f, -0.06f}, new float[] {-0.10f, -0.08f}, 0.10f);
        float phase = Mth.lerp(partial, shade.runBefore, shade.run) * 2.15f;
        float s = Mth.sin(phase), c = Mth.cos(phase);
        Stance runs = new Stance(0.66f, 0.10f * s, 0.10f + 0.045f * Mth.sin(phase * 2), new float[] {-1.35f + 0.10f * s, -1.35f - 0.10f * s}, new float[] {0.10f, 0.10f}, new float[] {0.24f, 0.24f},
                new float[] {0.30f + 1.0f * s, 0.30f - 1.0f * s}, new float[] {-0.75f - 0.75f * c, -0.75f + 0.75f * c}, -0.42f);
        return switch (shade.mood()) {
            case RUNS -> still.to(runs, Mth.clamp(age / 5f, 0f, 1f));
            case WINDS -> runs.to(WINDS, ease(age / 6f));
            case STRIKES -> age < 3 ? WINDS.to(STRIKE, ease(age / 2.2f)) : STRIKE.to(still, ease((age - 5) / 6f) * 0.6f);
            default -> runs.to(still, Mth.clamp(age / 6f + (shade.tickCount < 20 ? 1 : 0), 0f, 1f));
        };
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static Bones bones(Stance p, Bones b) {
        float hipY = 0.90f - p.low;
        b.hip.set(0, hipY, -0.10f * p.lean);
        Vector3f up = new Vector3f(0, Mth.cos(p.lean), Mth.sin(p.lean));
        b.chest.set(b.hip).add(new Vector3f(up).mul(0.36f));
        b.neck.set(b.hip).add(new Vector3f(up).mul(0.58f));
        float nod = p.lean + p.nod;
        b.head.set(b.neck).add(0, 0.185f * Mth.cos(nod), 0.185f * Mth.sin(nod) + 0.02f);
        for (int s = 0; s < 2; s++) {
            float side = s == 0 ? 1 : -1; // (its left is +x when it looks along +z)
            Vector3f across = new Vector3f(side * Mth.cos(p.twist), 0, -side * Mth.sin(p.twist)); // the right shoulder goes back as it winds up
            b.shoulder[s].set(b.hip).add(new Vector3f(up).mul(0.505f)).add(new Vector3f(across).mul(0.215f));
            float a = p.arm[s], f = a + p.fore[s];
            b.elbow[s].set(b.shoulder[s]).add(limb(a, side * p.wide[s], 0.285f));
            b.hand[s].set(b.elbow[s]).add(limb(f, side * p.wide[s] * 0.35f, 0.30f));
            b.leg[s].set(b.hip).add(side * 0.095f, -0.02f, 0);
            float t = p.thigh[s], k = t + p.shin[s];
            b.knee[s].set(b.leg[s]).add(limb(t, side * 0.06f, 0.44f));
            b.foot[s].set(b.knee[s]).add(limb(k, side * 0.02f, 0.44f));
        }
        float lowest = Math.min(b.foot[0].y, b.foot[1].y) - 0.02f; // the lower foot stands on the ground
        for (Vector3f v : new Vector3f[] {b.hip, b.chest, b.neck, b.head, b.shoulder[0], b.shoulder[1], b.elbow[0], b.elbow[1], b.hand[0], b.hand[1], b.leg[0], b.leg[1], b.knee[0], b.knee[1], b.foot[0], b.foot[1]}) {
            v.y -= lowest;
        }
        return b;
    }

    /** From straight down, {@code a} forward and {@code out} to the side. */
    private static Vector3f limb(float a, float out, float len) {
        return new Vector3f(Mth.sin(out), -Mth.cos(a) * Mth.cos(out), Mth.sin(a) * Mth.cos(out)).mul(len);
    }

    // ---------------------------------------------------------------- how it is drawn

    /** Along a bent line: the dark inside, or the rings that run up round it. {@code flat}: how deep it is for its width. */
    private static void tube(VertexConsumer out, Matrix4f m, Vector3f[] line, float[] thick, float flat, int steps, int color, float time, float off, boolean rings, float up, Vector3f eye) {
        Vector3f at = new Vector3f(), way = new Vector3f(), last = null, lastWay = null;
        float lastR = 0;
        if (rings) { // its edge, against whatever is behind it
            int fine = steps + 3;
            for (int i = 0; i <= fine; i++) {
                float r = along(line, thick, i / (float) fine, at, way);
                if (last != null && at.y < up + 0.1f) {
                    skin(out, m, last, lastWay, lastR, at, way, r, flat, color, eye);
                }
                last = new Vector3f(at);
                lastWay = new Vector3f(way);
                lastR = r;
            }
        }
        float run = rings ? Mth.frac(time * 0.07f + Math.abs(off)) : 0f;
        run = off < 0 ? 1 - run : run; // (always towards the head)
        for (int i = 0; i <= steps; i++) {
            float t = rings ? (i + run) / (steps + 1f) : i / (float) steps;
            float r = along(line, thick, t, at, way);
            if (rings) {
                if (at.y < up) {
                    float ends = Mth.clamp(Math.min(t, 1 - t) * 9f, 0f, 1f) * Mth.clamp(0.25f + at.y * 2.2f, 0f, 1f), edge = up < 5 ? Mth.clamp(1.6f - (up - at.y) * 1.2f, 0.7f, 1.6f) : 1f;
                    float slip = 1.10f + 0.05f * Mth.sin(time * 0.21f + t * 11);
                    ring(out, m, at, way, r * slip + 0.008f, flat, 0.030f, color, (0.42f + 0.20f * Mth.sin(time * 0.13f + t * 7 + off * 5)) * ends * edge);
                    ring(out, m, at, way, r * slip + 0.008f, flat, 0.007f, 0xFFFFFF, 0.45f * ends * edge);
                }
            } else {
                if (last != null && at.y < up + 0.1f) {
                    skin(out, m, last, lastWay, lastR, at, way, r, flat, 0, null);
                }
                last = new Vector3f(at);
                lastWay = new Vector3f(way);
                lastR = r;
            }
        }
    }

    private static float along(Vector3f[] line, float[] thick, float t, Vector3f at, Vector3f way) {
        float f = Mth.clamp(t, 0f, 0.9999f) * (line.length - 1);
        int i = (int) f;
        float u = f - i;
        at.set(line[i]).lerp(line[i + 1], u);
        way.set(line[i + 1]).sub(line[i]).normalize();
        if (u > 0.5f && i + 2 < line.length) { // rounds the corners
            way.lerp(new Vector3f(line[i + 2]).sub(line[i + 1]).normalize(), (u - 0.5f)).normalize();
        } else if (u < 0.5f && i > 0) {
            way.lerp(new Vector3f(line[i]).sub(line[i - 1]).normalize(), 0.5f - u).normalize();
        }
        float s = u * u * (3 - 2 * u);
        return Mth.lerp(s, thick[i], thick[i + 1]);
    }

    private static void sides(Vector3f way, Vector3f x, Vector3f z) {
        x.set(1, 0, 0);
        if (Math.abs(way.x) > 0.9f) {
            x.set(0, 0, 1);
        }
        z.set(x).cross(way).normalize();
        x.set(way).cross(z).normalize();
    }

    private static void skin(VertexConsumer out, Matrix4f m, Vector3f a, Vector3f wa, float ra, Vector3f b, Vector3f wb, float rb, float flat, int rim, Vector3f eye) {
        Vector3f xa = new Vector3f(), za = new Vector3f(), xb = new Vector3f(), zb = new Vector3f();
        sides(wa, xa, za);
        sides(wb, xb, zb);
        for (int i = 0; i < SIDES; i++) {
            float p = i * Mth.TWO_PI / SIDES, q = (i + 1) * Mth.TWO_PI / SIDES;
            dark(out, m, a, xa, za, ra, flat, p, rim, eye);
            dark(out, m, a, xa, za, ra, flat, q, rim, eye);
            dark(out, m, b, xb, zb, rb, flat, q, rim, eye);
            dark(out, m, b, xb, zb, rb, flat, p, rim, eye);
        }
    }

    private static void dark(VertexConsumer out, Matrix4f m, Vector3f at, Vector3f x, Vector3f z, float r, float flat, float a, int rim, Vector3f eye) {
        float c = Mth.cos(a) * r, s = Mth.sin(a) * r * flat;
        float px = at.x + x.x * c + z.x * s, py = at.y + x.y * c + z.y * s, pz = at.z + x.z * c + z.z * s, thin = Mth.clamp(0.15f + py * 2.4f, 0f, 1f);
        if (eye == null) {
            out.vertex(m, px, py, pz).color(14, 7, 30, (int) (168 * thin)).endVertex();
            return;
        }
        Vector3f n = new Vector3f(x).mul(Mth.cos(a)).add(new Vector3f(z).mul(Mth.sin(a))), to = new Vector3f(eye).sub(px, py, pz).normalize();
        float side = 1 - Math.abs(n.dot(to));
        out.vertex(m, px, py, pz).color(rim >> 16 & 255, rim >> 8 & 255, rim & 255, (int) (190 * side * side * side * thin)).endVertex();
    }

    private static void ring(VertexConsumer out, Matrix4f m, Vector3f at, Vector3f way, float r, float flat, float wide, int color, float strong) {
        Vector3f x = new Vector3f(), z = new Vector3f();
        sides(way, x, z);
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255, a = (int) (255 * Mth.clamp(strong, 0f, 1f));
        for (int i = 0; i < SIDES * 2; i++) {
            float p = i * Mth.PI / SIDES, q = (i + 1) * Mth.PI / SIDES;
            for (int half = -1; half <= 1; half += 2) { // bright in the middle, nothing at its edges
                edge(out, m, at, way, x, z, r, flat, p, half * wide, red, green, blue, 0);
                edge(out, m, at, way, x, z, r, flat, q, half * wide, red, green, blue, 0);
                edge(out, m, at, way, x, z, r, flat, q, 0, red, green, blue, a);
                edge(out, m, at, way, x, z, r, flat, p, 0, red, green, blue, a);
            }
        }
    }

    private static void edge(VertexConsumer out, Matrix4f m, Vector3f at, Vector3f way, Vector3f x, Vector3f z, float r, float flat, float a, float along, int red, int green, int blue, int alpha) {
        float c = Mth.cos(a) * r, s = Mth.sin(a) * r * flat;
        out.vertex(m, at.x + x.x * c + z.x * s + way.x * along, at.y + x.y * c + z.y * s + way.y * along, at.z + x.z * c + z.z * s + way.z * along).color(red, green, blue, alpha).endVertex();
    }

    /** A ring that faces along {@code way}. */
    private static void disc(VertexConsumer out, Matrix4f m, Vector3f at, Vector3f way, float r, float wide, int color, float strong) {
        Vector3f x = new Vector3f(), z = new Vector3f();
        sides(way, x, z);
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255, a = (int) (255 * Mth.clamp(strong, 0f, 1f));
        for (int i = 0; i < SIDES * 2; i++) {
            float p = i * Mth.PI / SIDES, q = (i + 1) * Mth.PI / SIDES;
            for (int half = -1; half <= 1; half += 2) {
                edge(out, m, at, way, x, z, Math.max(0, r + half * wide), 1f, p, 0, red, green, blue, 0);
                edge(out, m, at, way, x, z, Math.max(0, r + half * wide), 1f, q, 0, red, green, blue, 0);
                edge(out, m, at, way, x, z, r, 1f, q, 0, red, green, blue, a);
                edge(out, m, at, way, x, z, r, 1f, p, 0, red, green, blue, a);
            }
        }
    }

    /** Two small wheels where its eyes would be. */
    private static void eyes(VertexConsumer out, Matrix4f m, Bones b, int color, float time) {
        for (int s = -1; s <= 1; s += 2) {
            Vector3f at = new Vector3f(b.head).add(s * 0.055f, 0.012f, 0.128f);
            for (int i = 0; i < 3; i++) {
                disc(out, m, at, new Vector3f(0, 0.05f, 1).normalize(), 0.010f + i * 0.015f, 0.007f, i == 0 ? 0xFFFFFF : color, 1f);
            }
        }
    }
}
