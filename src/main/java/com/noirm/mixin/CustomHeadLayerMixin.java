package com.noirm.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.wear.Wearables;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A cap or a straw hat is drawn by {@code client/wear}: without this its icon floats over the head as well, as a pumpkin would sit there. */
@Mixin(CustomHeadLayer.class)
public abstract class CustomHeadLayerMixin {
    @Inject(method = {"render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            "m_6494_(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V"},
            at = @At("HEAD"), cancellable = true, remap = false)
    private void noirm$ours(PoseStack stack, MultiBufferSource buffers, int light, LivingEntity entity, float walk, float speed, float part, float age, float yaw, float pitch, CallbackInfo info) {
        if (Wearables.look(entity.getItemBySlot(EquipmentSlot.HEAD)) != null || Wearables.hidden(entity, EquipmentSlot.HEAD)) {
            info.cancel();
        }
    }
}
