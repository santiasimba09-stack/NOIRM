package com.senrigan.mixin;

import com.senrigan.client.sky.SkyClient;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** This player's own sky: the new land's storms and showers count as rain for whatever draws or plays it (client only). */
@Mixin(Level.class)
public class LevelRainMixin {
    @Inject(method = {"getRainLevel", "m_46722_"}, at = @At("RETURN"), cancellable = true, remap = false, require = 1)
    private void senrigan$rain(float partial, CallbackInfoReturnable<Float> back) {
        if (((Level) (Object) this).isClientSide) {
            back.setReturnValue(SkyClient.rain(back.getReturnValue(), partial));
        }
    }
}
