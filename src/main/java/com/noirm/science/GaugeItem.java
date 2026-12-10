package com.noirm.science;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The chakra gauge (docs/WAVE_SCIENCE.md): a hand-held reader. Use it in the air to read yourself (every stat, its XP,
 * growth, boosts and cap), or on someone to read them (their stats, rough for the strong). A reading of a ninja also
 * records them for the simulator.
 */
public class GaugeItem extends Item {
    /** Ticks between readings. */
    public static final int COOLDOWN = 20;

    public GaugeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            ChakraGauge.use(sp, sp);
            player.getCooldowns().addCooldown(this, COOLDOWN);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!player.level().isClientSide() && player instanceof ServerPlayer sp) {
            ChakraGauge.use(sp, target);
            player.getCooldowns().addCooldown(this, COOLDOWN);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noirm.chakra_gauge.tip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noirm.chakra_gauge.tip2").withStyle(ChatFormatting.DARK_AQUA));
    }
}
