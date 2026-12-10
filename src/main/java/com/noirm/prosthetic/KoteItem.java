package com.noirm.prosthetic;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** The Kote ({@link Kote}): use to fire the next scroll (loading from your bag if it's empty); sneak + use to reload. */
public class KoteItem extends Item {
    public KoteItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack kote = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(kote);
        }
        if (player.isShiftKeyDown() || Kote.loaded(kote).isEmpty()) {
            int n = Kote.reload(player, kote);
            player.displayClientMessage(n > 0
                    ? Component.translatable("message.noirm.kote.loaded", n, Kote.loaded(kote).size(), Kote.CAPACITY).withStyle(ChatFormatting.AQUA)
                    : Component.translatable(Kote.loaded(kote).isEmpty() ? "message.noirm.kote.empty" : "message.noirm.kote.full"), true);
            return InteractionResultHolder.consume(kote);
        }
        if (!Kote.fire(player, kote)) {
            player.displayClientMessage(Component.translatable("message.noirm.kote.misfire"), true);
            return InteractionResultHolder.fail(kote);
        }
        return InteractionResultHolder.consume(kote);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        ListTag list = Kote.loaded(stack);
        tooltip.add(Component.translatable("item.noirm.kote.count", list.size(), Kote.CAPACITY).withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < list.size(); i++) {
            CompoundTag shot = list.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(shot.getString("Jutsu"));
            Kote.Tier tier = Kote.Tier.byKey(shot.getString("Tier"));
            if (id != null && tier != null) {
                tooltip.add(Component.literal(" ").append(KoteScrollItem.line(id, tier)));
            }
        }
        tooltip.add(Component.translatable("item.noirm.kote.tip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
