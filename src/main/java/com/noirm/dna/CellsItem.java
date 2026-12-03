package com.noirm.dna;

import com.noirm.player.ShinobiCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Hashirama cells (docs/WAVE_DNA.md): implanted like a sample, but most bodies don't survive them. They don't spoil. */
public class CellsItem extends SampleItem {
    public CellsItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noirm.hashirama_cells.warning").withStyle(ChatFormatting.DARK_RED));
        tooltip.add(Component.translatable("item.noirm.dna_sample.how").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        // the First's cells never spoil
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
