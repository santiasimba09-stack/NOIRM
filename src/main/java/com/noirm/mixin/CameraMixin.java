package com.noirm.mixin;

import com.noirm.client.eyes.ClientSusanoo;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Third person steps back while a Susanoo stands round the player, or its ribs would fill the screen,
 * and while they ride one of the wheel's beasts. Walls still stop
 * the camera: this only changes how far it may go. (Both method names are listed: development and real game.)
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @ModifyVariable(method = {"getMaxZoom(D)D", "m_90566_(D)D"}, at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false)
    private double noirm$stepBack(double distance) {
        return distance + ClientSusanoo.stepBack() + com.noirm.client.rinnegan.ClientRinne.stepBack() + com.noirm.client.wear.HeldCamera.back() + com.noirm.client.chakra.ChargeClient.stepBack();
    }

    /** The step back itself (the only long move back there is): beside a big weapon, it goes a little up and to the free side too. */
    @ModifyVariable(method = {"move(DDD)V", "m_90568_(DDD)V"}, at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false, require = 0)
    private double noirm$above(double up, double ahead, double was, double left) {
        return ahead < -1 ? up + com.noirm.client.wear.HeldCamera.up((Camera) (Object) this, -ahead) : up;
    }

    @ModifyVariable(method = {"move(DDD)V", "m_90568_(DDD)V"}, at = @At("HEAD"), argsOnly = true, ordinal = 2, remap = false, require = 0)
    private double noirm$aside(double left, double ahead, double up, double was) {
        return ahead < -1 ? left + com.noirm.client.wear.HeldCamera.side((Camera) (Object) this, -ahead) : left;
    }

    /** A giant that steps onto a wall lifts its user's eyes in a stride, not in a jerk. */
    @ModifyVariable(method = {"setPosition(DDD)V", "m_90584_(DDD)V"}, at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false, require = 0)
    private double noirm$stride(double y) {
        return y + ClientSusanoo.cameraStep();
    }
}
