package com.noirm.client.ink;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.vfx.ink.InkKind;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** A second skin out of a jutsu ({@link InkKind#COAT}): plates spreading over the head, arms and legs, the Earth Spear's dark stone. */
public class BodyCoat<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final int STEPS = 5;
    private static final RenderType[] PLATES = new RenderType[STEPS];

    static {
        for (int i = 0; i < STEPS; i++) {
            PLATES[i] = RenderType.entityCutoutNoCull(Noirm.id("textures/vfx/coat_" + (i + 1) + ".png"));
        }
    }

    public BodyCoat(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
                       float headPitch) {
        InkWorld.Fx fx = entity.isInvisible() ? null : InkWorld.on(entity.getId(), InkKind.COAT);
        if (fx == null) {
            return;
        }
        float age = InkWorld.clock + partialTick - fx.start, end = Math.max(0, InkWorld.clock + partialTick - fx.until);
        int step = Mth.ceil(Math.min(age / 9f, 1 - end / 10f) * STEPS);
        if (step <= 0) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(PLATES[Math.min(STEPS, step) - 1]);
        int c = fx.tones.core(), overlay = LivingEntityRenderer.getOverlayCoords(entity, 0);
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        M model = getParentModel();
        model.head.render(pose, out, light, overlay, r, g, b, 1);
        model.rightArm.render(pose, out, light, overlay, r, g, b, 1);
        model.leftArm.render(pose, out, light, overlay, r, g, b, 1);
        model.rightLeg.render(pose, out, light, overlay, r, g, b, 1);
        model.leftLeg.render(pose, out, light, overlay, r, g, b, 1);
    }
}
