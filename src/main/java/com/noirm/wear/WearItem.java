package com.noirm.wear;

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

/** Something to wear that is not armour: it goes in one of the clothes places of the inventory ({@link WardrobeData}). */
public class WearItem extends Item {
    private final String garment;

    public WearItem(String garment, Properties properties) {
        super(properties.stacksTo(1));
        this.garment = garment;
    }

    public Garment garment() {
        return Wardrobe.garment(garment);
    }

    /** A cap, a hood, a straw hat: Minecraft's own place on the head. Everything else has a place of ours. */
    @Override
    public net.minecraft.world.entity.EquipmentSlot getEquipmentSlot(ItemStack stack) {
        return Wearables.vanilla(garment().slot());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return Wearables.putOn(player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("wear.noirm.slot." + garment().slot().key()).withStyle(ChatFormatting.GRAY));
    }
}
