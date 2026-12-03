package com.noirm.summon;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A summoning contract scroll (wave "Jiraiya"): which clan it binds you to is in its NBT ({@code Contract}). Use it:
 * <ul>
 *   <li>not signed yet: sign it in blood ({@link Summons#SIGN_HEALTH} health);</li>
 *   <li>signed: call your partner (the medium tier's chakra), or send it home if it's out;</li>
 *   <li>crouching: reverse summoning to the contract's home (and back).</li>
 * </ul>
 */
public class ContractScrollItem extends Item {
    public static final String TAG = "Contract";

    public ContractScrollItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(ResourceLocation contract) {
        ItemStack stack = new ItemStack(SummonRegistry.CONTRACT_SCROLL.get());
        stack.getOrCreateTag().putString(TAG, contract.toString());
        return stack;
    }

    /** The contract on this stack (toads when unset), or null if it isn't a contract scroll. */
    public static ResourceLocation contract(ItemStack stack) {
        if (!(stack.getItem() instanceof ContractScrollItem)) {
            return null;
        }
        CompoundTag tag = stack.getTag();
        ResourceLocation id = tag == null ? null : ResourceLocation.tryParse(tag.getString(TAG));
        return id == null || tag.getString(TAG).isEmpty() ? SummonContracts.TOADS : id;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.success(stack);
        }
        ResourceLocation id = contract(stack);
        SummonData data = Summons.data(sp);
        if (data == null || id == null || SummonContracts.get(id) == null) {
            return InteractionResultHolder.fail(stack);
        }
        if (!data.has(id.toString())) {
            Summons.sign(sp, id);
        } else if (player.isShiftKeyDown()) {
            Summons.reverseSummon(sp);
        } else if (Summons.partner(sp) != null) {
            Summons.dismiss(sp);
        } else {
            Summons.summon(sp, id, 1);
        }
        player.getCooldowns().addCooldown(this, 30);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
        ResourceLocation id = contract(stack);
        SummonContract c = SummonContracts.get(id);
        if (c != null) {
            tips.add(Component.translatable(c.name()).withStyle(ChatFormatting.GOLD));
        }
        tips.add(Component.translatable("item.noirm.summoning_contract.desc").withStyle(ChatFormatting.GRAY));
    }
}
