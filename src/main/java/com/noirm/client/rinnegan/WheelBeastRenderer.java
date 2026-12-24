package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.client.model.CreatureRig;
import com.noirm.rinnegan.BeastKind;
import com.noirm.rinnegan.RinneBeast;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The animals of the wheel: one renderer, eight bodies, moved by {@link WheelBeastRig}. They come up out of a floor that is dark water, and go down into it. */
public final class WheelBeastRenderer extends EntityRenderer<RinneBeast> {
    private static final Map<Integer, WheelBeastRig.State> STATES = new HashMap<>();
    private static final Map<BeastKind, ResourceLocation> MODELS = new EnumMap<>(BeastKind.class), TEXTURES = new EnumMap<>(BeastKind.class), GLOWS = new EnumMap<>(BeastKind.class);
    private static final Set<String> NO_OUTLINE = Set.of("eye_l", "eye_r");

    static {
        for (BeastKind kind : BeastKind.values()) {
            MODELS.put(kind, Noirm.id("wheel_" + kind.key()));
            TEXTURES.put(kind, Noirm.id("textures/entity/wheel/wheel_" + kind.key() + ".png"));
            GLOWS.put(kind, Noirm.id("textures/entity/wheel/wheel_" + kind.key() + "_glow.png"));
        }
    }

    public WheelBeastRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(RinneBeast beast) {
        return TEXTURES.get(beast.kind());
    }

    @Override
    public boolean shouldRender(RinneBeast beast, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return beast.shouldRender(x, y, z) && frustum.isVisible(beast.getBoundingBox().inflate(beast.kind() == BeastKind.CENTIPEDE ? 7 * beast.size() : 3 + 2 * beast.size()));
    }

