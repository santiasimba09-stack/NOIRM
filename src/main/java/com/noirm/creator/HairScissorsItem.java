package com.noirm.creator;

import com.noirm.player.ShinobiCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Scissors and a mirror in one: right-click to cut and dress your own hair ({@link HairGrowth}). */
public final class HairScissorsItem extends Item {
    HairScissorsItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            ShinobiCapability.get(server).ifPresent(data -> {
                if (!data.creator().hasLook()) {
                    server.displayClientMessage(Component.translatable("message.noirm.creator.no_look_hint"), true);
                } else {
                    CharacterCreator.openHair(server, data);
                }
            });
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    /** The hair is cut: a little wear on the blades. */
    static void used(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof HairScissorsItem) {
                stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                return;
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.noirm.hair_scissors.use").withStyle(ChatFormatting.GRAY));
    }
}
