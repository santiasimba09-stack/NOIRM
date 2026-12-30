package com.noirm.rinnegan;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;
import javax.annotation.Nullable;

/**
 * Two ringed eyes that were somebody else's. Held for three seconds they are yours: the paths and nothing else, weaker than your own
 * would be, always open, and always hungry for chakra ({@link RinneData.Eyes#BORROWED}). They take nobody who has rings already.
 */
public class RinneEyesItem extends Item {
    private static final String DONOR = "Donor";
    private static final int TAKES = 60;

    public RinneEyesItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(String donor) {
        ItemStack stack = new ItemStack(NoirmItems.RINNEGAN_EYES.get());
        stack.getOrCreateTag().putString(DONOR, donor);
        return stack;
    }

    /** The one that was taken from {@code player}. */
    static ItemStack yours(Player player) {
        ItemStack stack = of(com.noirm.creator.NinjaNames.of(player));
        stack.getOrCreateTag().putUUID("Owner", player.getUUID());
        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && ShinobiCapability.get(player).map(d -> d.eyes().rinne().has() && !d.eyes().rinne().robbed()).orElse(true)) {
            player.displayClientMessage(Component.translatable("message.noirm.rinnegan.eyes_refuse").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return TAKES;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null && data.eyes().rinne().robbed()) { // the empty place is filled again
                RinneThief.back(player, data);
                stack.shrink(1);
            } else if (data != null && !data.eyes().rinne().has()) {
                Rinnegan.give(player, data, RinneData.Eyes.BORROWED);
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1, false, false));
                player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.borrowed", stack.getTag() == null ? "?" : stack.getTag().getString(DONOR)).withStyle(ChatFormatting.LIGHT_PURPLE));
                stack.shrink(1);
            }
        }
        return stack;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (stack.getTag() != null && !stack.getTag().getString(DONOR).isEmpty()) {
            tooltip.add(Component.translatable("item.noirm.sharingan_eye.donor", stack.getTag().getString(DONOR)).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.noirm.rinnegan_eyes.what").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable("item.noirm.rinnegan_eyes.hint").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("item.noirm.rinnegan_eyes.crew").withStyle(ChatFormatting.DARK_GRAY));
    }
}
