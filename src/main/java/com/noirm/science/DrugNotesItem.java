package com.noirm.science;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A scientist's drug notes (every training drug's recipe but the overdrive serum) or Kara's overdrive formula (that one
 * alone). Reading it teaches the recipes for the apothecary; it's used up only if it taught something.
 */
public class DrugNotesItem extends Item {
    private final boolean overdrive;

    public DrugNotesItem(boolean overdrive, Properties properties) {
        super(properties);
        this.overdrive = overdrive;
    }

    /** The unlock its recipes carry ({@link Drugs#DRUG_LORE} or {@link Drugs#OVERDRIVE_FORMULA}). */
    public String perk() {
        return overdrive ? Drugs.OVERDRIVE_FORMULA : Drugs.DRUG_LORE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.success(stack);
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return InteractionResultHolder.fail(stack);
        }
        int learned = read(player, data, perk());
        level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.2f);
        if (learned > 0 && !player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    /** Teaches every recipe unlocked by {@code perk} that {@code player} doesn't know yet. Returns how many (tests). */
    public static int read(Player player, ShinobiData data, String perk) {
        int learned = 0;
        for (ResourceLocation id : Drugs.recipesFor(perk)) {
            if (data.pills().learn(id)) {
                learned++;
            }
        }
        if (learned > 0) {
            data.pills().markDirty();
            data.markDirty();
            player.sendSystemMessage(Component.translatable("message.noirm.drug_notes.learned." + perk, learned).withStyle(ChatFormatting.GREEN));
        } else {
            player.sendSystemMessage(Component.translatable("message.noirm.drug_notes.nothing_new").withStyle(ChatFormatting.GRAY));
        }
        return learned;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tip").withStyle(overdrive ? ChatFormatting.DARK_RED : ChatFormatting.GRAY));
    }
}
