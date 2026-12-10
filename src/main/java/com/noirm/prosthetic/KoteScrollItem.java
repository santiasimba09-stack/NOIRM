package com.noirm.prosthetic;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** A Kote scroll: one jutsu sealed at a {@link Kote.Tier} ({@code Jutsu}, {@code Tier} tags). Loaded into a Kote. */
public class KoteScrollItem extends Item {
    public KoteScrollItem(Properties properties) {
        super(properties);
    }

    /** "Great Fireball (fine)" in the tier's colour. */
    public static MutableComponent line(ResourceLocation jutsu, Kote.Tier tier) {
        return Component.translatable("item.noirm.kote_scroll.line", Component.translatable("jutsu." + jutsu.getNamespace() + "." + jutsu.getPath().replace('/', '.')),
                Component.translatable("kote.noirm.tier." + tier.key())).withStyle(tier.colour());
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation id = Kote.scrollJutsu(stack);
        return id == null ? super.getName(stack)
                : Component.translatable("item.noirm.kote_scroll.named", Component.translatable("jutsu." + id.getNamespace() + "." + id.getPath().replace('/', '.')));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return Kote.scrollTier(stack) == Kote.Tier.MASTERWORK;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation id = Kote.scrollJutsu(stack);
        if (id == null) {
            tooltip.add(Component.translatable("item.noirm.kote_scroll.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        Kote.Tier tier = Kote.scrollTier(stack);
        tooltip.add(Component.translatable("item.noirm.kote_scroll.tier", Component.translatable("kote.noirm.tier." + tier.key()),
                Math.round(tier.power * 100)).withStyle(tier.colour()));
        tooltip.add(Component.translatable("item.noirm.kote_scroll.tip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
