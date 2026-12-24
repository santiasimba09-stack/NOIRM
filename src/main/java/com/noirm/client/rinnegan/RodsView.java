package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneSix;
import com.noirm.rinnegan.Rinnegan;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Outer Path as it is seen: the rods that stand in somebody, each with a line of light back to whoever it came from; the rods and
 * the half wheel that hold up one of the six; and, for whoever wears the rings, a small green light where each of the dead fell.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class RodsView {
    private static final int VIOLET = 0xB48CFF, GREEN = 0x8CF0B4;
    /** Where the rods go in: round (from the front), how high (shares of the body), how steep. */
    private static final float[][] PLACES = {{0.5f, 0.70f, 0.5f}, {-2.4f, 0.62f, 0.3f}, {-0.7f, 0.48f, -0.2f}, {2.2f, 0.78f, 0.7f}, {3.1f, 0.40f, -0.1f}, {1.4f, 0.55f, 0.2f}, {-1.5f, 0.75f, 0.6f},
            {0.0f, 0.36f, 0.0f}, {2.7f, 0.58f, 0.4f}, {-3.0f, 0.82f, 0.8f}};
    /** In whoever is held up by them: the back, both shoulders. */
    private static final float[][] HOLDS = {{Mth.PI, 0.70f, 0.55f}, {Mth.PI - 0.75f, 0.80f, 0.8f}, {-Mth.PI + 0.75f, 0.80f, 0.8f}, {Mth.PI - 0.3f, 0.52f, 0.1f}, {-Mth.PI + 0.3f, 0.52f, 0.1f}};

    private record In(int count, int by, long since) {}

    private static final Map<Integer, In> RODS = new HashMap<>();
    private static List<Vec3> fallen = List.of();
    private static List<Component> names = List.of();
    private static float shows;

    private RodsView() {}

    public static void rods(RinnePackets.Rods rods) {
        if (rods.count() <= 0) {
            RODS.remove(rods.body());
        } else {
            RODS.put(rods.body(), new In(rods.count(), rods.by(), Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime()));
        }
    }

    public static void fallen(RinnePackets.Fallen all) {
        fallen = new ArrayList<>(all.at());
        names = new ArrayList<>(all.names());
    }

    /** How many have fallen near, as far as the rings know. */
    static int dead() {
        return fallen.size();
    }

    @SubscribeEvent
    public static void rodsInWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            RODS.clear();
            fallen = List.of();
            return;
        }
        List<SparringNinja> driven = new ArrayList<>(), thrones = new ArrayList<>();
        Vec3 eye = event.getCamera().getPosition();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof SparringNinja ninja && (ninja.mangekyoLook() & RinneSix.DRIVEN) != 0 && ninja.isAlive() && ninja.distanceToSqr(eye) < 96 * 96
                    && !(ninja == mc.getCameraEntity() && !event.getCamera().isDetached())) {
                driven.add(ninja);
            } else if (entity instanceof SparringNinja ninja && (ninja.mangekyoLook() & RinneSix.THRONE) != 0 && ninja.isAlive() && ninja.distanceToSqr(eye) < 128 * 128) {
                thrones.add(ninja);
            }
        }
        if (RODS.isEmpty() && fallen.isEmpty() && driven.isEmpty() && thrones.isEmpty()) {
            return;
        }
        float partial = event.getPartialTick(), time = mc.level.getGameTime() % 72000 + partial;
        WorldDraw.draw(event, (stack, buffers) -> {
            for (SparringNinja ninja : driven) {
                float grow = Mth.clamp((ninja.tickCount + partial - RinneSix.RISES * 0.6f) / 14f, 0, 1);
                stand(ninja, HOLDS, HOLDS.length, stack, buffers, partial, time, grow);
                halfWheel(ninja, stack, buffers, partial, time, grow);
            }
            for (SparringNinja ninja : thrones) {
                stand(ninja, HOLDS, HOLDS.length, stack, buffers, partial, time, 1);
                throne(ninja, driven, stack, buffers, partial, time);
            }
            RODS.entrySet().removeIf(e -> mc.level.getEntity(e.getKey()) instanceof LivingEntity body && !body.isAlive());
            RODS.forEach((id, in) -> {
                if (mc.level.getEntity(id) instanceof LivingEntity body && !(body == mc.getCameraEntity() && !event.getCamera().isDetached())) {
                    stand(body, PLACES, Math.min(in.count, PLACES.length), stack, buffers, partial, time, 1);
                    Entity by = mc.level.getEntity(in.by);
                    if (by != null) {
                        tether(body, by, in, stack, buffers, partial, time);
                    }
                }
            });
            lights(mc, event, stack, buffers, eye, time);
        });
    }

    private static void stand(LivingEntity body, float[][] places, int n, PoseStack stack, MultiBufferSource buffers, float partial, float time, float grow) {
        if (grow <= 0) {
            return;
        }
        Vec3 at = body.getPosition(partial);
        int light = LevelRenderer.getLightColor(body.level(), body.blockPosition().above());
        float facing = Mth.rotLerp(partial, body.yBodyRotO, body.yBodyRot), big = Mth.clamp(body.getBbHeight() / 1.8f, 0.8f, 2.4f);
        for (int i = 0; i < n; i++) {
            float[] p = places[i];
            Vec3 out = Vec3.directionFromRotation(0, facing + p[0] * Mth.RAD_TO_DEG), way = out.add(0, p[2], 0).normalize();
            Vec3 in = at.add(0, body.getBbHeight() * p[1], 0).add(out.scale(body.getBbWidth() * 0.16));
            Vec3 middle = in.add(way.scale(0.42 * big));
            stack.pushPose();
            stack.translate(middle.x, middle.y, middle.z);
            RodRenderer.point(stack, way.reverse());
            stack.scale(big, big, big);
            RodRenderer.rod(stack, buffers, 0.75f * grow, time + i * 5, light, 0.9f);
            stack.popPose();
        }
    }

    /** Behind one of the six: half a wheel of thin black spokes, in the colour of its path. */
    private static void halfWheel(SparringNinja body, PoseStack stack, MultiBufferSource buffers, float partial, float time, float grow) {
        if (grow <= 0) {
            return;
        }
        int color = Rinnegan.ringPath(body.mangekyoLook()).color();
        Vec3 at = body.getPosition(partial);
        stack.pushPose();
        stack.translate(at.x, at.y + body.getBbHeight() * 0.86, at.z);
        stack.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, body.yBodyRotO, body.yBodyRot)));
        stack.translate(0, 0, 0.36);
        Matrix4f m = stack.last().pose();
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        float r = 0.62f * grow, on = 0.55f + 0.12f * Mth.sin(time * 0.08f + body.getId());
        for (int k = 0; k < 2; k++) {
            float at0 = r * (1 - 0.22f * k), wide = 0.016f;
            for (int i = 0; i < 24; i++) {
                float a = Mth.PI * i / 24f, b = Mth.PI * (i + 1) / 24f;
                both(glow, m, Mth.cos(a) * at0, Mth.sin(a) * at0, Mth.cos(b) * at0, Mth.sin(b) * at0, Mth.cos(b) * (at0 + wide), Mth.sin(b) * (at0 + wide), Mth.cos(a) * (at0 + wide), Mth.sin(a) * (at0 + wide), color, on);
            }
        }
        for (int i = 0; i <= 6; i++) { // six gaps, a spoke between each: this one's own burns
            float a = Mth.PI * i / 6f, c = Mth.cos(a), s = Mth.sin(a), w = 0.010f, far = r * (i % 2 == 0 ? 1.28f : 1.16f);
            both(glow, m, c * r * 0.5f - s * w, s * r * 0.5f + c * w, c * r * 0.5f + s * w, s * r * 0.5f - c * w, c * far + s * w * 0.3f, s * far - c * w * 0.3f, c * far - s * w * 0.3f, s * far + c * w * 0.3f, color, on * 1.1f);
        }
        stack.popPose();
    }

    /**
     * What Nagato sits in front of: a whole wheel of black rods, twice his height, turning as slowly as the hand of a clock. Its six
     * parts are the six who fight for him; the part of whoever has fallen goes dark.
     */
    private static void throne(SparringNinja body, List<SparringNinja> six, PoseStack stack, MultiBufferSource buffers, float partial, float time) {
        Vec3 at = body.getPosition(partial);
        int light = LevelRenderer.getLightColor(body.level(), body.blockPosition().above());
        boolean[] up = new boolean[RinnePath.values().length];
        for (SparringNinja one : six) {
            up[Rinnegan.ringPath(one.mangekyoLook()).ordinal()] = true;
        }
        stack.pushPose();
        stack.translate(at.x, at.y + 1.15, at.z);
        stack.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, body.yBodyRotO, body.yBodyRot)));
        stack.translate(0, 0, 0.62);
        stack.mulPose(Axis.ZP.rotation(time * 0.0022f));
        for (int i = 0; i < 24; i++) {
            boolean tall = i % 4 == 0;
            RinnePath path = RinnePath.values()[i / 4 % 6];
            stack.pushPose();
            stack.mulPose(Axis.ZP.rotation(Mth.TWO_PI * i / 24f));
            stack.translate(0, tall ? 1.62 : 1.30, i % 2 == 0 ? 0 : 0.05);
            float s = tall ? 1.75f : 0.95f;
            stack.scale(s, s, s);
            RodRenderer.rod(stack, buffers, 1f, time * 0.4f + i * 3, light, six.isEmpty() ? 0.45f : up[path.ordinal()] ? 1f : 0.06f);
            stack.popPose();
        }
        Matrix4f m = stack.last().pose();
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (int k = 0; k < 4; k++) {
            float r = new float[] {0.72f, 0.80f, 1.56f, 2.02f}[k], wide = k == 1 ? 0.012f : 0.026f;
            for (int i = 0; i < 72; i++) {
                float a = Mth.TWO_PI * i / 72f + Mth.PI / 24, b = a + Mth.TWO_PI / 72f;
                RinnePath path = RinnePath.values()[i / 12];
                float on = (six.isEmpty() ? 0.30f : up[path.ordinal()] ? 0.75f : 0.05f) * (0.85f + 0.15f * Mth.sin(time * 0.06f + i * 0.35f + k));
                float ca = Mth.cos(a + Mth.HALF_PI), sa = Mth.sin(a + Mth.HALF_PI), cb = Mth.cos(b + Mth.HALF_PI), sb = Mth.sin(b + Mth.HALF_PI);
                both(glow, m, ca * r, sa * r, cb * r, sb * r, cb * (r + wide), sb * (r + wide), ca * (r + wide), sa * (r + wide), six.isEmpty() ? VIOLET : path.color(), on);
            }
        }
        stack.popPose();
    }

    private static void both(VertexConsumer out, Matrix4f m, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int color, float alpha) {
        RodRenderer.quad(out, m, ax, ay, 0, bx, by, 0, cx, cy, 0, dx, dy, 0, color, alpha);
        RodRenderer.quad(out, m, dx, dy, 0, cx, cy, 0, bx, by, 0, ax, ay, 0, color, alpha);
    }

    /** The line back to whoever it came from: a beat runs along it, towards them. */
    private static void tether(LivingEntity body, Entity by, In in, PoseStack stack, MultiBufferSource buffers, float partial, float time) {
        Vec3 a = body.getPosition(partial).add(0, body.getBbHeight() * 0.62, 0), b = by.getPosition(partial).add(0, by.getBbHeight() * 0.62, 0);
        Vec3 side = b.subtract(a).cross(new Vec3(0, 1, 0)).normalize(), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = stack.last().pose();
        int parts = 24;
        float age = time - in.since % 72000, fades = 0.30f + 0.7f * Mth.clamp(1 - age / 30f, 0, 1);
        for (int k = 0; k < Math.min(in.count, 5); k++) {
            float off = (k - (Math.min(in.count, 5) - 1) / 2f) * 0.10f;
            Vec3 last = null;
            for (int i = 0; i <= parts; i++) {
                float u = i / (float) parts, sway = Mth.sin(u * Mth.PI);
                Vec3 at = a.lerp(b, u).add(side.scale(off * sway * 4)).add(0, sway * (0.25 + 0.10 * k) + 0.05 * Mth.sin(time * 0.12f + u * 9 + k), 0);
                if (last != null) {
                    float beat = Mth.frac(u - time * 0.035f - k * 0.2f), on = fades * (0.28f + 0.85f * (float) Math.pow(beat, 7));
                    Vec3 wide = at.subtract(last).cross(eye.subtract(at)).normalize().scale(0.012 + 0.010 * Math.pow(beat, 7));
                    RodRenderer.quad(glow, m, (float) (last.x - wide.x), (float) (last.y - wide.y), (float) (last.z - wide.z), (float) (last.x + wide.x), (float) (last.y + wide.y), (float) (last.z + wide.z),
                            (float) (at.x + wide.x), (float) (at.y + wide.y), (float) (at.z + wide.z), (float) (at.x - wide.x), (float) (at.y - wide.y), (float) (at.z - wide.z), VIOLET, on);
                    RodRenderer.quad(glow, m, (float) (at.x - wide.x), (float) (at.y - wide.y), (float) (at.z - wide.z), (float) (at.x + wide.x), (float) (at.y + wide.y), (float) (at.z + wide.z),
                            (float) (last.x + wide.x), (float) (last.y + wide.y), (float) (last.z + wide.z), (float) (last.x - wide.x), (float) (last.y - wide.y), (float) (last.z - wide.z), VIOLET, on);
                }
                last = at;
            }
        }
    }

    /** Where they fell: a ring on the ground that turns, a small flame over it, and the name, once you look. */
    private static void lights(Minecraft mc, RenderLevelStageEvent event, PoseStack stack, MultiBufferSource.BufferSource buffers, Vec3 eye, float time) {
        shows += ((ClientRinne.open() && ClientRinne.path() == com.noirm.rinnegan.RinnePath.OUTER ? 1 : 0) - shows) * 0.08f;
        if (shows < 0.02f || fallen.isEmpty()) {
            return;
        }
        Vec3 look = new Vec3(event.getCamera().getLookVector());
        int named = -1; // only the one nearest to where you look says its name: a dozen at once is a smear
        double best = -1;
        for (int i = 0; i < fallen.size(); i++) {
            double straight = fallen.get(i).add(0, 0.66, 0).subtract(eye).normalize().dot(look);
            if (straight > best) {
                best = straight;
                named = i;
            }
        }
        for (int i = 0; i < fallen.size(); i++) {
            Vec3 at = fallen.get(i).add(0, 0.06, 0), off = at.add(0, 0.6, 0).subtract(eye);
            double far = off.length();
            float seen = far < 0.5 ? 1 : (float) Mth.clamp((off.normalize().dot(look) - Math.cos(Math.atan2(1.6, far))) / (1 - Math.cos(Math.atan2(1.6, far))) * 2, 0, 1);
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            Matrix4f m = stack.last().pose();
            for (int k = 0; k < 2; k++) {
                float r = (0.42f + 0.26f * k) * (1 + 0.25f * seen), wide = 0.030f;
                for (int j = 0; j < 20; j++) {
                    if ((j + k * 3) % 5 == 4) {
                        continue; // broken, like everything of theirs
                    }
                    float a = j * Mth.TWO_PI / 20 + time * 0.02f * (k == 0 ? 1 : -1) + i, b = a + Mth.TWO_PI / 20;
                    float x = (float) at.x, y = (float) at.y, z = (float) at.z;
                    RodRenderer.quad(glow, m, x + Mth.cos(a) * r, y, z + Mth.sin(a) * r, x + Mth.cos(b) * r, y, z + Mth.sin(b) * r, x + Mth.cos(b) * (r + wide), y, z + Mth.sin(b) * (r + wide),
                            x + Mth.cos(a) * (r + wide), y, z + Mth.sin(a) * (r + wide), GREEN, shows * (0.45f + 0.5f * seen));
                    RodRenderer.quad(glow, m, x + Mth.cos(a) * (r + wide), y, z + Mth.sin(a) * (r + wide), x + Mth.cos(b) * (r + wide), y, z + Mth.sin(b) * (r + wide), x + Mth.cos(b) * r, y, z + Mth.sin(b) * r,
                            x + Mth.cos(a) * r, y, z + Mth.sin(a) * r, GREEN, shows * (0.45f + 0.5f * seen));
                }
            }
            Vec3 side = off.cross(new Vec3(0, 1, 0)).normalize();
            for (int layer = 0; layer < 3; layer++) { // the flame: three tongues, the inner one white
                float tall = (0.95f - 0.26f * layer) * (1 + 0.3f * seen) * (0.92f + 0.08f * Mth.sin(time * 0.22f + i)), w0 = 0.13f - 0.04f * layer;
                Vec3 last = null;
                float lastWide = 0;
                for (int k = 0; k <= 7; k++) {
                    float u = k / 7f, w = w0 * Mth.sin((float) Math.sqrt(u) * Mth.PI) + (k == 0 ? 0.01f : 0);
                    Vec3 p = at.add(side.scale(0.09 * u * Mth.sin(time * 0.13f - u * 4 + i * 2))).add(0, 0.12 + tall * u, 0);
                    if (last != null) {
                        Vec3 a0 = last.subtract(side.scale(lastWide)), a1 = last.add(side.scale(lastWide)), b1 = p.add(side.scale(w)), b0 = p.subtract(side.scale(w));
                        int c = layer == 2 ? 0xF0FFF6 : GREEN;
                        float on = shows * (0.24f + 0.22f * layer) * (1 - 0.4f * u) * (0.75f + 0.5f * seen);
                        RodRenderer.quad(glow, m, (float) a0.x, (float) a0.y, (float) a0.z, (float) a1.x, (float) a1.y, (float) a1.z, (float) b1.x, (float) b1.y, (float) b1.z, (float) b0.x, (float) b0.y, (float) b0.z, c, on);
                        RodRenderer.quad(glow, m, (float) b0.x, (float) b0.y, (float) b0.z, (float) b1.x, (float) b1.y, (float) b1.z, (float) a1.x, (float) a1.y, (float) a1.z, (float) a0.x, (float) a0.y, (float) a0.z, c, on);
                    }
                    last = p;
                    lastWide = w;
                }
            }
            if (i == named && seen > 0.05f && i < names.size()) {
                Font font = mc.font;
                stack.pushPose();
                stack.translate(at.x, at.y + 1.55, at.z);
                stack.mulPose(event.getCamera().rotation());
                float big = 0.022f * (float) Mth.clamp(far / 9, 0.8, 3);
                stack.scale(-big, -big, big);
                font.drawInBatch(names.get(i), -font.width(names.get(i)) / 2f, 0, (int) (seen * shows * 250) << 24 | 0xE6FFF0, false, stack.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
                stack.popPose();
            }
        }
    }
}
