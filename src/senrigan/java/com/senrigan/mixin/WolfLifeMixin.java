package com.senrigan.mixin;

import com.senrigan.client.wild.FarmLife;
import net.minecraft.client.model.WolfModel;
import net.minecraft.world.entity.animal.Wolf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands a wolf's pose to {@link FarmLife} once vanilla has made it. */
@Mixin(WolfModel.class)
public class WolfLifeMixin {
    @Inject(method = {"setupAnim(Lnet/minecraft/world/entity/animal/Wolf;FFFFF)V", "m_6973_(Lnet/minecraft/world/entity/animal/Wolf;FFFFF)V"}, at = @At("TAIL"), remap = false, require = 0)
    private void senrigan$life(Wolf entity, float swing, float walk, float ticks, float yaw, float pitch, CallbackInfo info) {
        FarmLife.wolf((WolfModel<?>) (Object) this, entity, walk, ticks);
    }
}
