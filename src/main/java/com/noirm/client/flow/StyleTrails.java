package com.noirm.client.flow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.network.FlowPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Style trails (C6): while a flow strike plays, the hands and feet that move fast leave a short ribbon in the style's
 * colour (Water Stream's palms a soft blue, Garou's claws dark red streaks). The server says when a strike starts and
 * in what colour ({@link FlowPackets.StrikeFx}); this layer samples each limb's end every frame, and only the segments
 * that moved fast enough are drawn, so a still guard hand leaves nothing.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class StyleTrails {
    /** How long a sample lives (ticks). */
    static final float LIFE = 4f;
    /** A segment this long (blocks between two frames) or longer draws at full strength; slower ones fade out. */
    static final double FAST = 0.22;

    private record Fx(int colour, String kind, float intensity, long until) {}

    private record Sample(float time, Vec3 a, Vec3 b) {}

    private static final Map<Integer, Fx> ACTIVE = new HashMap<>();
    /** Per entity, per limb (0-3: right arm, left arm, right leg, left leg). */
    private static final Map<LivingEntity, Deque<Sample>[]> TRAILS = new WeakHashMap<>();
    private static final Map<LivingEntity, Fx> DRAWING = new WeakHashMap<>();

    private StyleTrails() {}

    public static void strike(FlowPackets.StrikeFx fx) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ACTIVE.put(fx.entity(), new Fx(fx.colour(), fx.kind(), fx.intensity(), level.getGameTime() + fx.ticks()));
    }

    /** A render layer that samples the limbs (added to the player and ninja renderers). */
    public static final class Layer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
        public Layer(RenderLayerParent<T, M> parent) {
            super(parent);
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            Fx fx = ACTIVE.get(entity.getId());
            if (fx == null || entity.isInvisible()) {
                return;
            }
            if (entity.level().getGameTime() > fx.until) {
                ACTIVE.remove(entity.getId());
                return;
            }
            M model = getParentModel();
            ModelPart[] limbs = {model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
            Deque<Sample>[] trails = TRAILS.computeIfAbsent(entity, e -> new Deque[]{new ArrayDeque<>(), new ArrayDeque<>(),
                    new ArrayDeque<>(), new ArrayDeque<>()});
            DRAWING.put(entity, fx);
            for (int i = 0; i < limbs.length; i++) {
                poseStack.pushPose();
                limbs[i].translateAndRotate(poseStack);
                Matrix4f m = poseStack.last().pose();
                // From the wrist (or ankle) to the knuckles (or toes), in model pixels.
                Vec3 a = toWorld(m, 0f, 7f / 16f, 0f);
                Vec3 b = toWorld(m, 0f, 11.5f / 16f, 0f);
                poseStack.popPose();
                Sample last = trails[i].peekLast();
                if (last == null || last.time != ageInTicks) {
                    trails[i].addLast(new Sample(ageInTicks, a, b));
                }
            }
        }
    }

    private static Vec3 toWorld(Matrix4f pose, float x, float y, float z) {
        Vector4f view = pose.transform(new Vector4f(x, y, z, 1f));
        Vector3f world = RenderSystem.getInverseViewRotationMatrix().transform(new Vector3f(view.x, view.y, view.z));
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return new Vec3(world.x + cam.x, world.y + cam.y, world.z + cam.z);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || TRAILS.isEmpty()) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = event.getPoseStack().last().pose();
        for (Iterator<Map.Entry<LivingEntity, Deque<Sample>[]>> it = TRAILS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<LivingEntity, Deque<Sample>[]> entry = it.next();
            Fx fx = DRAWING.get(entry.getKey());
            float now = entry.getKey().tickCount + event.getPartialTick();
            boolean any = false;
            for (Deque<Sample> trail : entry.getValue()) {
                while (!trail.isEmpty() && (now - trail.peekFirst().time > LIFE || trail.peekFirst().time > now + 1f)) {
                    trail.removeFirst();
                }
                if (trail.isEmpty() || fx == null) {
                    continue;
                }
                any = true;
                Sample prev = null;
                for (Sample s : trail) {
                    if (prev != null) {
                        double speed = Math.min(1.0, prev.b.distanceTo(s.b) / FAST);
                        float a0 = alpha(now - prev.time, fx) * (float) speed, a1 = alpha(now - s.time, fx) * (float) speed;
                        if (a0 > 0.01f || a1 > 0.01f) {
                            band(out, m, cam, prev, s, a0, a1, fx);
                        }
                    }
                    prev = s;
                }
            }
            if (!any) {
                it.remove();
            }
        }
        buffers.endBatch(RenderType.lightning());
    }

    private static float alpha(float age, Fx fx) {
        return Math.max(0f, 1f - age / LIFE) * 0.6f * fx.intensity;
    }

    /** One band; claws draw three thin streaks, palms one wide soft band, fists one narrow band. */
    private static void band(VertexConsumer out, Matrix4f m, Vec3 cam, Sample a, Sample b, float a0, float a1, Fx fx) {
        switch (fx.kind) {
            case "claw" -> {
                for (int k = -1; k <= 1; k++) {
                    Vec3 off = new Vec3(0, k * 0.07, 0);
                    quad(out, m, cam, a.b.add(off), a.b.add(off).add(a.b.subtract(a.a).scale(0.5)), b.b.add(off),
                            b.b.add(off).add(b.b.subtract(b.a).scale(0.5)), a0, a1, fx.colour);
                }
            }
            case "palm" -> quad(out, m, cam, a.a, a.b.add(a.b.subtract(a.a).scale(0.4)), b.a, b.b.add(b.b.subtract(b.a).scale(0.4)),
                    a0 * 0.8f, a1 * 0.8f, fx.colour);
            default -> quad(out, m, cam, a.a.add(a.b).scale(0.5), a.b, b.a.add(b.b).scale(0.5), b.b, a0, a1, fx.colour);
        }
    }

    private static void quad(VertexConsumer out, Matrix4f m, Vec3 cam, Vec3 aBase, Vec3 aTip, Vec3 bBase, Vec3 bTip, float a0, float a1,
                             int colour) {
        vertex(out, m, cam, aBase, a0 * 0.25f, colour);
        vertex(out, m, cam, aTip, a0, colour);
        vertex(out, m, cam, bTip, a1, colour);
        vertex(out, m, cam, bBase, a1 * 0.25f, colour);
        vertex(out, m, cam, bBase, a1 * 0.25f, colour);
        vertex(out, m, cam, bTip, a1, colour);
        vertex(out, m, cam, aTip, a0, colour);
        vertex(out, m, cam, aBase, a0 * 0.25f, colour);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, Vec3 cam, Vec3 p, float alpha, int colour) {
        float r = ((colour >> 16) & 0xFF) / 255f, g = ((colour >> 8) & 0xFF) / 255f, b = (colour & 0xFF) / 255f;
        out.vertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(r, g, b, alpha).endVertex();
    }

    /** Forget everything when leaving a world. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class StyleTrailsReset {
        private StyleTrailsReset() {}

        @SubscribeEvent
        public static void loggedOut(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            ACTIVE.clear();
            TRAILS.clear();
            DRAWING.clear();
        }
    }
}
