package com.noirm.science;

import com.noirm.player.ShinobiCapability;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** The scroll of remembered fights (0.66.0): a genjutsu cast on yourself. Everybody you fought is on it; choose one, sleep, and fight them again. */
public class DreamScroll extends Item {
    /** What falling into the dream costs. */
    public static final float CHAKRA = 25f;

    public DreamScroll(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            SciencePackets.openSimMenu(sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    public static boolean carries(Player player) {
        return player.getInventory().hasAnyMatching(s -> s.getItem() instanceof DreamScroll);
    }

    static boolean pays(ServerPlayer player) {
        boolean paid = player.getAbilities().instabuild || ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(CHAKRA)).orElse(false);
        if (!paid) {
            player.displayClientMessage(Component.translatable("sim.noirm.no_chakra").withStyle(ChatFormatting.RED), true);
        }
        return paid;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.noirm.dream_scroll.tip").withStyle(ChatFormatting.GRAY));
    }
}
