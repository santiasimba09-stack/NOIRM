package com.senrigan.mixin;

import com.senrigan.client.sky.SkyClient;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link SkyClient} when the game asks about rain to draw or play it, not to darken the sky. */
@Mixin(LevelRenderer.class)
public class LevelRendererRainMixin {
    @Inject(method = {"renderSnowAndRain", "m_109703_", "tickRain", "m_109693_"}, at = @At("HEAD"), remap = false, require = 2)
    private void senrigan$wet(CallbackInfo info) {
        SkyClient.wet = true;
    }

    @Inject(method = {"renderSnowAndRain", "m_109703_", "tickRain", "m_109693_"}, at = @At("RETURN"), remap = false, require = 2)
    private void senrigan$dry(CallbackInfo info) {
        SkyClient.wet = false;
    }
}
