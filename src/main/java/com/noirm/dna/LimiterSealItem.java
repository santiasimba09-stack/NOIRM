package com.noirm.dna;

import com.noirm.player.ShinobiCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A limiter seal for Hashirama cells. Only a sealer can write it onto a body: Uzumaki blood or real sealing skill
 * ({@link HashiramaCells#canSeal}). Use it on yourself, on another player, or hand it to an Uzumaki crew mate
 * (use it on them) to have them seal you ({@link DnaEvents}).
 */
public class LimiterSealItem extends Item {
    public LimiterSealItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        if (!HashiramaCells.canSeal(player)) {
            player.displayClientMessage(Component.translatable("message.noirm.dna.not_sealer"), false);
            return InteractionResultHolder.fail(stack);
        }
        boolean sealed = ShinobiCapability.get(player).map(d -> HashiramaCells.applyLimiter(player, d)).orElse(false);
        if (!sealed) {
            player.displayClientMessage(Component.translatable("message.noirm.dna.no_cells"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noirm.limiter_seal.how").withStyle(ChatFormatting.GRAY));
    }
}
