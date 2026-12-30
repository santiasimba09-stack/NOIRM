package com.senrigan.mixin;

import com.senrigan.life.Seasons;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In winter it snows where it otherwise rains ({@link Seasons}; off by itself). */
@Mixin(Biome.class)
public abstract class BiomeSnowMixin {
    @Inject(method = {"warmEnoughToRain(Lnet/minecraft/core/BlockPos;)Z", "m_198906_(Lnet/minecraft/core/BlockPos;)Z"}, at = @At("RETURN"), cancellable = true, remap = false)
    private void senrigan$winter(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
        if (info.getReturnValueZ() && Seasons.snows(((Biome) (Object) this).getBaseTemperature())) {
            info.setReturnValue(false);
        }
    }
}
