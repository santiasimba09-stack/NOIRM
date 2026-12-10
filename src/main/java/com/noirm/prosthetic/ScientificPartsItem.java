package com.noirm.prosthetic;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Scientific parts: use them to patch up your prosthetic arms ({@link Prosthetics#REPAIR_PER_PART} each). */
public class ScientificPartsItem extends Item {
    public ScientificPartsItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.pass(stack);
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !Prosthetics.worn(data)) {
            player.displayClientMessage(Component.translatable("message.noirm.prosthetic.nothing_to_repair"), true);
            return InteractionResultHolder.pass(stack);
        }
        Prosthetics.repair(player, data, Prosthetics.REPAIR_PER_PART);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        player.displayClientMessage(Component.translatable("message.noirm.prosthetic.repaired"), true);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noirm.scientific_parts.tip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
