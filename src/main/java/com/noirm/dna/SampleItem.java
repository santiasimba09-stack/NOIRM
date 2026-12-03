package com.noirm.dna;

import com.noirm.player.ShinobiCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A clan's DNA (docs/WAVE_DNA.md). Hold use for {@link #IMPLANT_TICKS} to implant it by hand (the gene lab
 * does it better); sneak + use a sealed one to open its jar. It spoils while open ({@link Samples}).
 */
public class SampleItem extends Item {
    public static final int IMPLANT_TICKS = 60;

    public SampleItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        String clan = Samples.clan(stack);
        return clan.isEmpty() ? super.getName(stack) : Component.translatable("item.noirm.dna_sample.of", Samples.clanName(clan));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        long now = level == null ? 0L : level.getGameTime();
        if (Samples.spoiled(stack, now)) {
            tooltip.add(Component.translatable("item.noirm.dna_sample.spoiled").withStyle(ChatFormatting.DARK_RED));
            return;
        }
        tooltip.add(Component.translatable("item.noirm.dna_sample.purity", Math.round(Samples.purity(stack, now) * 100))
                .withStyle(ChatFormatting.AQUA));
        if (Samples.sealed(stack)) {
            tooltip.add(Component.translatable("item.noirm.dna_sample.sealed").withStyle(ChatFormatting.GRAY));
        } else {
            float days = Samples.freshness(stack, now) * Samples.spoilTicks() / (float) Samples.DAY;
            tooltip.add(Component.translatable("item.noirm.dna_sample.open", String.format(java.util.Locale.ROOT, "%.1f", days))
                    .withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("item.noirm.dna_sample.how").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide() && entity.tickCount % 100 == 0) {
            Samples.startClock(stack, level.getGameTime());
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && Samples.sealed(stack)) {
            if (!level.isClientSide()) {
                Samples.unseal(stack, level.getGameTime());
                if (!player.getInventory().add(new ItemStack(DnaRegistry.SAMPLE_JAR.get()))) {
                    player.drop(new ItemStack(DnaRegistry.SAMPLE_JAR.get()), false);
                }
                player.displayClientMessage(Component.translatable("message.noirm.dna.unsealed"), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return IMPLANT_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level.isClientSide() || !(entity instanceof Player player)) {
            return stack;
        }
        return ShinobiCapability.get(player).map(data -> DnaEvents.implantHeld(player, data, stack,
                new Genome.Context(false, Medicine.helperNear(player), 1f))).orElse(stack);
    }
}
