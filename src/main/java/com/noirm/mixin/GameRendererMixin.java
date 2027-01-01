package com.noirm.mixin;

import com.noirm.client.eyes.WhiteSightView;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Your own arms are drawn after the world, so the Byakugan's dark view has to darken them by itself or they'd stay in broad
 * daylight. (Both method names are listed: development and real game.)
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = {"renderItemInHand", "m_109120_"}, at = @At("HEAD"), remap = false, require = 0)
    private void noirm$armsInTheDark(CallbackInfo ci) {
        WhiteSightView.arms(true);
    }

    @Inject(method = {"renderItemInHand", "m_109120_"}, at = @At("RETURN"), remap = false, require = 0)
    private void noirm$armsDone(CallbackInfo ci) {
        WhiteSightView.arms(false);
        com.noirm.client.ink.InkBlades.hands();
    }
}
