package com.senrigan.mixin;

import com.senrigan.client.life.SeasonColours;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Grass and leaves in the colours of the season. */
@Mixin(Biome.class)
public abstract class BiomeColourMixin {
    @Inject(method = {"getGrassColor(DD)I", "m_47464_(DD)I"}, at = @At("RETURN"), cancellable = true, remap = false)
    private void senrigan$grass(double x, double z, CallbackInfoReturnable<Integer> info) {
        info.setReturnValue(SeasonColours.grass(info.getReturnValueI(), ((Biome) (Object) this).getBaseTemperature()));
    }

    @Inject(method = {"getFoliageColor()I", "m_47542_()I"}, at = @At("RETURN"), cancellable = true, remap = false)
    private void senrigan$leaves(CallbackInfoReturnable<Integer> info) {
        info.setReturnValue(SeasonColours.leaves(info.getReturnValueI(), ((Biome) (Object) this).getBaseTemperature()));
    }
}
