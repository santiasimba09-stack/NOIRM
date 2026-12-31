package com.noirm.client.workout;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.workout.Lift;
import com.noirm.workout.LiftEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A weight standing on the ground, or flying; in somebody's hands {@link LoadLayer} draws it. */
public final class LiftRenderer extends EntityRenderer<LiftEntity> {
    public LiftRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.5f;
    }

    @Override
    public void render(LiftEntity e, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        if (e.holder() >= 0) {
            return;
        }
        Lift lift = e.lift();
        float size = lift.size(e.kilos());
        shadowRadius = Math.min(3f, e.getBbWidth() * 0.55f);
        stack.pushPose();
        stack.translate(0, lift.down() * size / 16f, 0);
        stack.mulPose(Axis.YP.rotationDegrees(180f - Mth.rotLerp(partial, e.yRotO, e.getYRot())));
        if (!e.onGround()) { // it turns over in the air
            stack.mulPose(Axis.XP.rotationDegrees((float) (-Math.min(1.0, e.getDeltaMovement().length()) * 22.0 * (e.tickCount % 720 + partial))));
        }
        LiftModels.draw(stack, buffers, light, lift, size, e.kilos());
        stack.popPose();
        super.render(e, yaw, partial, stack, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(LiftEntity entity) {
        return Noirm.id("textures/entity/none.png");
    }
}
