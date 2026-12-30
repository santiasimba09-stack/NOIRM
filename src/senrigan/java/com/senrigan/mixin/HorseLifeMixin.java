package com.senrigan.mixin;

import com.senrigan.client.wild.FarmLife;
import net.minecraft.client.model.HorseModel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands a horse's pose to {@link FarmLife} once vanilla has made it. */
@Mixin(HorseModel.class)
public class HorseLifeMixin {
    @Inject(method = {"setupAnim(Lnet/minecraft/world/entity/animal/horse/AbstractHorse;FFFFF)V", "m_6973_(Lnet/minecraft/world/entity/animal/horse/AbstractHorse;FFFFF)V"}, at = @At("TAIL"), remap = false, require = 0)
    private void senrigan$life(AbstractHorse entity, float swing, float walk, float ticks, float yaw, float pitch, CallbackInfo info) {
        FarmLife.horse((HorseModel<?>) (Object) this, entity, walk, ticks);
    }
}
