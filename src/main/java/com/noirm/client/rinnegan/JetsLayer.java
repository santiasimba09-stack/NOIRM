package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.BendyModel;
import com.noirm.rinnegan.RinnePath;
import com.noirm.vfx.Vfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The Warriors in the air ({@link com.noirm.rinnegan.RinneCentre}): plates round the shins, a bell of iron under each foot and one behind
 * each calf, and out of them two shells of fire: a white one that hardly moves and a red one that never holds its shape.
 */
public final class JetsLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation METAL = new ResourceLocation(Noirm.MOD_ID, "textures/entity/rinne/arm_metal.png");
    private static final int SIDES = 8;

    public JetsLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    /** How hard they burn, 0 to 1: the path says whether, the speed how much. */
    static float burn(LivingEntity body) {
        if (!CentreView.in(body) || CentreView.path(body) != RinnePath.ASURA) {
            return 0f;
        }
        double dx = body.getX() - body.xo, dy = body.getY() - body.yo, dz = body.getZ() - body.zo;
        return 0.16f + 0.84f * Mth.clamp((float) (Math.sqrt(dx * dx + dy * dy + dz * dz) - 0.18) / 0.55f, 0f, 1f);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T body, float limbSwing, float limbSwingAmount, float partial, float age, float netHeadYaw, float headPitch) {
        float burn = body.isInvisible() ? 0f : burn(body);
        if (burn <= 0f || !(getParentModel() instanceof BendyModel<?> model)) {
            return;
        }
        for (int side = 0; side < 2; side++) {
            stack.pushPose();
            (side == 0 ? model.rightLeg : model.leftLeg).translateAndRotate(stack);
            (side == 0 ? model.rightShin : model.leftShin).translateAndRotate(stack);
            stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
            VertexConsumer iron = buffers.getBuffer(RenderType.entityCutoutNoCull(METAL));
            box(iron, stack, light, -2.35f, 1.2f, -2.35f, 2.35f, 3.0f, 2.35f, 22, 16);
            box(iron, stack, light, -2.5f, 3.6f, -2.5f, 2.5f, 4.4f, 2.5f, 0, 32);
            bell(iron, stack, light, 0, 5.9f, 0, 1.7f, 2.6f, 1.6f);
            bell(iron, stack, light, 0, 1.6f, 3.1f, 0.9f, 1.5f, 2.2f);
            VertexConsumer fire = buffers.getBuffer(RenderType.lightning());
            float beat = 1f + 0.16f * Mth.sin((age + side * 2.3f) * 2.1f) + 0.09f * Mth.sin((age + side) * 5.3f);
            float far = (4f + 26f * burn * burn) * beat;
            flame(fire, stack, 0, 7.2f, 0, 2.2f, far, age + side * 7, 0xFF5A2A, 0.34f);
            flame(fire, stack, 0, 7.2f, 0, 1.5f, far * 0.66f, age * 1.4f + side * 3, 0xFFB45A, 0.5f);
            flame(fire, stack, 0, 7.2f, 0, 0.8f, far * 0.36f, 0, 0xFFF6E0, 0.95f);
            flame(fire, stack, 0, 3.7f, 3.1f, 1.2f, far * 0.42f, age + side * 5, 0xFF6A32, 0.34f);
            flame(fire, stack, 0, 3.7f, 3.1f, 0.6f, far * 0.22f, 0, 0xFFE9C0, 0.8f);
            stack.popPose();
        }
    }

    /** Called every tick for everybody in the Centre: the trail they leave in the air. */
    static void trail(Minecraft mc, LivingEntity body) {
        float burn = burn(body);
        if (burn < 0.35f || mc.level == null) {
            return;
        }
        Vec3 way = body.position().subtract(body.xo, body.yo, body.zo), at = body.position().add(0, 0.25, 0).subtract(way.normalize().scale(1.1));
        for (int i = 0; i < 2; i++) {
            Vec3 p = at.subtract(way.scale(mc.level.random.nextDouble())).add(mc.level.random.nextGaussian() * 0.12, mc.level.random.nextGaussian() * 0.12, mc.level.random.nextGaussian() * 0.12);
            mc.level.addParticle(Vfx.smoke(i == 0 ? 0x6E6662 : 0x4A4340, 0.35f + 0.3f * burn, 26), p.x, p.y, p.z, -way.x * 0.08, -way.y * 0.08, -way.z * 0.08);
        }
        mc.level.addParticle(Vfx.glow(0xFFC070, 0xFF4A20, 0.24f, 0f, 9), at.x, at.y, at.z, -way.x * 0.25, -way.y * 0.25, -way.z * 0.25);
    }

    private static void flame(VertexConsumer out, PoseStack stack, float x, float y, float z, float r, float length, float turn, int color, float alpha) {
        Matrix4f pose = stack.last().pose();
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255, steps = 4;
        for (int s = 0; s < steps; s++) {
            float t0 = s / (float) steps, t1 = (s + 1) / (float) steps;
            for (int i = 0; i < SIDES; i++) {
                for (int k = 0; k < 4; k++) {
                    float t = k == 0 || k == 3 ? t0 : t1, a = (i + (k >= 2 ? 1 : 0)) * Mth.TWO_PI / SIDES;
                    float wide = r * (1f + 0.5f * Mth.sin(t * Mth.PI * 0.9f)) * (1f - t * t) * (1f + (turn == 0 ? 0 : 0.18f * Mth.sin(turn * 1.7f + a * 3 + t * 6f)));
                    out.vertex(pose, x + Mth.cos(a) * wide, y + t * length, z + Mth.sin(a) * wide).color(red, green, blue, (int) (255 * alpha * (1f - t) * (1f - t * 0.4f))).endVertex();
                }
            }
        }
    }

    private static void bell(VertexConsumer out, PoseStack stack, int light, float x, float y, float z, float r0, float r1, float h) {
        for (int i = 0; i < SIDES; i++) {
            float a = i * Mth.TWO_PI / SIDES, b = (i + 1) * Mth.TWO_PI / SIDES, m = (a + b) / 2;
            quad(out, stack, light, new float[]{x + Mth.cos(a) * r0, y, z + Mth.sin(a) * r0, x + Mth.cos(b) * r0, y, z + Mth.sin(b) * r0,
                    x + Mth.cos(b) * r1, y + h, z + Mth.sin(b) * r1, x + Mth.cos(a) * r1, y + h, z + Mth.sin(a) * r1}, 32 + i, 16, 3, 8, Mth.cos(m), -0.2f, Mth.sin(m), 1f);
        }
    }

    private static void box(VertexConsumer o, PoseStack s, int light, float x0, float y0, float z0, float x1, float y1, float z1, int u, int v) {
        float h = Math.min(8, (y1 - y0) * 2), w = 10;
        quad(o, s, light, new float[]{x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0}, u, v, w, h, 0, 0, -1, 1f);
        quad(o, s, light, new float[]{x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1}, u, v, w, h, 0, 0, 1, 0.9f);
        quad(o, s, light, new float[]{x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1}, u, v, w, h, -1, 0, 0, 0.92f);
        quad(o, s, light, new float[]{x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0}, u, v, w, h, 1, 0, 0, 0.92f);
        quad(o, s, light, new float[]{x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0}, u, v, w, w, 0, -1, 0, 1f);
        quad(o, s, light, new float[]{x0, y1, z1, x0, y1, z0, x1, y1, z0, x1, y1, z1}, u, v, w, w, 0, 1, 0, 0.8f);
    }

    private static void quad(VertexConsumer out, PoseStack stack, int light, float[] p, float u, float v, float w, float h, float nx, float ny, float nz, float shade) {
        Matrix4f pose = stack.last().pose();
        Matrix3f normal = stack.last().normal();
        for (int i = 0; i < 4; i++) {
            float tu = (u + (i == 1 || i == 2 ? w : 0)) / 64f, tv = (v + (i >= 2 ? h : 0)) / 64f;
            out.vertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).color(shade, shade, shade, 1f).uv(tu, tv).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, nx, ny, nz).endVertex();
        }
    }
}