    @Override
    public void render(RinneBeast beast, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        BeastKind kind = beast.kind();
        BakedBbModel model = BbModels.get(MODELS.get(kind));
        if (model == null) {
            return;
        }
        WheelBeastRig.State s = STATES.computeIfAbsent(beast.getId(), id -> new WheelBeastRig.State(beast.getUUID().getLeastSignificantBits()));
        float ticks = beast.tickCount + partial, size = kind.scale * beast.size(), bodyYaw = Mth.rotLerp(partial, beast.yBodyRotO, beast.yBodyRot);
        remember(beast, kind, s, partial, ticks, bodyYaw, size);
        float under = beast.deathTime > 0 ? CreatureRig.smooth((beast.deathTime + partial) / RinneBeast.SINKS) : s.act == RinneBeast.SINK ? CreatureRig.smooth(s.age / RinneBeast.SINKS)
                : s.act == RinneBeast.RISE ? 1 - CreatureRig.smooth(s.age / (RinneBeast.RISES - 4f)) : 0;
        boolean mine = Minecraft.getInstance().player != null && Minecraft.getInstance().player.getUUID().equals(beast.caller());
        s.gives += ((inTheWay(beast, s, size) ? 1 : 0) - s.gives) * 0.16f;
        float alpha = beast.unseen() ? mine ? 0.42f : 0.05f : s.gives > 0.03f ? Mth.lerp(s.gives, 0.95f, 0.16f) : 1f;
        shadowRadius = under > 0.2f || beast.unseen() ? 0 : beast.getBbWidth() * 0.5f;

        if (under > 0 || s.act == RinneBeast.RISE) {
            float wet = beast.deathTime > 0 ? CreatureRig.envelope(beast.deathTime / 20f, 1f) : CreatureRig.envelope(s.age / 20f, s.act == RinneBeast.RISE ? RinneBeast.RISES / 20f + 0.2f : RinneBeast.SINKS / 20f + 0.1f);
            pool(stack, buffers, beast.getBbWidth() * 1.15f + 0.5f, wet, ticks);
        }
        stack.pushPose();
        stack.translate(0, -under * (kind.height * beast.size() * 1.35f + 0.6f), 0);
        stack.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw + (under > 0 ? Mth.sin(ticks * 1.9f) * 2.2f * under : 0)));
        stack.scale(size, size, size);
        WheelBeastRig.pose(model, kind, s, ticks / 20f);
        if (kind == BeastKind.CENTIPEDE) {
            Matrix3f unturn = new Matrix3f().rotationY(-(180f - bodyYaw) * Mth.DEG_TO_RAD);
            WheelBeastRig.lay(model, s, unturn, size, ticks / 20f);
        }
        if (kind == BeastKind.PANDA && s.act == RinneBeast.ART2) { // a ball rolls
            float ball = CreatureRig.smooth(s.age / 5) * CreatureRig.smooth((52 - s.age) / 5);
            stack.translate(0, 0.95 * ball, 0);
            stack.mulPose(Axis.XP.rotation(-s.spin));
            stack.translate(0, -1.02 * ball, -0.05 * ball);
        }
        int overlay = LivingEntityRenderer.getOverlayCoords(beast, 0f);
        ResourceLocation texture = TEXTURES.get(kind);
        int lod = CreatureRig.lod(beast, size);
        float px = alpha < 1 || lod >= 2 ? 0 : Mth.clamp(0.0035f * (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(beast)) * 16f / size, 0.12f, lod == 0 ? 0.3f : 0.48f);
        float glow = alpha < 1 ? alpha * 0.5f : 0.62f;
        if (kind == BeastKind.DOG) {
            stack.scale(1 + 0.02f * Math.min(12, s.necks.size() - 1), 1 + 0.012f * Math.min(12, s.necks.size() - 1), 1); // its chest grows with what hangs on it
            draw(model, stack, buffers, texture, GLOWS.get(kind), light, overlay, alpha, px, glow, part -> !WheelBeastRig.HEAD.contains(part.name));
            for (int i = 0; i < s.necks.size(); i++) {
                WheelBeastRig.dogHead(model, s, ticks / 20f, i);
                draw(model, stack, buffers, texture, GLOWS.get(kind), light, overlay, alpha, i < 9 ? px : 0, glow, part -> WheelBeastRig.HEAD.contains(part.name));
            }
        } else {
            model.render(stack, buffers.getBuffer(alpha < 1 ? RenderType.entityTranslucent(texture) : RenderType.entityCutoutNoCull(texture)), light, overlay, 1f, 1f, 1f, alpha);
            if (px > 0) {
                model.renderOutline(stack, buffers.getBuffer(RenderType.entityCutout(texture)), light, px, 0.05f, 0.03f, 0.08f, NO_OUTLINE);
            }
            model.render(stack, buffers.getBuffer(RenderType.eyes(GLOWS.get(kind))), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glow * 0.86f, glow * 0.78f, glow, 1f);
        }
        stack.popPose();
        super.render(beast, yaw, partial, stack, buffers, light);
    }

    /** Does it stand between the camera and the player it looks at (or right in the camera)? Then it goes thin, so nobody fights blind behind their own beast. */
    private static boolean inTheWay(RinneBeast beast, WheelBeastRig.State s, float size) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getCameraEntity() != mc.player || mc.options.getCameraType().isFirstPerson() || mc.player.getVehicle() == beast) {
            return false;
        }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition(), eye = mc.player.getEyePosition();
        if (camera.distanceToSqr(eye) > 40 * 40) { // it looks from somewhere else
            return false;
        }
        if (beast.kind() == BeastKind.CENTIPEDE) {
            Vec3 way = eye.subtract(camera);
            double long2 = Math.max(0.01, way.lengthSqr()), wide = 1.1 * size + 0.4;
            for (int i = 0; s.from != null && i <= WheelBeastRig.SEGMENTS; i += 2) {
                org.joml.Vector3f at = WheelBeastRig.along(s, i * 0.25f * size);
                Vec3 to = s.from.add(at.x, at.y + 0.6 * size, at.z).subtract(camera);
                double t = Mth.clamp(to.dot(way) / long2, 0, 0.9);
                if (to.subtract(way.scale(t)).lengthSqr() < wide * wide) {
                    return true;
                }
            }
            return false;
        }
        net.minecraft.world.phys.AABB box = beast.getBoundingBox().inflate(0.35 * size, 0.2 * size, 0.35 * size);
        return box.contains(camera) || !box.contains(eye) && box.clip(camera, eye).isPresent();
    }

    /** Some of its parts: the body, or one of its heads. */
    private static void draw(BakedBbModel model, PoseStack stack, MultiBufferSource buffers, ResourceLocation texture, ResourceLocation lit, int light, int overlay, float alpha, float px, float glow,
                             java.util.function.Predicate<BakedBbModel.Part> only) {
        VertexConsumer out = buffers.getBuffer(alpha < 1 ? RenderType.entityTranslucent(texture) : RenderType.entityCutoutNoCull(texture));
        model.roots.forEach(root -> root.renderSome(stack, out, light, overlay, 1f, 1f, 1f, alpha, only));
        if (px > 0) {
            VertexConsumer ink = buffers.getBuffer(RenderType.entityCutout(texture));
            model.roots.forEach(root -> root.renderShell(stack, ink, light, OverlayTexture.NO_OVERLAY, px, 0.05f, 0.03f, 0.08f, 1f, only));
        }
        VertexConsumer eyes = buffers.getBuffer(RenderType.eyes(lit));
        model.roots.forEach(root -> root.renderSome(stack, eyes, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glow * 0.86f, glow * 0.78f, glow, 1f, only));
    }

    /** From what the entity does to what the body knows. */
    private static void remember(RinneBeast beast, BeastKind kind, WheelBeastRig.State s, float partial, float ticks, float bodyYaw, float size) {
        float dt = s.lastTicks < 0 ? 0 : Mth.clamp((ticks - s.lastTicks) / 20f, 0, 0.1f);
        s.lastTicks = ticks;
        s.act = beast.act();
        s.age = beast.tickCount - beast.since() + partial;
        Vec3 now = beast.getPosition(partial);
        double gone = Math.sqrt(Mth.square(beast.getX() - beast.xo) + Mth.square(beast.getZ() - beast.zo));
        float speed = (float) gone; // blocks a tick
        s.run = CreatureRig.approach(s.run, Mth.clamp(speed / (kind.pace * 1.15f), 0, 1), dt, 0.12f);
        float leg = switch (kind) {
            case RHINO, OX -> 0.80f;
            case DOG -> 0.85f;
            case PANDA -> 0.55f;
            case CHAMELEON -> 0.70f;
            case BIRD -> 0.6f;
            default -> 0.42f;
        } * size, swing = Mth.lerp(s.run, 0.30f, 1f) * 0.6f;
        s.phase += speed * 20 * dt * Mth.HALF_PI / Math.max(0.15f, swing * leg);
        float head = Mth.wrapDegrees(Mth.rotLerp(partial, beast.yHeadRotO, beast.yHeadRot) - bodyYaw), turn = dt <= 0 ? 0 : Mth.wrapDegrees(bodyYaw - s.lastYaw) / dt;
        s.lastYaw = bodyYaw;
        s.lookYaw = CreatureRig.approach(s.lookYaw, Mth.clamp(head, -55, 55) * Mth.DEG_TO_RAD, dt, 0.15f);
        s.lookPitch = CreatureRig.approach(s.lookPitch, kind == BeastKind.BIRD ? 0 : Mth.clamp(Mth.lerp(partial, beast.xRotO, beast.getXRot()), -30, 30) * Mth.DEG_TO_RAD, dt, 0.2f);
        s.roll = CreatureRig.approach(s.roll, Mth.clamp(-turn * (kind == BeastKind.BIRD ? 0.007f : 0.0012f), -0.7f, 0.7f), dt, 0.25f);
        s.air = !beast.onGround();
        Entity prey = beast.level().getEntity(beast.prey());
        s.far = prey == null ? 90 : (float) (prey.getBoundingBox().getCenter().distanceTo(beast.getEyePosition()) - beast.getBbWidth() * 0.3) * 16 / size;
        Entity held = beast.held();
        s.carries = CreatureRig.approach(s.carries, held != null || kind == BeastKind.BIRD && s.act == RinneBeast.ART2 ? 1 : 0, dt, 0.08f);
        if (kind == BeastKind.DOG) {
            WheelBeastRig.part(s, beast.heads(), dt);
        } else if (kind == BeastKind.PANDA) {
            s.spin = s.act == RinneBeast.ART2 ? s.spin + speed * 20 * dt / Math.max(0.5f, beast.getBbHeight() * 0.42f) : 0;
        } else if (kind == BeastKind.BIRD) {
            boolean dive = s.act == RinneBeast.ART;
            double rise = beast.getY() - beast.yo;
            s.fold = CreatureRig.approach(s.fold, beast.onGround() ? 1 : 0, dt, 0.18f);
            s.pitch = CreatureRig.approach(s.pitch, -Mth.lerp(partial, beast.xRotO, beast.getXRot()) * Mth.DEG_TO_RAD * 0.85f, dt, 0.12f);
            s.open = CreatureRig.approach(s.open, dive ? 0.05f : rise < -0.06 ? 0.12f : rise > 0.05 || speed < 0.2f ? 1f : 0.35f + 0.65f * Math.max(0, Mth.sin(ticks * 0.045f + s.seed % 7)), dt, 0.25f);
            s.flap += dt * (7f + 6f * s.open);
            s.spin += dt * (dive ? 38f : s.act == RinneBeast.READY ? 8f + s.age * 2 : 1.2f);
        } else if (kind == BeastKind.CHAMELEON) {
            s.tongue = s.act == RinneBeast.ART ? s.age < 4 ? s.age / 4f : 1 : CreatureRig.approach(s.tongue, 0, dt, 0.05f);
            if (s.tongue < 0.02f) {
                s.tongue = 0;
            }
        } else if (kind == BeastKind.CENTIPEDE) {
            boolean holds = s.act == RinneBeast.ART && prey != null && s.age > 1;
            if (holds) {
                Vec3 at = prey.getPosition(partial).subtract(now);
                s.coil = at.toVector3f();
                s.coilWide = prey.getBbWidth() * 0.5f + 0.34f * size * 0.5f + 0.1f;
                s.coilHigh = prey.getBbHeight() * 0.95f;
            }
            s.open = CreatureRig.approach(s.open, holds ? 1 : 0, dt, 0.10f);
            if (s.open < 0.02f && !holds) {
                s.coil = null;
            }
            s.rear = CreatureRig.approach(s.rear, s.coil != null || s.act == RinneBeast.RISE || s.act == RinneBeast.SINK ? 0 : s.act == RinneBeast.ART2 ? 1.5f : prey != null ? 0.95f : s.run < 0.15f ? 0.35f : 0.12f, dt, 0.18f);
            WheelBeastRig.trace(s, now, bodyYaw * Mth.DEG_TO_RAD);
        }
    }

    /** The floor while it is water: dark, with rings that run out over it. */
    private static void pool(PoseStack stack, MultiBufferSource buffers, float wide, float wet, float ticks) {
        if (wet <= 0.01f) {
            return;
        }
        Matrix4f m = stack.last().pose();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        int n = 40;
        band(out, m, 0, wide * 0.72f, 0.03f, 0x0C0718, 0.86f * wet, 0x120A26, 0.80f * wet, n);
        band(out, m, wide * 0.72f, wide, 0.03f, 0x120A26, 0.80f * wet, 0x2A1C50, 0, n);
        for (int i = 0; i < 4; i++) {
            float t = Mth.frac(ticks * 0.028f + i * 0.25f), r = wide * (0.12f + 0.86f * t), k = Mth.sin(t * Mth.PI) * wet;
            band(out, m, r - 0.07f, r, 0.045f, 0xB9A4FF, 0, 0xD9CCFF, 0.75f * k, n);
            band(out, m, r, r + 0.05f, 0.045f, 0xD9CCFF, 0.75f * k, 0xB9A4FF, 0, n);
        }
    }

    private static void band(VertexConsumer out, Matrix4f m, float r0, float r1, float y, int c0, float a0, int c1, float a1, int n) {
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            dot(out, m, Mth.cos(a) * r0, y, Mth.sin(a) * r0, c0, a0);
            dot(out, m, Mth.cos(a) * r1, y, Mth.sin(a) * r1, c1, a1);
            dot(out, m, Mth.cos(b) * r1, y, Mth.sin(b) * r1, c1, a1);
            dot(out, m, Mth.cos(b) * r0, y, Mth.sin(b) * r0, c0, a0);
        }
    }

    private static void dot(VertexConsumer out, Matrix4f m, float x, float y, float z, int color, float a) {
        out.vertex(m, x, y, z).color(color >> 16 & 255, color >> 8 & 255, color & 255, Math.round(255 * Mth.clamp(a, 0, 1))).endVertex();
    }

    // ---------------------------------------------------------------- small, in a window of the ring

    private static final Map<BeastKind, WheelBeastRig.State> SMALL = new EnumMap<>(BeastKind.class);

    /** The animal standing in {@code stack} (pixels, y down), {@code high} pixels large, seen from {@code turn}. */
    static void still(BeastKind kind, PoseStack stack, MultiBufferSource buffers, float high, float turn, float t, float shade) {
        still(kind, stack, buffers, high * fills(kind), turn, t, shade, kind == BeastKind.PANDA ? 1.05f : kind == BeastKind.CENTIPEDE ? 0.2f : 0.85f, 18);
    }

    /** How much of a window's height one block of the model takes, so that each kind fills it. */
    static float fills(BeastKind kind) {
        return switch (kind) {
            case CENTIPEDE -> 0.27f;
            case BIRD, LOBSTER -> 0.31f;
            case CHAMELEON -> 0.30f;
            case DOG, PANDA -> 0.42f;
            default -> 0.38f;
        };
    }

    /** {@code size}: pixels to one block of the model; {@code low}: how far over its feet the stack's place is; {@code tilt}: how far it is looked down on. */
    static void still(BeastKind kind, PoseStack stack, MultiBufferSource buffers, float size, float turn, float t, float shade, float low, float tilt) {
        BakedBbModel model = BbModels.get(MODELS.get(kind));
        if (model == null) {
            return;
        }
        WheelBeastRig.State s = SMALL.computeIfAbsent(kind, k -> new WheelBeastRig.State(k.ordinal() * 77L));
        s.open = 0.6f;
        s.flap = t * 8;
        s.spin = t * 2;
        s.pitch = 0.1f;
        stack.pushPose();
        stack.scale(size, -size, size);
        stack.mulPose(Axis.XP.rotationDegrees(tilt));
        stack.mulPose(Axis.YP.rotation(Mth.PI + turn));
        stack.translate(0, -low, kind == BeastKind.CENTIPEDE ? -1.2f : 0);
        WheelBeastRig.pose(model, kind, s, t);
        if (kind == BeastKind.DOG) {
            s.necks.clear();
            WheelBeastRig.part(s, 1, 0);
            WheelBeastRig.dogHead(model, s, t, 0);
        }
        if (kind == BeastKind.CENTIPEDE) {
            for (int i = 1; i < WheelBeastRig.SEGMENTS; i++) {
                model.part("seg" + i).yRot += 0.30f * Mth.sin(t * 1.4f - i * 0.6f);
            }
        }
        model.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURES.get(kind))), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, shade, shade, shade, 1f);
        model.render(stack, buffers.getBuffer(RenderType.eyes(GLOWS.get(kind))), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, shade, shade, shade, 1f);
        stack.popPose();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class WheelBeastCleanup {
        private WheelBeastCleanup() {}

        @SubscribeEvent
        public static void wheelBeastLeaves(EntityLeaveLevelEvent event) {
            if (event.getLevel().isClientSide()) {
                STATES.remove(event.getEntity().getId());
            }
        }
    }
}
