package com.noirm.client.wear;

import com.noirm.weapon.GunItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** A loaded gun is aimed along the look. */
public final class GunAim implements IClientItemExtensions {
    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity one, InteractionHand hand, ItemStack stack) {
        return GunItem.loaded(stack) && !one.isUsingItem() ? HumanoidModel.ArmPose.CROSSBOW_HOLD : null;
    }
}
