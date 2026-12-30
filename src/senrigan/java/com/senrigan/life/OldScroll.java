package com.senrigan.life;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** A scroll out of an old chest: it tells of a wonder you haven't seen, and falls apart. */
public final class OldScroll extends Item {
    public OldScroll() {
        super(new Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 1, .8f);
        if (player instanceof ServerPlayer p) {
            MutableComponent line = Finds.rumour(p);
            if (line == null) {
                p.displayClientMessage(Component.translatable("senrigan.scroll.nothing").withStyle(ChatFormatting.GRAY), true);
                return InteractionResultHolder.pass(stack);
            }
            p.sendSystemMessage(Component.translatable("senrigan.scroll.reads", line.withStyle(ChatFormatting.ITALIC)).withStyle(ChatFormatting.GOLD));
            if (!p.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.senrigan.old_scroll.tip").withStyle(ChatFormatting.GRAY));
    }
}
