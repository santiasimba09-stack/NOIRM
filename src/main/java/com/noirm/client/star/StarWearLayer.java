package com.noirm.client.star;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.gear.GearItem;
import com.noirm.gear.GearPerk;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Whoever wears all four pieces of the star armour has seven splinters of the star going round them, slowly, a hand's breadth behind the shoulders.
 */
public class StarWearLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    private static final RenderType STONE = RenderType.entityCutoutNoCull(Noirm.id("textures/block/star_heart.png")), CRACKS = RenderType.eyes(Noirm.id("textures/block/star_heart_glow.png"));
    private static final int SPLINTERS = 7;

    public StarWearLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T body, float swing, float amount, float partial, float age, float yaw, float pitch) {
        if (body.isInvisible()) {
            return;
        }
        int worn = 0;
        for (EquipmentSlot slot : SLOTS) {
            if (!(body.getItemBySlot(slot).getItem() instanceof GearItem gear) || gear.perk() != GearPerk.STAR || gear.getEquipmentSlot() != slot) {
                continue;
            }
            worn++;
        }
        if (worn == 4) {
            splinters(pose, buffers, light, body, partial, age);
        }
    }

    private void splinters(PoseStack pose, MultiBufferSource buffers, int light, T body, float partial, float age) {
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        float fall = Mth.clamp((float) -body.getDeltaMovement().y - 0.3f, 0f, 1.4f), slow = age * 0.018f;
        pose.translate(0, 0.30 - 0.5 * fall, 0.34);
        pose.mulPose(Axis.XP.rotationDegrees(-12));
        for (int i = 0; i < SPLINTERS; i++) {
            float a = slow + i * Mth.TWO_PI / SPLINTERS, r = 0.62f + 0.05f * Mth.sin(age * 0.05f + i * 1.9f), long_ = 0.115f + 0.035f * Mth.sin(i * 2.4f);
            pose.pushPose();
            pose.translate(Mth.cos(a) * r, Mth.sin(a) * r, 0.03f * Mth.sin(age * 0.04f + i * 2.3f));
            pose.mulPose(Axis.ZP.rotation(a - Mth.HALF_PI)); // each points away from the middle
            pose.mulPose(Axis.YP.rotation(age * 0.03f + i));
            splinter(pose, buffers.getBuffer(STONE), 0.052f, long_ * 1.7f, i, light, 1f);
            splinter(pose, buffers.getBuffer(CRACKS), 0.0535f, long_ * 1.72f, i, LightTexture.FULL_BRIGHT, 0.7f + 0.25f * Mth.sin(age * 0.09f + i));
            pose.popPose();
        }
        pose.popPose();
    }

    /** A long eight-sided lump, sharper outward. */
    private static void splinter(PoseStack pose, VertexConsumer out, float wide, float tall, int which, int light, float bright) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float u = (which % 4) * 0.25f, v = (which % 3) * 0.3f;
        for (int s = 0; s < 4; s++) {
            float a = s * Mth.HALF_PI, b = a + Mth.HALF_PI, mid = (a + b) / 2;
            float ax = Mth.cos(a) * wide, az = Mth.sin(a) * wide, bx = Mth.cos(b) * wide, bz = Mth.sin(b) * wide;
            for (int end = -1; end <= 1; end += 2) {
                float tip = end > 0 ? tall : -tall * 0.55f, nx = Mth.cos(mid) * 0.9f, nz = Mth.sin(mid) * 0.9f, ny = end * 0.4f;
                point(out, m, n, ax, 0, az, u, v + 0.16f, nx, ny, nz, light, bright);
                point(out, m, n, bx, 0, bz, u + 0.16f, v + 0.16f, nx, ny, nz, light, bright);
                point(out, m, n, 0, tip, 0, u + 0.08f, v, nx, ny, nz, light, bright);
                point(out, m, n, 0, tip, 0, u + 0.08f, v, nx, ny, nz, light, bright);
            }
        }
    }

    private static void point(VertexConsumer out, Matrix4f m, Matrix3f n, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, float bright) {
        out.vertex(m, x, y, z).color(bright, bright, bright, 1f).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
}
