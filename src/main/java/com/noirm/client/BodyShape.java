package com.noirm.client;

import com.noirm.creator.PlayerLook;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * The two body sliders of the creator ({@link PlayerLook.Dial#WIDTH}, {@link PlayerLook.Dial#MUSCLE}) on Steve's plain boxes: the torso
 * narrower or wider, the arms and legs thinner or thicker, set apart to match (how strong a body is painted: {@code LookLayers}).
 * Armor still fits, it's drawn inflated around the same parts. Called once per model pose, after the animation.
 */
public final class BodyShape {
    private BodyShape() {}

    public static void apply(HumanoidModel<?> model, LivingEntity entity) {
        int width = 0;
        int muscle = 0;
        if (entity instanceof Player player) {
            PlayerLook look = PlayerSkins.lookFor(player);
            if (look != null) {
                width = look.dial(PlayerLook.Dial.WIDTH);
                muscle = look.dial(PlayerLook.Dial.MUSCLE);
            }
        }
        float torso = 1f + 0.020f * width + 0.010f * Math.max(0, muscle);
        float depth = 1f + 0.022f * width + 0.006f * Math.max(0, muscle);
        float arm = 1f + 0.014f * width + 0.024f * muscle;
        float leg = 1f + 0.013f * width + 0.008f * muscle;
        // the model is shared by everyone drawn with it: always set the scales, even back to 1
        model.body.xScale = torso;
        model.body.zScale = depth;
        model.rightArm.xScale = arm;
        model.rightArm.zScale = arm;
        model.leftArm.xScale = arm;
        model.leftArm.zScale = arm;
        model.rightLeg.xScale = leg;
        model.rightLeg.zScale = leg;
        model.leftLeg.xScale = leg;
        model.leftLeg.zScale = leg;
        if (width != 0 || muscle != 0) {
            float out = (torso - 1f) * 4f + (arm - 1f) * 2f; // the shoulders move with the torso's edge
            model.rightArm.x -= out;
            model.leftArm.x += out;
        }
    }
}
