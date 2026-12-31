package com.noirm.client.workout;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.client.BendyModel;
import com.noirm.workout.Lift;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The weight somebody trains with: between their hands, in one of them, across the shoulders, or on its shaft. */
public class LoadLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    public LoadLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T entity, float swing, float amount, float partial, float age, float yaw, float pitch) {
        GymView.Shown s = GymView.of(entity);
        if (s == null || s.lift.isEmpty() || s.leaving() || entity.isInvisible() || !(getParentModel() instanceof BendyModel<?>)) {
            return;
        }
        Lift lift = Lift.get(s.lift);
        if (lift == null) {
            return;
        }
        float size = lift.size(s.kilos);
        Vector3f right = palm(stack, HumanoidArm.RIGHT), left = palm(stack, HumanoidArm.LEFT); // in the model's space: blocks, y down
        stack.pushPose();
        switch (s.exercise.load()) {
            case TWO -> {
                Vector3f mid = new Vector3f(right).add(left).mul(0.5f), along = new Vector3f(left).sub(right).normalize();
                clear(mid, lift, size);
                stack.translate(mid.x, mid.y, mid.z);
                stack.mulPose(new Quaternionf().rotationTo(1, 0, 0, along.x, along.y, along.z));
            }
            case ONE -> stack.translate(right.x, right.y, right.z);
            case BACK -> {
                getParentModel().body.translateAndRotate(stack);
                stack.translate(0, 0.02f, (2.2f + Math.min(lift.front(), lift.down()) * size) / 16f);
            }
            case SHAFT -> {
                Vector3f mid = new Vector3f(right).add(left).mul(0.5f);
                Vector3f from = new Vector3f(0, 0.05f, 0); // out from between the shoulders, through the hands
                PoseStack chest = new PoseStack();
                getParentModel().body.translateAndRotate(chest);
                chest.last().pose().transformPosition(from);
                Vector3f out = new Vector3f(mid).sub(from).normalize();
                stack.translate(mid.x, mid.y, mid.z);
                stack.mulPose(new Quaternionf().rotationTo(0, -1, 0, out.x, out.y, out.z));
            }
            case NONE -> {
                stack.popPose();
                return;
            }
        }
        stack.mulPose(Axis.XP.rotationDegrees(180f)); // models stand with y up
        stack.scale(1f / 0.9375f, 1f / 0.9375f, 1f / 0.9375f);
        LiftModels.draw(stack, buffers, light, lift, size, s.kilos);
        stack.popPose();
    }

    /** Nothing goes through the one who lifts it: wide things lie on the palms, before the chest they stay off it, and over the head they rest above it. */
    private void clear(Vector3f mid, Lift lift, float size) {
        float down = lift.down() * size / 16f, front = lift.front() * size / 16f;
        if (lift.wide() * size > 12f && lift.wide() < 20f) {
            mid.y -= down - 1f / 16f;
        }
        PoseStack at = new PoseStack();
        getParentModel().head.translateAndRotate(at);
        Vector3f neck = at.last().pose().transformPosition(new Vector3f());
        Vector3f crown = at.last().pose().transformPosition(new Vector3f(0, -8.8f / 16f, 0));
        float above = Mth.clamp((neck.y - mid.y) * 16f / 5f, 0f, 1f);
        float over = above * Mth.clamp(1f - (Math.abs(mid.z - crown.z) * 16f - 3f - lift.front() * size) / 3f, 0f, 1f);
        mid.y = Math.min(mid.y, Mth.lerp(over, mid.y, crown.y - down));
        if (above < 1f) {
            PoseStack chest = new PoseStack();
            getParentModel().body.translateAndRotate(chest);
            Matrix4f in = new Matrix4f(chest.last().pose()).invert();
            Vector3f own = in.transformPosition(new Vector3f(mid));
            if (own.y + down > 0f && own.y - down < 12f / 16f && own.z < 0f) {
                own.z = Math.min(own.z, Mth.lerp(above, -1.9f / 16f - front, own.z));
                mid.set(chest.last().pose().transformPosition(own));
            }
        }
    }

    /** The middle of a palm in the model's own space. */
    private Vector3f palm(PoseStack stack, HumanoidArm side) {
        PoseStack own = new PoseStack();
        getParentModel().translateToHand(side, own);
        Matrix4f m = own.last().pose();
        return m.transformPosition(new Vector3f((side == HumanoidArm.RIGHT ? -1f : 1f) / 16f, 9.2f / 16f, 0f));
    }
}
