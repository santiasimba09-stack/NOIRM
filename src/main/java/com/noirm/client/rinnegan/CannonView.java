package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinneArms;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.vfx.Vfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** What leaves the Warriors' cannon: four small missiles, a shot, or the beam ({@link RinneArms}). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class CannonView {
    private static final int LIGHT = 0xFFE9C8, HEAT = RinnePath.ASURA.color();
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final List<Beam> BEAMS = new ArrayList<>();

    private CannonView() {}

    /** A missile ({@code arm} 0-3, flies in a bend and follows {@code target}) or the heavy shot ({@code arm} -1). */
    private static final class Shot {
        Vec3 from, bend, to;
        Entity target;
        int age, flight, arm;
        float size;
        final List<Vec3> trail = new ArrayList<>();

        Vec3 at(float partial) {
            float t = Mth.clamp((age + partial) / flight, 0f, 1f);
            Vec3 end = target != null && target.isAlive() ? target.getBoundingBox().getCenter() : to;
            if (arm < 0) {
                return from.lerp(end, t);
            }
            t = t * t * (1.6f - 0.6f * t);
            return from.scale((1 - t) * (1 - t)).add(bend.scale(2 * t * (1 - t))).add(end.scale(t * t));
        }
    }

    private static final class Beam {
        LivingEntity shooter;
        int age;
        float wide;
        Vec3 dir, dirO;
    }

    static void move(RinnePackets.ArmMove move, RinneArms.Move what, Entity body) {
        Minecraft mc = Minecraft.getInstance();
        if (!(body instanceof LivingEntity shooter)) {
            return;
        }
        Vec3 look = shooter.getLookAngle(), eye = shooter.getEyePosition();
        Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look);
        switch (what) {
            case VOLLEY -> {
                Entity target = mc.level.getEntity(move.target());
                Vec3 to = target != null && target != shooter ? target.getBoundingBox().getCenter() : move.at();
                for (int i = 0; i < RinneArms.ARMS; i++) {
                    Shot shot = new Shot();
                    float s = i == RinneArms.EAGER || i == RinneArms.HEAVY ? 1 : -1, u = i < 2 ? 1 : -1;
                    shot.arm = i;
                    shot.from = eye.add(look.scale(1.1)).add(side.scale(0.5 * s)).add(up.scale(0.3 * u));
                    shot.to = move.at();
                    shot.target = target == shooter ? null : target;
                    double far = to.distanceTo(eye);
                    shot.flight = Mth.clamp((int) (far / 1.5), 8, 32) + i * 2;
                    shot.bend = eye.add(look.scale(far * 0.45)).add(side.scale(s * (2.5 + far * 0.16))).add(up.scale(u > 0 ? 2 + far * 0.14 : 0.5 + far * 0.03));
                    shot.size = 0.16f;
                    SHOTS.add(shot);
                }
            }
            case SHOT -> {
                Shot shot = new Shot();
                shot.arm = -1;
                shot.from = eye.add(look.scale(1.4)).add(0, -0.15, 0);
                shot.to = move.at();
                shot.flight = 1 + (int) (shot.from.distanceTo(shot.to) / 5);
                shot.size = 0.32f + 0.5f * move.arm() / 100f;
                SHOTS.add(shot);
            }
            case BEAM -> {
                Beam beam = new Beam();
                beam.shooter = shooter;
                beam.wide = move.arm() / 10f;
                beam.dir = beam.dirO = look;
                BEAMS.removeIf(b -> b.shooter == shooter);
                BEAMS.add(beam);
            }
            case REST -> BEAMS.removeIf(b -> b.shooter == shooter && b.age < RinneArms.BEAM - 2);
            default -> { }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || SHOTS.isEmpty() && BEAMS.isEmpty() || mc.isPaused()) {
            return;
        }
        if (mc.level == null) {
            SHOTS.clear();
            BEAMS.clear();
            return;
        }
        SHOTS.removeIf(shot -> {
            Vec3 at = shot.at(0);
            shot.trail.add(at);
            if (shot.trail.size() > 9) {
                shot.trail.remove(0);
            }
            if (shot.arm >= 0) {
                mc.level.addParticle(Vfx.smoke(0x9A8E88, 0.22f, 18), at.x, at.y, at.z, 0, 0.01, 0);
            }
            return ++shot.age > shot.flight;
        });
        BEAMS.removeIf(beam -> {
            beam.dirO = beam.dir;
            beam.dir = RinneArms.turned(beam.dir, beam.shooter.getLookAngle(), 1);
            dust(mc, beam);
            return ++beam.age > RinneArms.BEAM + 8 || !beam.shooter.isAlive();
        });
    }

    /** Stones and smoke where it goes through something. */
    private static void dust(Minecraft mc, Beam beam) {
        if (beam.age > RinneArms.BEAM) {
            return;
        }
        Vec3 from = beam.shooter.getEyePosition();
        float reach = Math.min(110f, beam.age * RinneArms.RUNS);
        for (int i = 0; i < 14; i++) {
            float along = 3 + mc.level.random.nextFloat() * reach;
            Vec3 at = from.add(beam.dir.scale(along));
            Vec3 off = new Vec3(mc.level.random.nextGaussian(), mc.level.random.nextGaussian(), mc.level.random.nextGaussian()).normalize().scale(beam.wide + 0.4);
            Vec3 edge = at.add(off);
            var state = mc.level.getBlockState(net.minecraft.core.BlockPos.containing(at.add(off.scale(1.35))));
            if (state.isAir()) {
                mc.level.addParticle(Vfx.glow(LIGHT, HEAT, 0.35f, 0f, 9), edge.x, edge.y, edge.z, off.x * 0.05, off.y * 0.05, off.z * 0.05);
            } else {
                mc.level.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state), edge.x, edge.y, edge.z, -off.x * 0.2, 0.3, -off.z * 0.2);
                mc.level.addParticle(i % 3 == 0 ? ParticleTypes.LAVA : Vfx.smoke(0x6A5A52, 0.9f, 40), edge.x, edge.y, edge.z, 0, 0.05, 0);
            }
        }
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || SHOTS.isEmpty() && BEAMS.isEmpty()) {
            return;
        }
        WorldDraw.draw(event, (stack, buffers) -> shotsAndBeams(stack, buffers, event.getCamera().getPosition(), event.getPartialTick()));
    }

    private static void shotsAndBeams(PoseStack stack, MultiBufferSource buffers, Vec3 eye, float partial) {
        Matrix4f pose = stack.last().pose();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        for (Shot shot : SHOTS) {
            Vec3 last = shot.at(partial);
            for (int i = shot.trail.size() - 1; i >= 0; i--) {
                float t = 1f - (shot.trail.size() - i) / 10f;
                tube(out, pose, eye, shot.trail.get(i), last, shot.size * t * 1.6f, HEAT, 0.5f * t);
                tube(out, pose, eye, shot.trail.get(i), last, shot.size * t * 0.7f, LIGHT, 0.9f * t);
                last = shot.trail.get(i);
            }
            Vec3 now = shot.at(partial), ahead = shot.at(partial + 0.5f).subtract(now);
            if (ahead.lengthSqr() > 1e-6) {
                Vec3 nose = ahead.normalize().scale(shot.size * 1.5);
                tube(out, pose, eye, now.subtract(nose), now.add(nose), shot.size * 1.8f, HEAT, 0.8f);
                tube(out, pose, eye, now.subtract(nose), now.add(nose), shot.size, 0xFFFFFF, 1f);
            }
        }
        for (Beam beam : BEAMS) {
            beam(out, pose, eye, beam, partial);
        }
    }

    private static void beam(VertexConsumer out, Matrix4f pose, Vec3 eye, Beam beam, float partial) {
        float age = beam.age + partial, fade = age > RinneArms.BEAM ? Math.max(0f, 1f - (age - RinneArms.BEAM) / 8f) : 1f, grow = Math.min(1f, age / 3f);
        float time = beam.shooter.tickCount + partial, wide = beam.wide * (0.75f + 0.08f * Mth.sin(time * 2.9f)) * grow * fade, reach = Math.min(110f, age * RinneArms.RUNS);
        Vec3 dir = beam.dirO.lerp(beam.dir, partial).normalize(), from = beam.shooter.getEyePosition(partial).add(0, -0.15, 0);
        Vec3 side = dir.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(dir), meet = from.add(dir.scale(3.4)), end = from.add(dir.scale(Math.max(3.5f, reach)));
        // four thin ones that meet
        for (int i = 0; i < 4; i++) {
            Vec3 mouth = from.add(dir.scale(1.15)).add(side.scale(i % 2 == 0 ? 0.42 : -0.42)).add(up.scale(i < 2 ? 0.30 : -0.24));
            tube(out, pose, eye, mouth, meet, 0.13f * fade, HEAT, 0.7f * fade);
            tube(out, pose, eye, mouth, meet, 0.06f * fade, 0xFFFFFF, fade);
        }
        for (int i = 0; i < 4; i++) { // from the outside in
            float w = wide * new float[] {1.35f, 1f, 0.66f, 0.36f}[i], a = new float[] {0.16f, 0.34f, 0.65f, 1f}[i] * fade;
            solid(out, pose, meet, end, side, up, w, i < 2 ? HEAT : i == 2 ? LIGHT : 0xFFFFFF, a, time * 0.12f * (i % 2 == 0 ? 1 : -1));
        }
        for (float at = Mth.frac(time * 0.45f) * 7f + 3.4f; at < reach; at += 7f) { // rings that run down it
            float near = Math.min(1f, (at - 3.4f) / 5f), r = wide * (1.3f + 0.5f * near);
            hoop(out, pose, from.add(dir.scale(at)), side, up, dir, r, 0.16f + 0.10f * near, LIGHT, 0.55f * fade * near);
        }
        // the ball where they meet, and the one at its far end while it still runs
        hoop(out, pose, meet, side, up, dir, wide * (1.5f + 0.2f * Mth.sin(time * 1.7f)), 0.3f, 0xFFFFFF, 0.7f * fade);
        if (reach < 110f) {
            hoop(out, pose, end, side, up, dir, wide * 2.4f, 0.9f, LIGHT, 0.6f * fade);
        }
    }

    /** A strip that always faces the eye. */
    static void tube(VertexConsumer out, Matrix4f pose, Vec3 eye, Vec3 a, Vec3 b, float r, int color, float alpha) {
        Vec3 along = b.subtract(a), side = along.cross(a.subtract(eye));
        if (side.lengthSqr() < 1e-8) {
            return;
        }
        side = side.normalize().scale(r);
        for (int s = -1; s <= 1; s += 2) { // brightest in its middle
            Vec3 e = side.scale(s);
            put(out, pose, a, color, alpha);
            put(out, pose, a.add(e), color, 0f);
            put(out, pose, b.add(e), color, 0f);
            put(out, pose, b, color, alpha);
            put(out, pose, b, color, alpha);
            put(out, pose, b.add(e), color, 0f);
            put(out, pose, a.add(e), color, 0f);
            put(out, pose, a, color, alpha);
        }
    }

    /** A round bar of light with ten sides, seen from outside and from within. */
    private static void solid(VertexConsumer out, Matrix4f pose, Vec3 a, Vec3 b, Vec3 side, Vec3 up, float r, int color, float alpha, float turn) {
        int n = 10;
        for (int i = 0; i < n; i++) {
            float t0 = turn + i * Mth.TWO_PI / n, t1 = turn + (i + 1) * Mth.TWO_PI / n;
            Vec3 o0 = side.scale(Mth.cos(t0) * r).add(up.scale(Mth.sin(t0) * r)), o1 = side.scale(Mth.cos(t1) * r).add(up.scale(Mth.sin(t1) * r));
            put(out, pose, a.add(o0), color, alpha);
            put(out, pose, a.add(o1), color, alpha);
            put(out, pose, b.add(o1), color, alpha);
            put(out, pose, b.add(o0), color, alpha);
            put(out, pose, b.add(o0), color, alpha);
            put(out, pose, b.add(o1), color, alpha);
            put(out, pose, a.add(o1), color, alpha);
            put(out, pose, a.add(o0), color, alpha);
        }
    }

    static void hoop(VertexConsumer out, Matrix4f pose, Vec3 at, Vec3 side, Vec3 up, Vec3 along, float r, float wide, int color, float alpha) {
        int n = 28;
        for (int i = 0; i < n; i++) {
            float t0 = i * Mth.TWO_PI / n, t1 = (i + 1) * Mth.TWO_PI / n;
            Vec3 d0 = side.scale(Mth.cos(t0)).add(up.scale(Mth.sin(t0))), d1 = side.scale(Mth.cos(t1)).add(up.scale(Mth.sin(t1)));
            Vec3 a = at.add(d0.scale(r)), b = at.add(d1.scale(r)), c = at.add(d1.scale(r + wide)), d = at.add(d0.scale(r + wide));
            put(out, pose, a, color, alpha);
            put(out, pose, b, color, alpha);
            put(out, pose, c, color, 0f);
            put(out, pose, d, color, 0f);
            put(out, pose, d, color, 0f);
            put(out, pose, c, color, 0f);
            put(out, pose, b, color, alpha);
            put(out, pose, a, color, alpha);
        }
    }

    static void put(VertexConsumer out, Matrix4f pose, Vec3 at, int color, float alpha) {
        out.vertex(pose, (float) at.x, (float) at.y, (float) at.z).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (255 * Mth.clamp(alpha, 0f, 1f))).endVertex();
    }
}
