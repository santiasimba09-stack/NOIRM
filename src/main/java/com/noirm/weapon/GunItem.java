package com.noirm.weapon;

import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.Skills;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A matchlock: one ball, a lot of smoke, and a long time to load. A wolf or a farmer drops; a ninja has usually left before the ball gets there.
 */
public class GunItem extends Item {
    private static final String LOADED = "Loaded";
    public static final int LOAD_TICKS = 50;
    /** What a ball does to a ninja it does hit (they roll with it, chakra under the skin). */
    public static final float ON_NINJA = 0.35f;

    public GunItem(Properties properties) {
        super(properties);
    }

    public static boolean loaded(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean(LOADED);
    }

    /** How much of a ball's damage {@code target} takes: 0 if they cut it out of the air or are not there any more. */
    static float against(LivingEntity target, ThrownWeapon ball) {
        boolean ninja = target instanceof Player || target instanceof SparringNinja;
        if (!ninja) {
            return 1f;
        }
        float eyes = Math.max(Skills.of(target, Skills.Skill.PERCEPTION), Skills.speed(target));
        if (target instanceof Player && eyes < 20f || target.getRandom().nextFloat() > Math.min(0.95f, 0.35f + eyes / 110f) || !CombatSystem.canAct(target)) {
            return ON_NINJA;
        }
        if (target.level() instanceof ServerLevel level) {
            Vec3 at = ball.position();
            for (int i = 0; i < 6; i++) {
                Vfx.one(level, Vfx.spark(0xFFD890, 0.1f, 7), at, new Vec3(target.getRandom().nextGaussian(), target.getRandom().nextGaussian(), target.getRandom().nextGaussian()).scale(0.12));
            }
            level.playSound(null, at.x, at.y, at.z, NoirmSounds.BLADE_CLASH.get(), target.getSoundSource(), 0.7f, 1.7f);
        }
        return 0f;
    }

    /** Bang: smoke, a push back, and whatever stands in the way. */
    public static void fire(LivingEntity by, ThrownWeapon ball) {
        Vec3 look = by.getLookAngle(), at = by.getEyePosition().add(look.scale(1.3)).add(0, -0.15, 0);
        by.level().addFreshEntity(ball);
        effects(by, at, look);
    }

    static void effects(LivingEntity by, Vec3 at, Vec3 look) {
        by.level().playSound(null, by.getX(), by.getEyeY(), by.getZ(), NoirmSounds.WEAPON_GUN.get(), by.getSoundSource(), 1.6f, 0.95f + by.getRandom().nextFloat() * 0.1f);
        if (by.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 6, 0.04, 0.04, 0.04, 0.04);
            for (int i = 0; i < 9; i++) {
                Vfx.one(level, Vfx.smoke(0xCFCBC2, 0.8f, 34), at.add(look.scale(i * 0.12)), look.scale(0.05 + i * 0.01).add(0, 0.012, 0));
            }
        }
        by.push(-look.x * 0.22, 0.02, -look.z * 0.22);
        by.hurtMarked = true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (loaded(stack)) {
            if (!level.isClientSide()) {
                stack.getOrCreateTag().putBoolean(LOADED, false);
                ThrownWeapon ball = ThrownWeapon.thrownBy(player, new ItemStack(WardrobeArms.BULLET.get()));
                ball.noPickup();
                ball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0f, ThrowStats.BULLET.speed(), 1.2f);
                fire(player, ball);
                stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                player.getCooldowns().addCooldown(this, 10);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        if (!player.getAbilities().instabuild && !player.getInventory().contains(new ItemStack(Items.GUNPOWDER))) {
            player.displayClientMessage(Component.translatable("message.noirm.gun.powder").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!level.isClientSide()) {
            if (user instanceof Player player && !player.getAbilities().instabuild) {
                int slot = player.getInventory().findSlotMatchingItem(new ItemStack(Items.GUNPOWDER));
                if (slot < 0) {
                    return stack;
                }
                player.getInventory().getItem(slot).shrink(1);
            }
            stack.getOrCreateTag().putBoolean(LOADED, true);
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.CROSSBOW_LOADING_END, user.getSoundSource(), 0.8f, 0.8f);
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return LOAD_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.CROSSBOW;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(loaded(stack) ? "tooltip.noirm.gun.loaded" : "tooltip.noirm.gun").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.noirm.gun.ninja").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new com.noirm.client.wear.GunAim());
    }
}
