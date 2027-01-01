package com.noirm.mixin;

import com.noirm.client.ink.InkWorld;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whoever the Particle Style takes apart goes white all over first (docs/WAVE_CHAKRA_LOOKS.md). */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = {"getWhiteOverlayProgress(Lnet/minecraft/world/entity/LivingEntity;F)F", "m_6931_(Lnet/minecraft/world/entity/LivingEntity;F)F"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void noirm$blank(LivingEntity body, float partial, CallbackInfoReturnable<Float> info) {
        float white = InkWorld.blank(body, partial);
        if (white > 0) {
            info.setReturnValue(white);
        }
    }
}
