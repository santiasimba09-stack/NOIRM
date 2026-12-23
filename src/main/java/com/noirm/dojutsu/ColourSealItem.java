package com.noirm.dojutsu;

import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** A paper seal in the colour of the dyes it was made with ({@link ColourSealRecipe}): used, it gives your Susanoo that colour. */
public class ColourSealItem extends Item {
    private static final String COLOR = "Color";
    /** A seal nobody mixed a colour into (creative tab): the violet a Susanoo has when nothing else is known. */
    public static final int PLAIN = 0x8A3CFF;

    public ColourSealItem(Properties properties) {
        super(properties);
    }

    public static int color(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains(COLOR) ? stack.getTag().getInt(COLOR) : PLAIN;
    }

    public static ItemStack withColor(ItemStack stack, int color) {
        stack.getOrCreateTag().putInt(COLOR, color & 0xFFFFFF);
        return stack;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        if (!apply(player, color(stack))) {
            player.displayClientMessage(Component.translatable("message.noirm.colour_seal.no_eyes"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    /** Gives {@code player}'s Susanoo {@code color}, now and from now on. False without a Mangekyō. */
    public static boolean apply(Player player, int color) {
        boolean done = ShinobiCapability.get(player).map(data -> {
            if (!data.eyes().hasMangekyo()) {
                return false;
            }
            data.eyes().setSusanooColor(Math.max(1, color)); // 0 would mean none
            data.markPowersDirty();
            return true;
        }).orElse(false);
        if (done && player.level() instanceof ServerLevel level) {
            Vfx.Palette palette = Susanoo.palette(color);
            Vfx.spiral(level, player.position(), palette, 1f, player.getBbHeight() + 0.4f, 3f);
            Vfx.flash(level, player.getEyePosition(), palette, 0.7f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), NoirmSounds.EYE_OPEN.get(), SoundSource.PLAYERS, 0.8f, 0.8f);
            player.displayClientMessage(Component.translatable("message.noirm.colour_seal.done").withStyle(s -> s.withColor(color)), true);
        }
        return done;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        int color = color(stack);
        tooltip.add(Component.literal("■ ").withStyle(s -> s.withColor(color)).append(Component.translatable("item.noirm.colour_seal.how").withStyle(ChatFormatting.GRAY)));
        tooltip.add(Component.translatable("item.noirm.colour_seal.make").withStyle(ChatFormatting.DARK_GRAY));
    }
}
