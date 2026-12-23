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
        for (ClientEyeArts.Feather feather : ClientEyeArts.FEATHERS) {
            feather(stack, solid, feather, partial);
        }
        each(Hold.THORNS, mc, (entity, held) -> thorns(stack, solid, entity.getPosition(partial), held, time));
        for (ClientEyeArts.Orb orb : ClientEyeArts.ORBS.values()) {
            sphere(stack, solid, orb, eye, time);
        }
        each(Hold.STILL, mc, (entity, held) -> StoppedTime.draw(stack, solid, entity, held, camera, partial, time));
        each(Hold.CORD, mc, (entity, held) -> {
            Entity other = mc.level.getEntity(held.other());
            if (other != null) {
                SoulCord.draw(stack, solid, entity, other, held, camera, partial, time);
            }
        });
        InkCircle.draw(stack, solid, time);
        buffers.endBatch(RenderType.debugQuads());
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (ClientEyeArts.Orb orb : ClientEyeArts.ORBS.values()) {
            halo(stack, glow, orb, camera, time);
        }
        each(Hold.STILL, mc, (entity, held) -> StoppedTime.ground(stack, glow, entity, held, partial, time));
        each(Hold.CORD, mc, (entity, held) -> {
            Entity other = mc.level.getEntity(held.other());
            if (other != null) {
                SoulCord.light(stack, glow, entity, other, held, camera, partial, time);
            }
        });
        each(Hold.MARK, mc, (entity, held) -> mark(stack, glow, entity, camera, partial, time));
        each(Hold.THORNS, mc, (entity, held) -> embers(stack, glow, entity.getPosition(partial), held, time));
        buffers.endBatch(RenderType.lightning());
        each(Hold.STILL, mc, (entity, held) -> StoppedTime.letters(stack, buffers, entity, held, camera, partial, time));
        for (ClientEyeArts.Crow crow : ClientEyeArts.CROWS) {
            crow(stack, buffers, crow, net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, net.minecraft.core.BlockPos.containing(crow.at)), partial);
        }
        each(Hold.CROWS, mc, (entity, held) -> circling(stack, buffers, entity, held, partial, time,
                net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, entity.blockPosition().above())));
        buffers.endBatch();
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

    private static void crow(PoseStack stack, MultiBufferSource buffers, ClientEyeArts.Crow crow, int light, float partial) {
        Vec3 at = crow.before.lerp(crow.at, partial);
        float age = crow.age + partial;
        float size = crow.size * Math.min(1f, (crow.life - age) / 5f + 0.05f);
        if (size <= 0) {
            return;
        }
        crow(stack, buffers, at, crow.speed, size, age * 1.25f + crow.beat, 0f, crow.beat > 5f, light);
    }

    /** One crow in the air at {@code at}, flying {@code speed}'s way, banking into its turn. */
    private static void crow(PoseStack stack, MultiBufferSource buffers, Vec3 at, Vec3 speed, float size, float beat, float bank, boolean red, int light) {
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(Axis.YP.rotation((float) Math.atan2(-speed.x, -speed.z)));
        stack.mulPose(Axis.XP.rotation((float) Math.asin(Mth.clamp(speed.normalize().y, -0.8, 0.8))));
        stack.mulPose(Axis.ZP.rotation(bank));
        stack.scale(size, size, size);
        stack.translate(0, -0.35, 0);
        CrowModel.fly(stack, buffers, light, beat, Mth.clamp(0.5f + Mth.sin(beat * 0.13f) * 1.6f, 0f, 0.8f), red);
        stack.popPose();
    }

    /** Yatagarasu: crows wheel round a body that is no longer quite there. */
    private static void circling(PoseStack stack, MultiBufferSource buffers, Entity entity, ClientEyeArts.Held held, float partial, float time, int light) {
        float in = Mth.clamp((time - held.since()) / 10f, 0f, 1f) * Mth.clamp((held.until() - time) / 8f, 0f, 1f);
        Vec3 middle = entity.getPosition(partial);
        boolean own = entity == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        for (int i = 0; i < 9; i++) {
            float way = i % 2 == 0 ? 1f : -1f, speed = 0.11f + 0.017f * (i % 4), turn = way * time * speed + i * 2.4f;
            float r = (own ? 2.6f : 1.15f) + 0.35f * (i % 3) + 0.2f * Mth.sin(time * 0.07f + i), up = 0.35f + (i * 5 % 9) * 0.24f + 0.18f * Mth.sin(time * 0.11f + i * 1.9f);
            Vec3 at = middle.add(Mth.cos(turn) * r, up, Mth.sin(turn) * r);
            Vec3 flies = new Vec3(-Mth.sin(turn) * way, 0.25 * Mth.cos(time * 0.11f + i * 1.9f), Mth.cos(turn) * way);
            crow(stack, buffers, at, flies, (0.42f + 0.05f * (i % 4)) * in + 0.001f, time * 1.1f + i * 1.3f, way * 0.55f, i % 4 == 0, light);
        }
    }

    /** A feather let go: it rocks from side to side as it comes down. */
    private static void feather(PoseStack stack, VertexConsumer out, ClientEyeArts.Feather f, float partial) {
        float age = f.age + partial, rock = Mth.sin(age * 0.16f + f.turn), fade = Mth.clamp((f.life - age) / 12f, 0f, 1f);
        Vec3 at = f.before.lerp(f.at, partial);
        stack.pushPose();
        stack.translate(at.x + Mth.cos(f.turn) * rock * 0.28, at.y, at.z + Mth.sin(f.turn) * rock * 0.28);
        stack.mulPose(Axis.YP.rotation(f.turn + age * 0.03f));
        stack.mulPose(Axis.ZP.rotation(rock * 0.9f));
        stack.scale(f.size, f.size, f.size);
        Matrix4f m = stack.last().pose();
        int dark = tone(0x0C0C12, 0.96f * fade), mid = tone(0x20222F, 0.96f * fade), shaft = tone(0x4A4A5A, 0.96f * fade);
        for (int s = -1; s <= 1; s += 2) {
            quad(out, m, 0, 0, -0.5f, s * 0.10f, 0.02f, -0.28f, s * 0.12f, 0.03f, 0.2f, 0, 0, 0.42f, s > 0 ? mid : dark);
        }
        quad(out, m, -0.008f, 0.005f, -0.62f, 0.008f, 0.005f, -0.62f, 0.008f, 0.005f, 0.36f, -0.008f, 0.005f, 0.36f, shaft);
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

    /** What burns between the thorns: violet tongues that lick up from the ground. */
    private static void embers(PoseStack stack, VertexConsumer out, Vec3 at, ClientEyeArts.Held held, float time) {
        float up = Mth.clamp((time - held.since()) / 6f, 0f, 1f) * Mth.clamp((held.until() - time) / 8f, 0f, 1f);
        Matrix4f m = stack.last().pose();
        for (int i = 0; i < 30; i++) {
            float turn = i * Mth.TWO_PI / 30f + 0.1f, ring = 1.55f + (i * 7 % 5) * 0.3f;
            float cycle = Mth.positiveModulo(time * 0.09f + i * 0.37f, 1f), tall = (0.5f + 0.9f * cycle) * up, w = 0.16f * (1f - cycle * 0.6f);
            float x = (float) at.x + Mth.cos(turn) * ring, z = (float) at.z + Mth.sin(turn) * ring, y = (float) at.y + 0.02f;
            float tx = -Mth.sin(turn) * w, tz = Mth.cos(turn) * w, lean = 0.25f * Mth.sin(time * 0.4f + i);
            int low = tone(0x8A28D0, 0.75f * (1f - cycle) * up), high = 0x5A1080;
            for (int side = -1; side <= 1; side += 2) {
                vertex(out, m, x - tx * side, y, z - tz * side, low);
                vertex(out, m, x + tx * side, y, z + tz * side, low);
                vertex(out, m, x + tx * lean * 2, y + tall, z + tz * lean * 2, high);
                vertex(out, m, x + tx * lean * 2, y + tall, z + tz * lean * 2, high);
            }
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
    static void ring(VertexConsumer out, Matrix4f m, float a, float b, float c, int color, float alpha, int parts, float turn, float uneven) {
        for (int i = 0; i < parts; i++) {
            float t0 = turn + Mth.TWO_PI * i / parts, t1 = turn + Mth.TWO_PI * (i + 1) / parts;
            int l0 = tone(color, alpha * (1f - uneven * (0.5f + 0.5f * Mth.sin(t0 * 3f + 1f)))), l1 = tone(color, alpha * (1f - uneven * (0.5f + 0.5f * Mth.sin(t1 * 3f + 1f))));
            int none = color & 0xFFFFFF;
            band(out, m, t0, t1, a, b, none, none, l1, l0);
            band(out, m, t0, t1, b, c, l0, l1, none, none);
        }
    }

    static void band(VertexConsumer out, Matrix4f m, float t0, float t1, float in, float ex, int c0, int c1, int c2, int c3) {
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

    static void plane(VertexConsumer out, Matrix4f m, float t0, float t1, float in, float ex, float z, int inner, int outer) {
        float x0 = Mth.cos(t0), y0 = Mth.sin(t0), x1 = Mth.cos(t1), y1 = Mth.sin(t1);
        vertex(out, m, x0 * in, y0 * in, z, inner);
        vertex(out, m, x1 * in, y1 * in, z, inner);
        vertex(out, m, x1 * ex, y1 * ex, z, outer);
        vertex(out, m, x0 * ex, y0 * ex, z, outer);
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

    /** 0 right at the viewer's eyes (their own cord mustn't fill their view), 1 from two blocks on. */
    static float clear(Vec3 at, Vec3 eye) {
        return Mth.clamp((float) at.distanceTo(eye) - 1f, 0f, 1f);
    }

    static void ribbon(VertexConsumer out, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        for (Vec3 p : new Vec3[] {a, b, c, d, d, c, b, a}) {
            vertex(out, m, (float) p.x, (float) p.y, (float) p.z, color);
        }
    }

    // ---------------------------------------------------------------- shapes

    static int tone(int rgb, float alpha) {
        return (int) (Mth.clamp(alpha, 0f, 1f) * 255) << 24 | rgb & 0xFFFFFF;
    }

    static void quad(VertexConsumer out, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, int color) {
        vertex(out, m, x0, y0, z0, color);
        vertex(out, m, x1, y1, z1, color);
        vertex(out, m, x2, y2, z2, color);
        vertex(out, m, x3, y3, z3, color);
    }

    static void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, int argb) {
        out.vertex(m, x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).endVertex();
    }
}
