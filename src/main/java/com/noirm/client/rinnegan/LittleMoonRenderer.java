package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.eyes.FallingStarRenderer;
import com.noirm.rinnegan.LittleMoon;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * The seed of the little moon (a hole in the sky with rings of light round it, and threads that reach down to the land), and the
 * whole moon while it falls: one mesh of the very blocks it was made of, glowing where the air burns on it. While it hangs there it
 * is made of real blocks and nothing of it is drawn here.
 */
public class LittleMoonRenderer extends EntityRenderer<LittleMoon> {
    /** What falling moons are made of, by entity id: the mesh is built when it is first drawn. */
    private static final Map<Integer, RinnePackets.Mass> MADE = new HashMap<>();
    private static final Map<Integer, VertexBuffer> MESHES = new HashMap<>();
    private static final int SIDES = 28, ROWS = 14;

    public LittleMoonRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0f;
    }

    public static void mass(RinnePackets.Mass mass) {
        VertexBuffer old = MESHES.remove(mass.entity());
        if (old != null) {
            old.close();
        }
        if (MADE.size() > 6) {
            MADE.clear();
            MESHES.values().forEach(VertexBuffer::close);
            MESHES.clear();
        }
        MADE.put(mass.entity(), mass);
    }

    @Override
    public ResourceLocation getTextureLocation(LittleMoon moon) {
        return Noirm.id("textures/entity/cloak/white.png");
    }

    @Override
    public boolean shouldRender(LittleMoon moon, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public void render(LittleMoon moon, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        LittleMoon.Phase phase = moon.phase();
        if (phase == LittleMoon.Phase.WHOLE) {
            return;
        }
        float age = moon.age(partial), time = moon.tickCount + partial;
        Vec3 drawn = new Vec3(Mth.lerp(partial, moon.xOld, moon.getX()), Mth.lerp(partial, moon.yOld, moon.getY()), Mth.lerp(partial, moon.zOld, moon.getZ()));
        Vec3 at = moon.middle(partial).subtract(drawn), eye = entityRenderDispatcher.camera.getPosition().subtract(moon.middle(partial));
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        if (phase == LittleMoon.Phase.RISE) {
            rising(moon, pose, buffers, age, time, eye);
        } else if (phase == LittleMoon.Phase.FALL) {
            falling(moon, pose, buffers, age, time);
        } else {
            float in = phase == LittleMoon.Phase.SEED ? Mth.clamp(age / 8f, 0f, 1f) : 1f;
            seed(pose, buffers, eye, (phase == LittleMoon.Phase.SEED ? 0.35f + 0.75f * Mth.clamp(age / LittleMoon.RISES, 0f, 1f) : 1.1f) * in, time,
                    phase == LittleMoon.Phase.GATHER ? Mth.clamp(age / 14f, 0f, 1f) : 0f, moon.radius());
        }
        pose.popPose();
    }

    /** Black, with a thin rim of light, and rings round it that open like the eye's. */
    static void seed(PoseStack pose, MultiBufferSource buffers, Vec3 eye, float size, float time, float gathers, float radius) {
        Matrix4f m = pose.last().pose();
        ball(buffers.getBuffer(RenderType.debugQuads()), m, size, 0xFF050308);
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        pose.pushPose(); // the rim and its light face whoever looks
        pose.mulPose(entityFacing(eye));
        Matrix4f flat = pose.last().pose();
        ring(glow, flat, size * 1.0f, size * 1.13f, 0xE9E0FF, 0.95f, 0xB9A4FF, 0.5f);
        ring(glow, flat, size * 1.13f, size * 2.2f, 0xB9A4FF, 0.42f, 0x5A3CC0, 0f);
        for (int k = 0; k < 4; k++) {
            float t = Mth.frac(time * 0.022f + k / 4f), r = size * (1.2f + (2.2f + 4f * gathers) * (1 - t));
            ring(glow, flat, r, r + size * 0.05f, 0xCDBEFF, 0.55f * Mth.sin(t * Mth.PI), 0xCDBEFF, 0.2f * Mth.sin(t * Mth.PI));
        }
        pose.popPose();
        for (int k = 0; k < 3; k++) { // three rings that turn round it like the paths of planets
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(time * (2.1f + k * 0.7f) + k * 60));
            pose.mulPose(Axis.XP.rotationDegrees(62 + 20 * k + 8 * Mth.sin(time * 0.05f + k)));
            float r = size * (1.7f + 0.55f * k);
            ring(glow, pose.last().pose(), r, r + size * 0.045f, 0xFFFFFF, 0.8f, 0xB9A4FF, 0.35f);
            pose.popPose();
        }
        if (gathers > 0f && radius > 0f) { // threads down to the land
            RandomSource random = RandomSource.create(7);
            for (int i = 0; i < 26; i++) {
                float a = random.nextFloat() * Mth.TWO_PI, far = radius * (0.5f + 2f * random.nextFloat()), phase = random.nextFloat();
                float t = Mth.frac(time * 0.035f + phase), spin = a + time * 0.012f;
                float y0 = -34 - radius * 1.5f, bottom = Mth.lerp(t, y0, -size), top = Mth.lerp(Math.min(1f, t + 0.22f), y0, -size);
                float r0 = far * (1 - t) * (1 - t), r1 = far * (1 - Math.min(1f, t + 0.22f)) * (1 - Math.min(1f, t + 0.22f));
                thread(glow, m, spin + t * 2.2f, r0, bottom, spin + (t + 0.22f) * 2.2f, r1, top, 0.05f + 0.05f * phase, 0.5f * gathers * Mth.sin(t * Mth.PI));
            }
        }
    }

    static org.joml.Quaternionf entityFacing(Vec3 eye) {
        float yaw = (float) Mth.atan2(eye.x, eye.z), pitch = (float) -Mth.atan2(eye.y, Math.sqrt(eye.x * eye.x + eye.z * eye.z));
        return new org.joml.Quaternionf().rotateY(yaw).rotateX(pitch);
    }

    /** A ball of nothing. */
    static void hole(MultiBufferSource buffers, Matrix4f m, float r) {
        ball(buffers.getBuffer(RenderType.debugQuads()), m, r, 0xFF050308);
    }

    private static void ball(VertexConsumer out, Matrix4f m, float r, int argb) {
        for (int row = 0; row < ROWS; row++) {
            float v0 = row * Mth.PI / ROWS, v1 = (row + 1) * Mth.PI / ROWS;
            for (int i = 0; i < SIDES; i++) {
                float a0 = i * Mth.TWO_PI / SIDES, a1 = (i + 1) * Mth.TWO_PI / SIDES;
                point(out, m, r, v0, a0, argb);
                point(out, m, r, v0, a1, argb);
                point(out, m, r, v1, a1, argb);
                point(out, m, r, v1, a0, argb);
            }
        }
    }

    private static void point(VertexConsumer out, Matrix4f m, float r, float v, float a, int argb) {
        out.vertex(m, Mth.sin(v) * Mth.cos(a) * r, Mth.cos(v) * r, Mth.sin(v) * Mth.sin(a) * r).color(argb).endVertex();
    }

    static void ring(VertexConsumer out, Matrix4f m, float r0, float r1, int in, float inA, int edge, float edgeA) {
        int n = 48;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            put(out, m, Mth.cos(a0) * r0, Mth.sin(a0) * r0, in, inA);
            put(out, m, Mth.cos(a1) * r0, Mth.sin(a1) * r0, in, inA);
            put(out, m, Mth.cos(a1) * r1, Mth.sin(a1) * r1, edge, edgeA);
            put(out, m, Mth.cos(a0) * r1, Mth.sin(a0) * r1, edge, edgeA);
            // and from behind
            put(out, m, Mth.cos(a0) * r1, Mth.sin(a0) * r1, edge, edgeA);
            put(out, m, Mth.cos(a1) * r1, Mth.sin(a1) * r1, edge, edgeA);
            put(out, m, Mth.cos(a1) * r0, Mth.sin(a1) * r0, in, inA);
            put(out, m, Mth.cos(a0) * r0, Mth.sin(a0) * r0, in, inA);
        }
    }

    private static void put(VertexConsumer out, Matrix4f m, float x, float y, int color, float alpha) {
        out.vertex(m, x, y, 0).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (Mth.clamp(alpha, 0f, 1f) * 255)).endVertex();
    }

    private static void thread(VertexConsumer out, Matrix4f m, float a0, float r0, float y0, float a1, float r1, float y1, float wide, float alpha) {
        float x0 = Mth.cos(a0) * r0, z0 = Mth.sin(a0) * r0, x1 = Mth.cos(a1) * r1, z1 = Mth.sin(a1) * r1;
        for (int side = 0; side < 2; side++) {
            float ox = side == 0 ? wide : 0, oz = side == 0 ? 0 : wide;
            float[][] p = {{x0 - ox, y0, z0 - oz, 0}, {x0 + ox, y0, z0 + oz, 0}, {x1 + ox, y1, z1 + oz, 1}, {x1 - ox, y1, z1 - oz, 1}};
            for (int turn = 0; turn < 2; turn++) {
                for (int i = 0; i < 4; i++) {
                    float[] v = p[turn == 0 ? i : 3 - i];
                    out.vertex(m, v[0], v[1], v[2]).color(0xCD, 0xBE, 0xFF, (int) (255 * alpha * v[3])).endVertex();
                }
            }
        }
    }

    // ---------------------------------------------------------------- it falls

    /** It leaves: the same mesh, paler and paler, with rings of light that fall away under it. */
    private static void rising(LittleMoon moon, PoseStack pose, MultiBufferSource buffers, float age, float time, Vec3 eye) {
        float t = Mth.clamp(age / LittleMoon.LEAVES, 0f, 1f), r = moon.radius(), shakes = Mth.clamp(1 - age / 18f, 0f, 1f);
        pose.pushPose();
        pose.translate(0.12f * shakes * Mth.sin(time * 5.3f), 0.1f * shakes * Mth.sin(time * 6.1f), 0.12f * shakes * Mth.cos(time * 4.7f));
        mesh(moon, pose, buffers, 34 * t * t, 0f);
        pose.popPose();
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        pose.pushPose(); // a light grows behind it
        pose.mulPose(entityFacing(eye));
        pose.translate(0, 0, -r * 1.02f);
        ring(glow, pose.last().pose(), r * 0.8f, r * (1.5f + 1.2f * t), 0xE9E0FF, 0.75f * t, 0x8A74F0, 0f);
        pose.popPose();
        for (int k = 0; k < 6; k++) {
            float f = Mth.frac(time * 0.024f + k / 6f), down = r * (0.9f + 5f * f), wide = r * (1f - 0.55f * f);
            pose.pushPose();
            pose.translate(0, -down, 0);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            float a = 0.6f * Mth.sin(f * Mth.PI) * Mth.clamp(age / 14f, 0f, 1f);
            ring(glow, pose.last().pose(), wide, wide * 1.06f, 0xFFFFFF, a, 0xB9A4FF, 0f);
            ring(glow, pose.last().pose(), wide * 0.86f, wide, 0xB9A4FF, 0f, 0xE9E0FF, a * 0.6f);
            pose.popPose();
        }
    }

    private static void mesh(LittleMoon moon, PoseStack pose, MultiBufferSource buffers, float turn, float tilt) {
        RinnePackets.Mass mass = MADE.get(moon.getId());
        if (mass == null) {
            return;
        }
        VertexBuffer mesh = MESHES.computeIfAbsent(moon.getId(), id -> build(moon, mass));
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch();
        }
        RenderType type = RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.mulPose(Axis.ZP.rotationDegrees(tilt));
        type.setupRenderState();
        float clear = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE); // the mesh is in its own space: fog would be measured from its middle
        mesh.bind();
        mesh.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
        VertexBuffer.unbind();
        RenderSystem.setShaderFogStart(clear);
        type.clearRenderState();
        pose.popPose();
    }

    private static void falling(LittleMoon moon, PoseStack pose, MultiBufferSource buffers, float age, float time) {
        float t = Mth.clamp(age / moon.falls(), 0f, 1f), r = moon.radius();
        mesh(moon, pose, buffers, 26 * t * t, 17 * t * t);
        // the air burns under it
        Vec3 way = moon.to().subtract(moon.middle(0f));
        Vec3 dir = way.lengthSqr() < 0.01 ? new Vec3(0, -1, 0) : way.normalize();
        float hot = Mth.clamp((t - 0.25f) / 0.5f, 0f, 1f);
        if (hot > 0f) {
            org.joml.Vector3f ahead = dir.toVector3f();
            Matrix4f m = pose.last().pose();
            float size = r * 2f;
            VertexConsumer colour = buffers.getBuffer(FallingStarRenderer.flameType(false));
            FallingStarRenderer.coat(colour, m, ahead, size, time, 0.60f, 2.6f, 0x3A1420, 0.55f * hot, 1f);
            FallingStarRenderer.coat(colour, m, ahead, size, time * 1.2f, 0.565f, 1.9f, 0xE0501A, 0.62f * hot, 0f);
            VertexConsumer fire = buffers.getBuffer(FallingStarRenderer.flameType(true));
            FallingStarRenderer.coat(fire, m, ahead, size, time * 1.3f, 0.545f, 1.5f, 0xFF7A24, 0.45f * hot, 2f);
            FallingStarRenderer.coat(fire, m, ahead, size, time * 1.7f, 0.525f, 0.9f, 0xFFC870, 0.40f * hot, 4f);
        }
    }

    /** Every face of its blocks that can be seen from outside, darker the deeper it lies. */
    private static VertexBuffer build(LittleMoon moon, RinnePackets.Mass mass) {
        Minecraft mc = Minecraft.getInstance();
        Map<BlockPos, BlockState> all = new HashMap<>();
        for (int i = 0; i < mass.where().size() && i < mass.what().size(); i++) {
            all.put(mass.where().get(i), mass.what().get(i));
        }
        BufferBuilder builder = new BufferBuilder(1 << 20);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        PoseStack stack = new PoseStack();
        RandomSource random = RandomSource.create();
        BlockPos middle = BlockPos.containing(moon.middle(0f));
        int light = LevelRenderer.getLightColor(mc.level, middle.above(Mth.ceil(moon.radius()) + 2));
        float r = moon.radius();
        for (Map.Entry<BlockPos, BlockState> one : all.entrySet()) {
            BlockPos pos = one.getKey();
            BlockState state = one.getValue();
            if (state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            BakedModel model = mc.getBlockRenderer().getBlockModel(state);
            stack.pushPose();
            stack.translate(pos.getX() - 0.5, pos.getY() - 0.5, pos.getZ() - 0.5);
            float deep = Mth.clamp((float) Math.sqrt(pos.distSqr(BlockPos.ZERO)) / r, 0f, 1f), shade = 0.45f + 0.55f * deep * deep;
            for (Direction side : new Direction[] {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
                if (side != null) {
                    BlockState next = all.get(pos.relative(side));
                    if (next != null && next.canOcclude()) {
                        continue;
                    }
                }
                random.setSeed(42);
                for (BakedQuad quad : model.getQuads(state, side, random)) {
                    float red = shade, green = shade, blue = shade;
                    if (quad.isTinted()) {
                        int tint = mc.getBlockColors().getColor(state, mc.level, middle, quad.getTintIndex());
                        red *= (tint >> 16 & 255) / 255f;
                        green *= (tint >> 8 & 255) / 255f;
                        blue *= (tint & 255) / 255f;
                    }
                    builder.putBulkData(stack.last(), quad, red, green, blue, light, OverlayTexture.NO_OVERLAY);
                }
            }
            stack.popPose();
        }
        VertexBuffer mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        mesh.upload(builder.end());
        VertexBuffer.unbind();
        return mesh;
    }
}
