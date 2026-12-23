package com.noirm.client.flow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.client.BendyModel;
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

/**
 * Style trails (C6): while a flow strike plays, the hands and feet that move fast leave a short ribbon in the style's
 * colour (Water Stream's palms a soft blue, Garou's claws dark red streaks). The server says when a strike starts and
 * in what colour ({@link FlowPackets.StrikeFx}); this layer samples each limb's end every frame, and only the segments
 * that moved fast enough are drawn, so a still guard hand leaves nothing.
 *
 * <p>The samples come from the hand and foot themselves (the bent forearm and shin of {@link BendyModel}), and "fast"
 * is measured per tick, not per frame, so a trail looks the same at 30 and 144 frames a second. Bright colours glow
 * (added light); water and dark ones (Garou's dark red) are painted over the scene, because added dark red is invisible, and
 * so is added pale blue against daylight stone.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class StyleTrails {
    /** How long a sample lives (ticks). */
    static final float LIFE = 4f;
    /** A hand moving this fast (blocks per tick) or faster draws at full strength; slower ones fade out. */
    static final double FAST = 0.6;
    /**
     * Water Stream's palms (the owner: "a small blue trail, dig into that aspect"): the water hangs in the air longer and
     * shows at a slower hand than a fist's streak, in a wide blue sheet with a white-blue thread down the heel of the hand,
     * and never fainter than this, however little the move is mastered.
     */
    static final float PALM_LIFE = 8f;
    static final double PALM_FAST = 0.3;
    static final float PALM_MIN = 0.75f;
    /** Colours darker than this (0-1 brightness) are painted, not glowed. */
    static final float DARK = 0.35f;

    private record Fx(int colour, String kind, float intensity, long until) {}

    private static float life(Fx fx) {
        return fx != null && "palm".equals(fx.kind) ? PALM_LIFE : LIFE;
    }

    private record Sample(float time, Vec3 a, Vec3 b) {}

    private static final Map<Integer, Fx> ACTIVE = new HashMap<>();
    /** Per entity, per limb (0-3: right arm, left arm, right leg, left leg). */
    private static final Map<LivingEntity, Deque<Sample>[]> TRAILS = com.noirm.data.BodyMaps.weak();
    private static final Map<LivingEntity, Fx> DRAWING = com.noirm.data.BodyMaps.weak();

    /**
     * True while the level's entities are drawn (sky done, entities not yet): the only time a sample is a real world
     * position. The inventory screen draws the player too, at a made-up spot, and must not leave samples there.
     */
    private static boolean inWorld;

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
            if (fx == null || entity.isInvisible() || !inWorld) {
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
            ModelPart[] ends = model instanceof BendyModel<?> bendy
                    ? new ModelPart[]{bendy.rightForearm, bendy.leftForearm, bendy.rightShin, bendy.leftShin} : null;
            for (int i = 0; i < limbs.length; i++) {
                poseStack.pushPose();
                limbs[i].translateAndRotate(poseStack);
                Vec3 a, b;
                if (ends != null) {
                    // The jointed forearm / shin: wrist (ankle) to knuckles (toes) along the lower segment.
                    ends[i].translateAndRotate(poseStack);
                    Matrix4f m = poseStack.last().pose();
                    a = toWorld(m, 0f, 1.5f / 16f, 0f);
                    b = toWorld(m, 0f, 6.5f / 16f, 0f);
                } else {
                    Matrix4f m = poseStack.last().pose();
                    a = toWorld(m, 0f, 7f / 16f, 0f);
                    b = toWorld(m, 0f, 11.5f / 16f, 0f);
                }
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
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            inWorld = true;
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            inWorld = false;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || TRAILS.isEmpty()) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Matrix4f m = event.getPoseStack().last().pose();
        for (Iterator<Map.Entry<LivingEntity, Deque<Sample>[]>> it = TRAILS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<LivingEntity, Deque<Sample>[]> entry = it.next();
            Fx fx = DRAWING.get(entry.getKey());
            float now = entry.getKey().tickCount + event.getPartialTick();
            boolean any = false;
            Deque<Sample>[] limbTrails = entry.getValue();
            for (int limb = 0; limb < limbTrails.length; limb++) {
                Deque<Sample> trail = limbTrails[limb];
                while (!trail.isEmpty() && (now - trail.peekFirst().time > life(fx) || trail.peekFirst().time > now + 1f)) {
                    trail.removeFirst();
                }
                if (trail.isEmpty() || fx == null) {
                    continue;
                }
                any = true;
                VertexConsumer out = buffers.getBuffer("palm".equals(fx.kind) ? TrailType.PAINTED : typeFor(fx.colour));
                // one direction for the whole swing, so the streaks never zigzag segment to segment
                Vec3 across = clawSpread(trail.peekFirst(), trail.peekLast(), entry.getKey().yBodyRot);
                Sample prev = null;
                for (Sample s : trail) {
                    if (prev != null) {
                        float dt = Math.max(0.05f, s.time - prev.time);
                        double speed = Math.min(1.0, prev.b.distanceTo(s.b) / dt / ("palm".equals(fx.kind) ? PALM_FAST : FAST));
                        float a0 = alpha(now - prev.time, fx) * (float) speed, a1 = alpha(now - s.time, fx) * (float) speed;
                        if (a0 > 0.01f || a1 > 0.01f) {
                            band(out, m, cam, prev, s, a0, a1, fx, limb < 2, across);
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
        buffers.endBatch(TrailType.PAINTED);
    }

    /** Glow for bright colours, painted translucency for dark ones. */
    static RenderType typeFor(int colour) {
        return brightness(colour) < DARK ? TrailType.PAINTED : RenderType.lightning();
    }

    static float brightness(int colour) {
        return (0.299f * ((colour >> 16) & 0xFF) + 0.587f * ((colour >> 8) & 0xFF) + 0.114f * (colour & 0xFF)) / 255f;
    }

    /** Plain translucent colour, no texture, both faces, no depth writes. Subclassing gives the shard constants. */
    private static final class TrailType extends RenderType {
        static final RenderType PAINTED = RenderType.create("noirm_style_trail", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 4096, false, true,
                CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private TrailType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                          Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    private static float alpha(float age, Fx fx) {
        boolean palm = "palm".equals(fx.kind);
        return Math.max(0f, 1f - age / life(fx)) * (palm ? 0.85f * Math.max(PALM_MIN, fx.intensity) : 0.6f * fx.intensity);
    }

    /**
     * One band; claws draw three thin streaks (hands only: a kick from a claw style draws a fist's band), palms one wide
     * soft band, fists one narrow band.
     */
    private static void band(VertexConsumer out, Matrix4f m, Vec3 cam, Sample a, Sample b, float a0, float a1, Fx fx, boolean hand,
                             Vec3 across) {
        switch (hand ? fx.kind : "fist") {
            case "claw" -> {
                // the streaks sit side by side across the swing (perpendicular to both the limb and its motion), so a
                // downward rake or an uppercut shows three claws just like a sideways one
                for (int k = -1; k <= 1; k++) {
                    Vec3 off = across.scale(k * CLAW_GAP);
                    quad(out, m, cam, a.b.add(off), a.b.add(off).add(a.b.subtract(a.a).scale(0.5)), b.b.add(off),
                            b.b.add(off).add(b.b.subtract(b.a).scale(0.5)), a0, a1, fx.colour);
                }
            }
            case "palm" -> {
                Vec3 la = a.b.subtract(a.a), lb = b.b.subtract(b.a);
                // the sheet of water, wrist to past the fingertips, then the bright thread at the heel of the hand
                quad(out, m, cam, a.a.subtract(la.scale(0.2)), a.b.add(la.scale(0.6)), b.a.subtract(lb.scale(0.2)), b.b.add(lb.scale(0.6)),
                        a0, a1, fx.colour);
                quad(out, m, cam, a.b.subtract(la.scale(0.12)), a.b.add(la.scale(0.18)), b.b.subtract(lb.scale(0.12)), b.b.add(lb.scale(0.18)),
                        a0 * 0.9f, a1 * 0.9f, 0xD8F0FF);
            }
            default -> quad(out, m, cam, a.a.add(a.b).scale(0.5), a.b, b.a.add(b.b).scale(0.5), b.b, a0, a1, fx.colour);
        }
    }

    /** Claw streaks this far apart (blocks). */
    static final double CLAW_GAP = 0.07;

    /**
     * The unit direction across a whole swing, from its first and last samples: the limb's axis × the sweep. A straight
     * punch sweeps along the limb itself (the cross product is tiny and its direction meaningless), so then the
     * streaks lie side by side horizontally (limb × up), and for a limb pointing straight up or down, the body's side.
     */
    static Vec3 clawSpread(Sample first, Sample last, float bodyYaw) {
        Vec3 limb = last.b.subtract(last.a);
        Vec3 sweep = last.b.subtract(first.b);
        Vec3 across = limb.cross(sweep);
        // sin² of the angle between limb and sweep under 0.1 (about 18°): treat it as a straight thrust
        if (across.lengthSqr() > 0.1 * limb.lengthSqr() * sweep.lengthSqr() && across.lengthSqr() > 1.0e-8) {
            return across.normalize();
        }
        Vec3 flat = limb.cross(new Vec3(0, 1, 0));
        if (flat.lengthSqr() > 0.1 * limb.lengthSqr() && flat.lengthSqr() > 1.0e-8) {
            return flat.normalize();
        }
        double yaw = Math.toRadians(bodyYaw);
        // the body's right side: facing (-sin, 0, cos), so right is (-cos, 0, -sin) (facing south, the right is west)
        return new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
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
