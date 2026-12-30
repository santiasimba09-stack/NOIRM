package com.senrigan.mixin;

import com.senrigan.client.wild.FarmLife;
import net.minecraft.client.model.ChickenModel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands a chicken's pose to {@link FarmLife} once vanilla has made it. */
@Mixin(ChickenModel.class)
public class ChickenLifeMixin {
    @Inject(method = {"setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", "m_6973_(Lnet/minecraft/world/entity/Entity;FFFFF)V"}, at = @At("TAIL"), remap = false, require = 0)
    private void senrigan$life(Entity entity, float swing, float walk, float ticks, float yaw, float pitch, CallbackInfo info) {
        FarmLife.chicken((ChickenModel<?>) (Object) this, entity, walk, ticks);
    }
}
