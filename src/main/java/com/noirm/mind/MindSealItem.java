package com.noirm.mind;

import com.noirm.science.InnerWorlds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** A mind seal scroll (docs/WAVE_SCIENCE.md, S2): Taiko's seal on paper. Use it to open your mind at once (one use). */
public class MindSealItem extends Item {
    public MindSealItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, net.minecraft.world.entity.player.Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        if (!(player instanceof ServerPlayer sp) || InnerWorlds.inner(level) || Mindscape.inSession(player)) {
            return InteractionResultHolder.fail(stack);
        }
        if (Mindscape.enter(sp, null) == Mindscape.Result.OK) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            return InteractionResultHolder.consume(stack);
        }
        player.displayClientMessage(Component.translatable("mind.noirm.scroll_fails").withStyle(ChatFormatting.GRAY), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.noirm.mind_seal_scroll.desc").withStyle(ChatFormatting.GRAY));
    }
}
