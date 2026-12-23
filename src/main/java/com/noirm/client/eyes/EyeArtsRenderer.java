package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.dojutsu.EyeArtPackets.Hold;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Map;

/**
 * Draws the Mangekyō's arts: black flames on a body, Kagutsuchi's thorns, Ōhirume's black spheres, a crow burst, the ring
 * round what stands still, the cord between two lives and the mark of what an eye holds. Plain coloured shapes, no textures
 * of their own but the black fire's.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class EyeArtsRenderer {
    @SuppressWarnings("deprecation")
    private static final Material FIRE_0 = new Material(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS, Noirm.id("block/black_flames_0"));
    @SuppressWarnings("deprecation")
    private static final Material FIRE_1 = new Material(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS, Noirm.id("block/black_flames_1"));

    private EyeArtsRenderer() {}

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) {
            ClientEyeArts.tick();
        }
    }

    /** What stands still in time doesn't move here either: no step, no idle sway. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void stillTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() && !(entity instanceof Player) && ClientEyeArts.isHeld(Hold.STILL, entity.getId())) {
            entity.setOldPosAndRot();
            entity.yBodyRotO = entity.yBodyRot;
            entity.yHeadRotO = entity.yHeadRot;
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- black flames on a body

    @SubscribeEvent
    public static void burning(RenderLivingEvent.Post<?, ?> event) {
        if (ClientEyeArts.FLAMES.containsKey(event.getEntity().getId())) {
            flames(event.getPoseStack(), event.getMultiBufferSource(), event.getEntity().getBbWidth(), event.getEntity().getBbHeight());
        }
    }

    /** As the game draws a burning body, with our fire. */
    private static void flames(PoseStack stack, MultiBufferSource buffers, float width, float height) {
        stack.pushPose();
        float scale = width * 1.5f;
        stack.scale(scale, scale, scale);
        stack.mulPose(Axis.YP.rotationDegrees(-Minecraft.getInstance().gameRenderer.getMainCamera().getYRot()));
        float left = height / scale, half = 0.5f, y = 0f, z = 0f;
        stack.translate(0, 0, -0.3f + (int) left * 0.02f);
        VertexConsumer out = buffers.getBuffer(Sheets.cutoutBlockSheet());
        PoseStack.Pose pose = stack.last();
        for (int row = 0; left > 0; row++) {
            TextureAtlasSprite sprite = (row % 2 == 0 ? FIRE_0 : FIRE_1).sprite();
            float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
            if (row / 2 % 2 == 0) {
                float swap = u1;
                u1 = u0;
                u0 = swap;
            }
            fire(pose, out, half, -y, z, u1, v1);
            fire(pose, out, -half, -y, z, u0, v1);
            fire(pose, out, -half, 1.4f - y, z, u0, v0);
            fire(pose, out, half, 1.4f - y, z, u1, v0);
            left -= 0.45f;
            y -= 0.45f;
            half *= 0.9f;
            z += 0.03f;
        }
        stack.popPose();
    }

    private static void fire(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float u, float v) {
        out.vertex(pose.pose(), x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), 0, 1, 0).endVertex();
    }

    // ---------------------------------------------------------------- everything in the world

    @SubscribeEvent
    public static void renderEyeArts(RenderLevelStageEvent event) {
        ClientEyeArts.checkWorld();
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null) {
            return;
        }
        float partial = event.getPartialTick(), time = ClientEyeArts.now() + partial;
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer solid = buffers.getBuffer(RenderType.debugQuads());
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        for (ClientEyeArts.Crow crow : ClientEyeArts.CROWS) {
            crow(stack, solid, crow, partial);
        }
        each(Hold.THORNS, mc, (entity, held) -> thorns(stack, solid, entity.getPosition(partial), held, time));
        for (ClientEyeArts.Orb orb : ClientEyeArts.ORBS.values()) {
            sphere(stack, solid, orb, eye, time);
        }
        buffers.endBatch(RenderType.debugQuads());
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (ClientEyeArts.Orb orb : ClientEyeArts.ORBS.values()) {
            halo(stack, glow, orb, camera, time);
        }
        each(Hold.STILL, mc, (entity, held) -> clock(stack, glow, entity, held, partial, time));
        each(Hold.MARK, mc, (entity, held) -> mark(stack, glow, entity, camera, partial, time));
        each(Hold.CORD, mc, (entity, held) -> {
            Entity other = mc.level.getEntity(held.other());
            if (other != null) {
                cord(stack, glow, entity.getPosition(partial).add(0, entity.getBbHeight() * 0.6, 0), other.getPosition(partial).add(0, other.getBbHeight() * 0.6, 0),
                        eye, time, Mth.clamp((held.until() - time) / 10f, 0f, 1f));
            }
        });
        buffers.endBatch(RenderType.lightning());
        stack.popPose();
    }

    private interface Drawn {
        void draw(Entity entity, ClientEyeArts.Held held);
    }

    private static void each(Hold hold, Minecraft mc, Drawn draw) {
        for (Map.Entry<Integer, ClientEyeArts.Held> entry : ClientEyeArts.HOLDS.get(hold).entrySet()) {
            Entity entity = mc.level.getEntity(entry.getKey());
            if (entity != null) {
                draw.draw(entity, entry.getValue());
            }
        }
    }

    // ---------------------------------------------------------------- crows

    private static void crow(PoseStack stack, VertexConsumer out, ClientEyeArts.Crow crow, float partial) {
        Vec3 at = crow.before.lerp(crow.at, partial);
        float age = crow.age + partial;
        float size = crow.size * Math.min(1f, (crow.life - age) / 5f + 0.05f);
        if (size <= 0) {
            return;
        }
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(Axis.YP.rotation((float) Math.atan2(-crow.speed.x, -crow.speed.z)));
        stack.mulPose(Axis.XP.rotation((float) Math.asin(Mth.clamp(crow.speed.normalize().y, -0.8, 0.8))));
        stack.scale(size, size, size);
        Matrix4f m = stack.last().pose();
        float flap = Mth.sin(age * 1.5f + crow.beat) * 0.75f;
        // body: head and beak to the front (-z), a wedge of a tail
        quad(out, m, -0.07f, 0, -0.22f, 0.07f, 0, -0.22f, 0.09f, 0.02f, 0.18f, -0.09f, 0.02f, 0.18f, 0xF0101016);
        quad(out, m, -0.03f, 0.01f, -0.36f, 0.03f, 0.01f, -0.36f, 0.07f, 0, -0.22f, -0.07f, 0, -0.22f, 0xF0202028);
        quad(out, m, -0.05f, 0.02f, 0.16f, 0.05f, 0.02f, 0.16f, 0.13f, 0.03f, 0.4f, -0.13f, 0.03f, 0.4f, 0xF00A0A0E);
        for (int s = -1; s <= 1; s += 2) {
            float x1 = s * 0.3f, y1 = flap * 0.22f, x2 = s * 0.62f, y2 = flap * 0.5f - Math.abs(flap) * 0.08f;
            quad(out, m, s * 0.05f, 0, -0.16f, x1, y1, -0.2f, x1, y1, 0.12f, s * 0.05f, 0, 0.14f, 0xF0141419);
            quad(out, m, x1, y1, -0.2f, x2, y2, -0.06f, x2 * 0.94f, y2, 0.16f, x1, y1, 0.12f, 0xF00C0C10);
        }
        stack.popPose();
    }

    // ---------------------------------------------------------------- Kagutsuchi's thorns

    private static void thorns(PoseStack stack, VertexConsumer out, Vec3 at, ClientEyeArts.Held held, float time) {
        float up = Mth.clamp((time - held.since()) / 6f, 0f, 1f) * Mth.clamp((held.until() - time) / 8f, 0f, 1f);
        for (int i = 0; i < 26; i++) {
            float ring = i % 2 == 0 ? 1.7f : 2.7f;
            float turn = i * Mth.TWO_PI / 26f + Mth.sin(time * 0.06f + i) * 0.05f;
            float sway = Mth.sin(time * 0.31f + i * 2.1f);
            float tall = (i % 2 == 0 ? 1.5f : 2.3f) * up * (0.85f + 0.2f * sway);
            stack.pushPose();
            stack.translate(at.x + Mth.cos(turn) * ring, at.y, at.z + Mth.sin(turn) * ring);
            stack.mulPose(Axis.YP.rotation(-turn));
            stack.mulPose(Axis.ZP.rotation(-0.42f - 0.09f * sway)); // leaning outward
            Matrix4f m = stack.last().pose();
            float w = 0.2f;
            spike(out, m, w, tall, 0xF2050007, 0xE05A1080);
            stack.popPose();
        }
    }

    /** A four-sided thorn, black, its edges burning violet toward the point. */
    private static void spike(VertexConsumer out, Matrix4f m, float w, float tall, int base, int tip) {
        float[][] corners = {{-w, -w}, {w, -w}, {w, w}, {-w, w}};
        for (int i = 0; i < 4; i++) {
            float[] a = corners[i], b = corners[(i + 1) % 4];
            float bend = tall * 0.6f;
            vertex(out, m, a[0], 0, a[1], base);
            vertex(out, m, b[0], 0, b[1], base);
            vertex(out, m, b[0] * 0.55f + 0.1f, bend, b[1] * 0.55f, base);
            vertex(out, m, a[0] * 0.55f + 0.1f, bend, a[1] * 0.55f, i % 2 == 0 ? tip : base);
            vertex(out, m, a[0] * 0.55f + 0.1f, bend, a[1] * 0.55f, i % 2 == 0 ? tip : base);
            vertex(out, m, b[0] * 0.55f + 0.1f, bend, b[1] * 0.55f, base);
            vertex(out, m, 0.32f, tall, 0, tip);
            vertex(out, m, 0.32f, tall, 0, tip);
        }
    }

    // ---------------------------------------------------------------- Ōhirume

    private static float size(ClientEyeArts.Orb orb, float time) {
        float in = Mth.clamp((time - orb.since) / 6f, 0f, 1f);
        float out = orb.gone < 0 ? 1f : Mth.clamp(1f - (time - orb.gone) / 7f, 0f, 1f);
        return orb.radius * (1f - (1f - in) * (1f - in)) * out * (1f + 0.03f * Mth.sin(time * 0.9f));
    }

    private static Vec3 place(ClientEyeArts.Orb orb, float time) {
        return orb.before.lerp(orb.at, Mth.clamp((time - orb.moved) / 2f, 0f, 1f));
    }

    /** Black all through, with the light bent round its rim. */
    private static void sphere(PoseStack stack, VertexConsumer out, ClientEyeArts.Orb orb, Vec3 eye, float time) {
        float r = size(orb, time);
        if (r < 0.01f) {
            return;
        }
        Vec3 at = place(orb, time);
        Vec3 look = eye.subtract(at).normalize();
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        Matrix4f m = stack.last().pose();
        int rows = 14, cols = 24;
        for (int i = 0; i < rows; i++) {
            float a0 = Mth.PI * i / rows, a1 = Mth.PI * (i + 1) / rows;
            for (int j = 0; j < cols; j++) {
                float b0 = Mth.TWO_PI * j / cols, b1 = Mth.TWO_PI * (j + 1) / cols;
                ball(out, m, r, a0, b0, look);
                ball(out, m, r, a1, b0, look);
                ball(out, m, r, a1, b1, look);
                ball(out, m, r, a0, b1, look);
            }
        }
        stack.popPose();
    }

    private static void ball(VertexConsumer out, Matrix4f m, float r, float a, float b, Vec3 look) {
        float x = Mth.sin(a) * Mth.cos(b), y = Mth.cos(a), z = Mth.sin(a) * Mth.sin(b);
        float rim = 1f - Math.abs((float) (x * look.x + y * look.y + z * look.z));
        rim = (float) Math.pow(rim, 3.5);
        int red = (int) (8 + 190 * rim), green = (int) (2 + 24 * rim), blue = (int) (12 + 60 * rim);
        vertex(out, m, x * r, y * r, z * r, 0xFF000000 | red << 16 | green << 8 | blue);
    }

    /** The bright ring at its edge and the disc of what falls in. */
    private static void halo(PoseStack stack, VertexConsumer out, ClientEyeArts.Orb orb, Camera camera, float time) {
        float r = size(orb, time);
        if (r < 0.01f) {
            return;
        }
        Vec3 at = place(orb, time);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.pushPose();
        stack.mulPose(camera.rotation());
        ring(out, stack.last().pose(), r * 0.98f, r * 1.08f, r * 1.5f, 0xFF4060, 0.95f, 40, time * 0.05f, 0f);
        stack.popPose();
        stack.mulPose(Axis.XP.rotation(0.45f + Mth.sin(time * 0.03f) * 0.12f));
        stack.mulPose(Axis.ZP.rotation(0.25f));
        stack.mulPose(Axis.YP.rotation(-time * 0.22f));
        stack.mulPose(Axis.XP.rotation(Mth.HALF_PI));
        ring(out, stack.last().pose(), r * 1.15f, r * 1.5f, r * 2.5f, 0xFF7088, 0.75f, 48, 0f, 0.7f);
        stack.popPose();
    }

    /** A flat ring in the XY plane: nothing inside {@code a}, brightest at {@code b}, gone at {@code c}. */
    private static void ring(VertexConsumer out, Matrix4f m, float a, float b, float c, int color, float alpha, int parts, float turn, float uneven) {
        for (int i = 0; i < parts; i++) {
            float t0 = turn + Mth.TWO_PI * i / parts, t1 = turn + Mth.TWO_PI * (i + 1) / parts;
            int l0 = tone(color, alpha * (1f - uneven * (0.5f + 0.5f * Mth.sin(t0 * 3f + 1f)))), l1 = tone(color, alpha * (1f - uneven * (0.5f + 0.5f * Mth.sin(t1 * 3f + 1f))));
            int none = color & 0xFFFFFF;
            band(out, m, t0, t1, a, b, none, none, l1, l0);
            band(out, m, t0, t1, b, c, l0, l1, none, none);
        }
    }

    private static void band(VertexConsumer out, Matrix4f m, float t0, float t1, float in, float ex, int c0, int c1, int c2, int c3) {
        float x0 = Mth.cos(t0), y0 = Mth.sin(t0), x1 = Mth.cos(t1), y1 = Mth.sin(t1);
        // both faces: this render type hides the far side
        vertex(out, m, x0 * in, y0 * in, 0, c0);
        vertex(out, m, x1 * in, y1 * in, 0, c1);
        vertex(out, m, x1 * ex, y1 * ex, 0, c2);
        vertex(out, m, x0 * ex, y0 * ex, 0, c3);
        vertex(out, m, x0 * ex, y0 * ex, 0, c3);
        vertex(out, m, x1 * ex, y1 * ex, 0, c2);
        vertex(out, m, x1 * in, y1 * in, 0, c1);
        vertex(out, m, x0 * in, y0 * in, 0, c0);
    }

    // ---------------------------------------------------------------- Tokoyo, the mark, the cord

    /** A clock's face round its feet whose hand has stopped, and a second ring that still turns above it. */
    private static void clock(PoseStack stack, VertexConsumer out, Entity entity, ClientEyeArts.Held held, float partial, float time) {
        float in = Mth.clamp((time - held.since()) / 5f, 0f, 1f) * Mth.clamp((held.until() - time) / 6f, 0f, 1f);
        float r = (entity.getBbWidth() * 0.5f + 0.75f) * (1.6f - 0.6f * in);
        Vec3 at = entity.getPosition(partial);
        stack.pushPose();
        stack.translate(at.x, at.y + 0.04, at.z);
        stack.mulPose(Axis.XP.rotation(Mth.HALF_PI));
        Matrix4f m = stack.last().pose();
        ring(out, m, r * 0.93f, r * 0.97f, r * 1.08f, 0xD8E4FF, 0.8f * in, 40, 0f, 0f);
        for (int i = 0; i < 12; i++) {
            float t = i * Mth.TWO_PI / 12f, w = i % 3 == 0 ? 0.05f : 0.025f;
            band(out, m, t - w, t + w, r * (i % 3 == 0 ? 0.68f : 0.78f), r * 0.9f, tone(0xFFFFFF, 0.7f * in), tone(0xFFFFFF, 0.7f * in), tone(0xFFFFFF, 0.7f * in), tone(0xFFFFFF, 0.7f * in));
        }
        float shake = Mth.sin(time * 2.4f) * 0.015f, hand = -Mth.HALF_PI + shake; // it strains to go on
        band(out, m, hand - 0.03f, hand + 0.03f, 0.04f, r * 0.66f, tone(0xFF4050, in), tone(0xFF4050, in), tone(0xFF4050, in), tone(0xFF4050, in));
        stack.popPose();
        stack.pushPose();
        stack.translate(at.x, at.y + entity.getBbHeight() * (0.5 + 0.5 * (1 - in)), at.z);
        stack.mulPose(Axis.XP.rotation(Mth.HALF_PI + 0.2f));
        ring(out, stack.last().pose(), r * 0.96f, r, r * 1.05f, 0xC0D0FF, 0.5f * in, 36, time * 0.01f, 0.8f);
        stack.popPose();
    }

    /** An eye that hangs over what Shin's sight has hold of. */
    private static void mark(PoseStack stack, VertexConsumer out, Entity entity, Camera camera, float partial, float time) {
        Vec3 at = entity.getPosition(partial);
        stack.pushPose();
        stack.translate(at.x, at.y + entity.getBbHeight() + 0.45, at.z);
        stack.mulPose(camera.rotation());
        Matrix4f m = stack.last().pose();
        ring(out, m, 0.13f, 0.16f, 0.21f, 0xE8E8F8, 0.9f, 24, 0f, 0f);
        for (int i = 0; i < 3; i++) {
            float t = time * 0.09f + i * Mth.TWO_PI / 3f;
            band(out, m, t, t + 0.75f, 0.05f, 0.1f, tone(0xFF3040, 0.9f), tone(0xFF3040, 0.2f), tone(0xFF3040, 0.2f), tone(0xFF3040, 0.9f));
        }
        stack.popPose();
    }

    /** A red cord that hangs and shivers between two chests, with a bead sliding along it. */
    private static void cord(PoseStack stack, VertexConsumer out, Vec3 a, Vec3 b, Vec3 eye, float time, float alpha) {
        Matrix4f m = stack.last().pose();
        int parts = 28;
        Vec3 way = b.subtract(a);
        float sag = (float) Math.min(1.2, way.length() * 0.08);
        for (int strand = 0; strand < 2; strand++) {
            Vec3 last = null;
            Vec3 side = null;
            for (int i = 0; i <= parts; i++) {
                float t = i / (float) parts, env = Mth.sin(t * Mth.PI);
                float wind = t * 16f - time * 0.35f + strand * Mth.PI;
                Vec3 p = a.add(way.scale(t)).add(Mth.cos(wind) * 0.07 * env, -sag * env + Mth.sin(wind) * 0.07 * env, Mth.sin(wind) * 0.07 * env);
                Vec3 wide = way.cross(eye.subtract(p)).normalize().scale(0.045 + 0.05 * bead(t, time));
                if (last != null) {
                    int c = tone(bead(t, time) > 0.5f ? 0xFFD0D0 : 0xFF2848, (0.8f + 0.2f * Mth.sin(time * 0.5f)) * alpha);
                    ribbon(out, m, last.add(side), last.subtract(side), p.subtract(wide), p.add(wide), c);
                }
                last = p;
                side = wide;
            }
        }
    }

    private static float bead(float t, float time) {
        float at = Mth.positiveModulo(time * 0.03f, 1f);
        return Mth.clamp(1f - Math.abs(t - at) * 14f, 0f, 1f);
    }

    private static void ribbon(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        for (Vec3 p : new Vec3[] {a, b, c, d, d, c, b, a}) {
            vertex(out, m, (float) p.x, (float) p.y, (float) p.z, color);
        }
    }

    // ---------------------------------------------------------------- shapes

    private static int tone(int rgb, float alpha) {
        return (int) (Mth.clamp(alpha, 0f, 1f) * 255) << 24 | rgb & 0xFFFFFF;
    }

    private static void quad(VertexConsumer out, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, int color) {
        vertex(out, m, x0, y0, z0, color);
        vertex(out, m, x1, y1, z1, color);
        vertex(out, m, x2, y2, z2, color);
        vertex(out, m, x3, y3, z3, color);
    }

    private static void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, int argb) {
        out.vertex(m, x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).endVertex();
    }
}
