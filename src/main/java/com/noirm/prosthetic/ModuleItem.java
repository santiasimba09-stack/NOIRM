package com.noirm.prosthetic;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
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

/** A prosthetic module ({@code Module} tag: a {@link Prosthetics.Module} key): use it to install it in a fitted arm. */
public class ModuleItem extends Item {
    public ModuleItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(Prosthetics.Module module) {
        ItemStack stack = new ItemStack(BodyTech.PROSTHETIC_MODULE.get());
        stack.getOrCreateTag().putString("Module", module.key());
        return stack;
    }

    public static Prosthetics.Module module(ItemStack stack) {
        return stack.hasTag() ? Prosthetics.Module.byKey(stack.getTag().getString("Module")) : null;
    }

    @Override
    public Component getName(ItemStack stack) {
        Prosthetics.Module m = module(stack);
        return m == null ? super.getName(stack)
                : Component.translatable("item.noirm.prosthetic_module.named", Component.translatable("prosthetic.noirm.module." + m.key()));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Prosthetics.Module m = module(stack);
        if (level.isClientSide() || m == null) {
            return InteractionResultHolder.pass(stack);
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return InteractionResultHolder.pass(stack);
        }
        Prosthetics.Result result = Prosthetics.install(player, data, m, null);
        if (result != Prosthetics.Result.OK) {
            player.displayClientMessage(Component.translatable("message.noirm.prosthetic.result." + result.name().toLowerCase(java.util.Locale.ROOT))
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        Prosthetics.Module m = module(stack);
        if (m != null) {
            tooltip.add(Component.translatable("prosthetic.noirm.module." + m.key() + ".tip").withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.noirm.prosthetic_module.tip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
