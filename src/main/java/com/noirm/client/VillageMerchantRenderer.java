package com.noirm.client;

import com.noirm.entity.NinjaLook;
import com.noirm.entity.VillageMerchant;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a village merchant with the player model and a villager's look built by
 * {@link NinjaSkins}, with its 3D hair ({@link HairLayer}) and living face ({@link SharinganEyesLayer}). Each merchant
 * always has the same look, picked from their UUID.
 */
public class VillageMerchantRenderer extends HumanoidMobRenderer<VillageMerchant, PlayerModel<VillageMerchant>> {
    public VillageMerchantRenderer(EntityRendererProvider.Context context) {
        super(context, new Copying(context.bakeLayer(ModelLayers.PLAYER)), 0.5f);
        addLayer(new GoreMarksLayer<>(this)); // bruises, dirt, soot and cuts
        addLayer(new SharinganEyesLayer<>(this));
        addLayer(new com.noirm.client.wear.SkinLayer<>(this, true)); // their clothes (docs/WAVE_WARDROBE.md)
        addLayer(new com.noirm.client.wear.WearLayer<>(this));
        addLayer(new DrapeLayer<>(this));
        addLayer(new HairLayer<>(this));
        addLayer(new com.noirm.client.eyes.HyugaLayer<>(this)); // chakra lines for an open Byakugan
    }

    @Override
    public void render(VillageMerchant merchant, float yaw, float part, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource out, int light) {
        model.crouching = merchant.isCrouching(); // a bow (wear/Uniforms)
        com.noirm.client.speed.Mould.render(this, merchant, part, pose, out, light, to -> super.render(merchant, yaw, part, pose, to, light));
    }

    /** A child doing the push-ups they see you do, nearly right. */
    @Override
    protected void setupRotations(VillageMerchant who, com.mojang.blaze3d.vertex.PoseStack pose, float age, float yaw, float part) {
        super.setupRotations(who, pose, age, yaw, part);
        var gym = com.noirm.client.workout.GymView.of(who);
        if (gym != null) {
            float in = gym.weight(part), down = 0.5f - 0.5f * net.minecraft.util.Mth.cos(gym.phase(part) * net.minecraft.util.Mth.TWO_PI);
            if (lies(gym)) {
                pose.translate(0, 0.12f * in, 0.55f * in);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-(68f + 14f * down) * in));
            } else {
                pose.translate(0, -0.13f * down * in, 0);
            }
        }
    }

    private static boolean lies(com.noirm.client.workout.GymView.Shown gym) {
        return gym.exercise.id().startsWith("pushup") || gym.exercise.id().equals("plank");
    }

    private static final class Copying extends PlayerModel<VillageMerchant> {
        private Copying(net.minecraft.client.model.geom.ModelPart root) {
            super(root, false);
        }

        @Override
        public void setupAnim(VillageMerchant who, float swing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(who, swing, amount, age, yaw, pitch);
            var gym = com.noirm.client.workout.GymView.of(who);
            if (gym == null) {
                return;
            }
            float part = age - who.tickCount, in = gym.weight(part), down = 0.5f - 0.5f * net.minecraft.util.Mth.cos(gym.phase(part) * net.minecraft.util.Mth.TWO_PI);
            if (lies(gym)) {
                set(rightArm, -1.3f - 0.35f * down, 0f, 0.12f + 0.5f * down, in);
                set(leftArm, -1.3f - 0.35f * down, 0f, -0.12f - 0.5f * down, in);
                set(rightLeg, 0f, 0f, 0.05f, in);
                set(leftLeg, 0f, 0f, -0.05f, in);
                set(head, -0.7f, 0f, 0f, in);
            } else { // whatever it is, they bob and swing their arms
                set(rightArm, -1.5f * down, 0f, 0.1f, in);
                set(leftArm, -1.5f * down, 0f, -0.1f, in);
                set(rightLeg, -0.5f * down, 0.2f, 0.1f * down, in);
                set(leftLeg, -0.5f * down, -0.2f, -0.1f * down, in);
            }
            hat.copyFrom(head);
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
            rightPants.copyFrom(rightLeg);
            leftPants.copyFrom(leftLeg);
        }

        private static void set(net.minecraft.client.model.geom.ModelPart one, float x, float y, float z, float in) {
            one.xRot = net.minecraft.util.Mth.lerp(in, one.xRot, x);
            one.yRot = net.minecraft.util.Mth.lerp(in, one.yRot, y);
            one.zRot = net.minecraft.util.Mth.lerp(in, one.zRot, z);
        }
    }

    /** The merchant's look key (the same for the same merchant, every time). */
    static String lookKey(VillageMerchant merchant) {
        return NinjaLook.key("villager", merchant.getUUID().getLeastSignificantBits() & 0xFFFF_FFFF_FFFFL);
    }

    @Override
    public ResourceLocation getTextureLocation(VillageMerchant merchant) {
        return NinjaSkins.texture(lookKey(merchant));
    }
}
