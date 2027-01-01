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
        /** How wide and how bright against an eye's line. */
        float wide = 1, bright = 1;
    }

    private static final Map<Long, Trail> TRAILS = new HashMap<>();
    private static final Matrix4f BACK = new Matrix4f();
    private static final Matrix4f VIEW = new Matrix4f(), LENS = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;

    private EyeTrails() {}

    private static float now(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() % 1_000_000 + partial;
    }

    /** {@code pose} is the head's; {@code x, y}: one eye's middle in the head's own pixels (the other is mirrored). */
    public static void mark(LivingEntity body, Matrix4f pose, float x, float y, int color, boolean both, float partial) {
        if (!Chakra.inWorld() || body.isInvisible() || com.noirm.client.speed.Speed.inShadowPass()) {
            return;
        }
        for (int side = both ? -1 : 1; side <= 1; side += 2) {
            go((long) body.getId() << 3 | (side > 0 ? 1 : 0), inWorld(pose, side * x / 16f, y / 16f, -4.1f / 16f), color, FROM, WHOLE, 1, 1, now(partial));
        }
    }

    /** Where a point of a part being drawn stands in the world. */
    static Vec3 inWorld(Matrix4f pose, float x, float y, float z) {
        Vector3f p = BACK.transformPosition(pose.transformPosition(new Vector3f(x, y, z)));
        return camera.add(p.x, p.y, p.z);
    }

    /** The line {@code key} goes on to {@code at}. It begins at speed {@code from} and is whole at {@code whole} (blocks a tick). */
    static void go(long key, Vec3 at, int color, float from, float whole, float wide, float bright, float time) {
        Trail trail = TRAILS.computeIfAbsent(key, k -> new Trail());
        trail.color = color;
        trail.wide = wide;
        trail.bright = bright;
        Point last = trail.points.peekLast();
        if (last == null) {
            trail.points.add(new Point(at, time, 0f));
            return;
        }
        double far = last.at.distanceTo(at);
        float went = time - last.when;
        if (went <= 0.02f || far < 0.03) {
            return;
        }
        if (far > 6 || went > 6 || went < 0) { // it jumped: a new line
            trail.points.clear();
            trail.points.add(new Point(at, time, 0f));
            return;
        }
        trail.points.add(new Point(at, time, Mth.clamp(((float) far / went - from) / (whole - from), 0f, 1f)));
        while (trail.points.size() > MOST) {
            trail.points.poll();
        }
    }

    @SubscribeEvent
    public static void trailDraw(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            VIEW.set(event.getPoseStack().last().pose());
            LENS.set(event.getProjectionMatrix());
            BACK.set(VIEW).invert();
            camera = event.getCamera().getPosition();
            return;
        }
        // (a shader pack makes wires or nothing of them: over its finished picture, then)
        boolean pack = com.noirm.client.speed.Speed.shaderPack();
        if (event.getStage() != (pack ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_WEATHER) || TRAILS.isEmpty() && !ChakraFeet.any()) {
            return;
        }
        // here the camera's turn is on the model view already, and our points carry it themselves (as in HyugaView)
        com.mojang.blaze3d.vertex.PoseStack view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        if (pack) {
            com.mojang.blaze3d.systems.RenderSystem.backupProjectionMatrix();
            com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(LENS, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        }
        float time = now(event.getPartialTick());
        Vec3 eye = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f pose = VIEW;
        for (Iterator<Trail> it = TRAILS.values().iterator(); it.hasNext(); ) {
            Trail trail = it.next();
            trail.points.removeIf(p -> time - p.when > LASTS || time < p.when - 1);
            if (trail.points.isEmpty()) {
                it.remove();
                continue;
            }
            // no hard edge anywhere: shader packs turn every one of them into a glowing wire
            line(out, pose, trail, eye, time, WIDE * 5.5f * trail.wide, 0.15f * trail.bright, trail.color);
            line(out, pose, trail, eye, time, WIDE * 1.7f * trail.wide, 0.62f * trail.bright, Chakra.lerp(trail.color, 0xFFFFFF, 0.25f));
        }
        ChakraFeet.draw(out, pose, eye);
        buffers.endBatch(RenderType.lightning());
        if (pack) {
            com.mojang.blaze3d.systems.RenderSystem.restoreProjectionMatrix();
        }
        view.popPose();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
    }

    private static void line(VertexConsumer out, Matrix4f pose, Trail trail, Vec3 eye, float time, float wide, float bright, int color) {
        Point before = null, first = null;
        Vec3 was = null;
        for (Point p : trail.points) {
            if (before != null && (p.bright > 0.01f || before.bright > 0.01f)) {
                Vec3 a = before.at.subtract(eye), b = p.at.subtract(eye), way = b.subtract(a);
                Vec3 to = way.cross(a.add(b)).normalize(), from = was != null && first != null && was.dot(to) > 0 ? was : to;
                float la = 1 - (time - before.when) / LASTS, lb = 1 - (time - p.when) / LASTS;
                float ba = bright * before.bright * la * la * (3 - 2 * la), bb = bright * p.bright * lb * lb * (3 - 2 * lb);
                for (int s = -1; s <= 1; s += 2) { // bright in the middle, nothing at the edge (lightning is one-sided: both ways round)
                    point(out, pose, a, from, 0, color, ba);
                    point(out, pose, a, from, s * wide * la, color, 0);
                    point(out, pose, b, to, s * wide * lb, color, 0);
                    point(out, pose, b, to, 0, color, bb);
                    point(out, pose, b, to, 0, color, bb);
                    point(out, pose, b, to, s * wide * lb, color, 0);
                    point(out, pose, a, from, s * wide * la, color, 0);
                    point(out, pose, a, from, 0, color, ba);
                }
                was = to;
                first = p;
            } else {
                was = null;
            }
            before = p;
        }
    }

    static void point(VertexConsumer out, Matrix4f pose, Vec3 at, Vec3 side, float off, int color, float alpha) {
        out.vertex(pose, (float) (at.x + side.x * off), (float) (at.y + side.y * off), (float) (at.z + side.z * off))
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (Mth.clamp(alpha, 0f, 1f) * 255)).endVertex();
    }
}
