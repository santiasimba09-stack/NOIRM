package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.vfx.Chakra;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * The thin line of light open eyes leave behind when somebody moves fast (the owner: "make it thin tho, and make it also for the
 * sharingan"). The face tells where its eyes are while it is drawn, so the line follows every lean and turn of the head.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class EyeTrails {
    /** How long a line stays in the air (ticks), and the speed (blocks a tick) at which it begins and is whole. */
    private static final float LASTS = 7f, FROM = 0.21f, WHOLE = 0.42f;
    private static final float WIDE = 0.013f;
    private static final int MOST = 40;

    private record Point(Vec3 at, float when, float bright) {}

    private static final class Trail {
        final ArrayDeque<Point> points = new ArrayDeque<>();
        int color;
    }

    private static final Map<Long, Trail> TRAILS = new HashMap<>();
    private static final Matrix4f BACK = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;

    private EyeTrails() {}

    private static float now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() % 1_000_000 + partial;
    }

    /** {@code pose} is the head's; {@code x, y}: one eye's middle in the head's own pixels (the other is mirrored). */
    public static void mark(LivingEntity body, Matrix4f pose, float x, float y, int color, boolean both, float partial) {
        if (!Chakra.inWorld() || body.isInvisible()) {
            return;
        }
        float time = now(partial);
        for (int side = both ? -1 : 1; side <= 1; side += 2) {
            Vector3f p = pose.transformPosition(new Vector3f(side * x / 16f, y / 16f, -4.1f / 16f));
            BACK.transformPosition(p);
            Vec3 at = camera.add(p.x, p.y, p.z);
            Trail trail = TRAILS.computeIfAbsent((long) body.getId() << 1 | (side > 0 ? 1 : 0), k -> new Trail());
            trail.color = color;
            Point last = trail.points.peekLast();
            if (last != null) {
                double far = last.at.distanceTo(at);
                float went = time - last.when;
                if (went <= 0.02f || far < 0.03) {
                    continue;
                }
                if (far > 6 || went > 6 || went < 0) { // it jumped: a new line
                    trail.points.clear();
                    trail.points.add(new Point(at, time, 0f));
                    continue;
                }
                trail.points.add(new Point(at, time, Mth.clamp(((float) far / went - FROM) / (WHOLE - FROM), 0f, 1f)));
                while (trail.points.size() > MOST) {
                    trail.points.poll();
                }
            } else {
                trail.points.add(new Point(at, time, 0f));
            }
        }
    }

    @SubscribeEvent
    public static void trailDraw(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            BACK.set(event.getPoseStack().last().pose()).invert();
            camera = event.getCamera().getPosition();
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || TRAILS.isEmpty()) {
            return;
        }
        float time = now(event.getPartialTick());
        Vec3 eye = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f pose = event.getPoseStack().last().pose();
        for (Iterator<Trail> it = TRAILS.values().iterator(); it.hasNext(); ) {
            Trail trail = it.next();
            trail.points.removeIf(p -> time - p.when > LASTS || time < p.when - 1);
            if (trail.points.isEmpty()) {
                it.remove();
                continue;
            }
            line(out, pose, trail, eye, time, WIDE * 3.6f, 0.20f, trail.color);
            line(out, pose, trail, eye, time, WIDE, 0.95f, Chakra.lerp(trail.color, 0xFFFFFF, 0.35f));
        }
        buffers.endBatch(RenderType.lightning());
    }

    private static void line(VertexConsumer out, Matrix4f pose, Trail trail, Vec3 eye, float time, float wide, float bright, int color) {
        Point before = null;
        for (Point p : trail.points) {
            if (before != null && (p.bright > 0.01f || before.bright > 0.01f)) {
                Vec3 a = before.at.subtract(eye), b = p.at.subtract(eye);
                Vec3 side = b.subtract(a).cross(a.add(b)).normalize();
                float la = 1 - (time - before.when) / LASTS, lb = 1 - (time - p.when) / LASTS;
                point(out, pose, a, side, -wide * la, color, bright * before.bright * la);
                point(out, pose, a, side, wide * la, color, bright * before.bright * la);
                point(out, pose, b, side, wide * lb, color, bright * p.bright * lb);
                point(out, pose, b, side, -wide * lb, color, bright * p.bright * lb);
                // (lightning is one-sided)
                point(out, pose, b, side, -wide * lb, color, bright * p.bright * lb);
                point(out, pose, b, side, wide * lb, color, bright * p.bright * lb);
                point(out, pose, a, side, wide * la, color, bright * before.bright * la);
                point(out, pose, a, side, -wide * la, color, bright * before.bright * la);
            }
            before = p;
        }
    }

    private static void point(VertexConsumer out, Matrix4f pose, Vec3 at, Vec3 side, float off, int color, float alpha) {
        out.vertex(pose, (float) (at.x + side.x * off), (float) (at.y + side.y * off), (float) (at.z + side.z * off))
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (Mth.clamp(alpha, 0f, 1f) * 255)).endVertex();
    }
}
