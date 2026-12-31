package com.noirm.weapon;

import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.jutsu.JutsuBehaviors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * A war bow of hardened thread, taller than most who draw it. Its arrows are chakra too: no quiver. Drawn all the way and held, a thread stays
 * on the arrow and bends it after whoever you were looking at.
 */
public class WarBowItem extends Item implements WeaponMoves.Armed {
    public static final int FULL = 28, GUIDED = 44;
    public static final float CHAKRA = 6f, GUIDED_CHAKRA = 14f;
    public static final double REACH = 64;

    public WarBowItem(Properties properties) {
        super(properties);
    }

    @Override
    public Moveset moveset() {
        return Moveset.STAFF; // close up, two metres of hard wood
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
        int drawn = getUseDuration(stack) - left;
        if (level.isClientSide() || drawn < 6 || !(user instanceof Player player)) {
            return;
        }
        float draw = Math.min(1f, drawn / (float) FULL);
        LivingEntity target = drawn >= GUIDED ? JutsuBehaviors.lookTarget(player, REACH, 9) : null;
        float cost = target != null ? GUIDED_CHAKRA : CHAKRA * draw;
        if (!player.getAbilities().instabuild && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(cost)).orElse(false)) {
            player.displayClientMessage(Component.translatable("message.noirm.bow.chakra").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        ThrownWeapon arrow = loose(player, draw, target);
        arrow.shootFromRotation(player, player.getXRot(), player.getYRot(), 0f, ThrowStats.WAR_ARROW.speed() * (0.35f + 0.65f * draw), draw >= 1f ? 0.2f : 2f);
        level.addFreshEntity(arrow);
        stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(player.getUsedItemHand()));
        level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), NoirmSounds.WEAPON_BOW.get(), player.getSoundSource(), 1f, 0.8f + draw * 0.25f);
    }

    /** An arrow off this bow, not flying yet. */
    static ThrownWeapon loose(LivingEntity by, float draw, LivingEntity target) {
        ThrownWeapon arrow = ThrownWeapon.thrownBy(by, new ItemStack(WardrobeArms.WAR_ARROW.get())).power(draw * draw * 0.85f + 0.15f).guide(target);
        arrow.noPickup();
        return arrow;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.noirm.war_bow").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.noirm.war_bow.guided").withStyle(ChatFormatting.GOLD));
    }
}
