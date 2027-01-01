package com.noirm.living.news;

import com.noirm.master.MasterItems;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A letter on paper: what it says stands in the item. Use it to read it, sneak and use it to burn it. */
public class LetterItem extends Item {
    private static final String TITLE = "Title", TEXT = "Text", DAY = "Day", READ = "Read";

    public LetterItem(Properties properties) {
        super(properties);
    }

    public static ItemStack write(Component title, Component text, long day) {
        ItemStack stack = new ItemStack(MasterItems.LETTER.get());
        stack.getOrCreateTag().putString(TITLE, Component.Serializer.toJson(title));
        stack.getOrCreateTag().putString(TEXT, Component.Serializer.toJson(text));
        stack.getOrCreateTag().putLong(DAY, day);
        return stack;
    }

    private static Component part(ItemStack stack, String key) {
        try {
            Component c = stack.hasTag() ? Component.Serializer.fromJson(stack.getTag().getString(key)) : null;
            return c == null ? Component.empty() : c;
        } catch (RuntimeException broken) {
            return Component.empty();
        }
    }

    public static Component title(ItemStack stack) {
        return part(stack, TITLE);
    }

    public static Component text(ItemStack stack) {
        return part(stack, TEXT);
    }

    public static long day(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getLong(DAY) : 0;
    }

    public static boolean read(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(READ);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                LetterPost.burn(player, hand);
                level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.35f, 1.5f);
                stack.shrink(1);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (level.isClientSide()) {
            ItemStack copy = stack.copy();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.LetterScreen.open(copy));
        } else if (stack.hasTag()) {
            stack.getTag().putBoolean(READ, true);
            level.playSound(null, player.blockPosition(), NoirmSounds.NEWS_SCROLL.get(), SoundSource.PLAYERS, 0.6f, 1f);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
        if (stack.hasTag()) {
            tips.add(title(stack).copy().withStyle(read(stack) ? ChatFormatting.GRAY : ChatFormatting.GOLD));
            tips.add(Component.translatable("gui.noirm.letter.day", day(stack)).withStyle(ChatFormatting.DARK_GRAY));
        }
        tips.add(Component.translatable("item.noirm.letter.desc").withStyle(ChatFormatting.DARK_GRAY));
    }
}
