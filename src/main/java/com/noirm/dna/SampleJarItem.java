package com.noirm.dna;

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

/** A sealed jar: use it with an open sample in the other hand and the sample stops spoiling. */
public class SampleJarItem extends Item {
    public SampleJarItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack jar = player.getItemInHand(hand);
        ItemStack sample = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!Samples.isSample(sample) || Samples.sealed(sample)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.noirm.dna.jar_how"), true);
            }
            return InteractionResultHolder.fail(jar);
        }
        if (!level.isClientSide()) {
            if (Samples.spoiled(sample, level.getGameTime())) {
                player.displayClientMessage(Component.translatable("message.noirm.dna.spoiled"), true);
                return InteractionResultHolder.fail(jar);
            }
            Samples.seal(sample, level.getGameTime());
            if (!player.getAbilities().instabuild) {
                jar.shrink(1);
            }
            player.displayClientMessage(Component.translatable("message.noirm.dna.sealed"), true);
        }
        return InteractionResultHolder.sidedSuccess(jar, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noirm.sample_jar.how").withStyle(ChatFormatting.GRAY));
    }
}
