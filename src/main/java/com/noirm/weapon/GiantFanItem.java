package com.noirm.weapon;

import com.noirm.clan.Nature;
import com.noirm.clanlife.WarFanItem;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The giant folding fan of the desert: crouch and use to open it one moon at a time, use to raise it (it stops and turns what flies at you),
 * let go and it blows: the more moons, the harder. Raised in the air it carries you.
 */
public class GiantFanItem extends SpecialWeaponItem {
    public static final String OPEN = "Moons";
    private static final float[] CHARGE = {0f, 0.08f, 0.4f, 0.85f}, CHAKRA = {0f, 8f, 20f, 38f};
    public static final int RAISE = 10;
    /** Falling slower than this while it carries you (blocks a tick), and how it pulls you along. */
    public static final double SINK = -0.09, DRIFT = 0.035;

    public GiantFanItem() {
        super(WeaponTiers.NINJATO, 3, -3.0f, Moveset.GREATFAN, 0.8, Power.GALE, new Properties().rarity(Rarity.UNCOMMON).durability(900));
    }

    public static int moons(ItemStack stack) {
        return stack.hasTag() ? Math.min(3, stack.getTag().getInt(OPEN)) : 0;
    }

    public static void open(ItemStack stack, int moons) {
        stack.getOrCreateTag().putInt(OPEN, moons);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            int moons = (moons(stack) + 1) % 4;
            if (!level.isClientSide()) {
                open(stack, moons);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), NoirmSounds.WEAPON_FAN_GUST.get(), player.getSoundSource(), 0.5f, moons == 0 ? 0.7f : 1.2f + moons * 0.15f);
                player.displayClientMessage(Component.translatable("message.noirm.fan.moons." + moons).withStyle(ChatFormatting.AQUA), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        return super.use(level, player, hand);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        if (moons(stack) == 0 || user.onGround() || user.isInWater()) {
            return;
        }
        Vec3 v = user.getDeltaMovement();
        if (v.y < SINK) {
            Vec3 look = Vec3.directionFromRotation(0, user.getYRot());
            double k = DRIFT * (0.6 + moons(stack) * 0.25);
            user.setDeltaMovement(v.x * 0.98 + look.x * k, SINK, v.z * 0.98 + look.z * k);
        }
        user.fallDistance = 0;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
        int moons = moons(stack);
        if (level.isClientSide() || moons == 0 || getUseDuration(stack) - left < RAISE || !user.onGround() && user.getDeltaMovement().y < 0) {
            return;
        }
        if (user instanceof Player player) {
            float cost = CHAKRA[moons] * (BladeEvents.hasNature(user, Nature.WIND) ? 1f : 1.6f);
            if (!player.getAbilities().instabuild && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(cost)).orElse(false)) {
                player.displayClientMessage(Component.translatable("message.noirm.bow.chakra").withStyle(ChatFormatting.GRAY), true);
                return;
            }
            player.getCooldowns().addCooldown(this, 12 + moons * 12);
        }
        user.swing(user.getUsedItemHand(), true);
        gust(user, moons);
        stack.hurtAndBreak(1, user, u -> u.broadcastBreakEvent(user.getUsedItemHand()));
    }

    /** One swing of it, {@code moons} open. */
    public static void gust(LivingEntity user, int moons) {
        WarFanItem.blow(user, CHARGE[moons] * (BladeEvents.hasNature(user, Nature.WIND) ? 1f : 0.7f));
        user.level().playSound(null, user.getX(), user.getY(), user.getZ(), NoirmSounds.WEAPON_FAN_GUST.get(), user.getSoundSource(), 0.8f + moons * 0.25f, 1.15f - moons * 0.12f);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("message.noirm.fan.moons." + moons(stack)).withStyle(ChatFormatting.AQUA));
        for (int i = 1; i <= 3; i++) {
            tooltip.add(Component.translatable("tooltip.noirm.giant_fan." + i).withStyle(ChatFormatting.GRAY));
        }
    }
}
