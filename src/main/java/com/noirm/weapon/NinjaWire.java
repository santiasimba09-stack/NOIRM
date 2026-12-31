package com.noirm.weapon;

import com.noirm.combat.CombatSystem;
import com.noirm.clan.Nature;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A reel of steel wire. In the other hand it ties whatever kunai you throw: it winds round whoever it hits, comes back when you pull
 * (crouch + use), swings you to a wall it stuck in, and carries your fire or your lightning. On a block it starts a trip wire
 * ({@link TripWire}).
 */
public class NinjaWire extends Item {
    public static final double LENGTH = 28;
    /** Ticks a caught body stays wound up. */
    public static final int HOLDS = 100;
    public static final float RETURN_DAMAGE = 0.6f, NATURE_CHAKRA = 10f, NATURE_DAMAGE = 5f;

    public NinjaWire(Properties properties) {
        super(properties);
    }

    public static boolean holds(LivingEntity entity) {
        return entity.getOffhandItem().getItem() instanceof NinjaWire || entity.getMainHandItem().getItem() instanceof NinjaWire;
    }

    /** Is what {@code thrower} throws tied to the reel in their other hand? */
    static boolean ties(LivingEntity thrower, ThrowStats stats) {
        return thrower.getOffhandItem().getItem() instanceof NinjaWire && stats.burst() == ThrowStats.Burst.NONE && stats.slowTicks() == 0;
    }

    private static List<ThrownWeapon> out(LivingEntity owner) {
        return owner.level().getEntitiesOfClass(ThrownWeapon.class, owner.getBoundingBox().inflate(LENGTH), w -> w.isWired() && w.getOwner() == owner && !w.isReturning());
    }

    public static boolean anyOut(LivingEntity owner) {
        return !out(owner).isEmpty();
    }

    /** The wire goes round them: they cannot run. */
    static void caught(LivingEntity target, Entity by) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HOLDS, 3, false, false), by);
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.WEAPON_SWING_CHAIN.get(), target.getSoundSource(), 0.8f, 1.6f);
    }

    /** Pulls on every wire: a caught body is dragged off its feet, a stuck kunai takes you to it (in the air) or comes back. */
    public static int pull(LivingEntity owner) {
        int n = 0;
        for (ThrownWeapon weapon : out(owner)) {
            n++;
            LivingEntity tied = weapon.tiedTo();
            Vec3 to = weapon.position().subtract(owner.position());
            if (tied != null) {
                carry(owner, tied, weapon);
                Vec3 in = to.multiply(-1, 0, -1).normalize();
                double hard = Math.min(1.5, 0.35 + to.horizontalDistance() * 0.12);
                tied.setDeltaMovement(in.x * hard, 0.32, in.z * hard);
                tied.hurtMarked = true;
                CombatSystem.stun(tied, 22);
                CombatSystem.addPostureDamage(tied, 18f);
                weapon.comeBack();
            } else if (weapon.isStuck() && !owner.onGround()) {
                Vec3 way = to.normalize();
                double hard = Math.min(1.9, 0.6 + to.length() * 0.09);
                owner.setDeltaMovement(owner.getDeltaMovement().scale(0.35).add(way.x * hard, way.y * hard + 0.28, way.z * hard));
                owner.hurtMarked = true;
                owner.fallDistance = 0;
                weapon.comeBack();
            } else {
                weapon.comeBack();
            }
        }
        if (n > 0) {
            owner.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), NoirmSounds.WEAPON_SWING_CHAIN.get(), owner.getSoundSource(), 0.8f, 1.3f);
        }
        return n;
    }

    /** Fire or lightning runs along the wire into whoever it holds, if the owner has either nature (and the chakra). */
    private static void carry(LivingEntity owner, LivingEntity tied, ThrownWeapon weapon) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        Nature nature = natureOf(owner);
        if (nature == null) {
            return;
        }
        Vec3 a = owner.position().add(0, 1.1, 0), b = weapon.position();
        CombatSystem.techniqueHurt(tied, owner instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().mobAttack(owner), NATURE_DAMAGE);
        if (nature == Nature.FIRE) {
            tied.setSecondsOnFire(5);
            for (int i = 0; i <= 16; i++) {
                Vec3 p = a.lerp(b, i / 16.0);
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 2, 0.04, 0.04, 0.04, 0.01);
            }
        } else {
            CombatSystem.stun(tied, 30);
            Vfx.bolt(level, a, b, Vfx.LIGHTNING, 0.05f, 6, 2);
        }
    }

    private static Nature natureOf(LivingEntity owner) {
        Nature found = BladeEvents.hasNature(owner, Nature.LIGHTNING) ? Nature.LIGHTNING : BladeEvents.hasNature(owner, Nature.FIRE) ? Nature.FIRE : null;
        if (found != null && owner instanceof Player player && !player.getAbilities().instabuild
                && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(NATURE_CHAKRA)).orElse(false)) {
            return null;
        }
        return found;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!anyOut(player)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide()) {
            pull(player);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || anyOut(player)) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            TripWire.string(level, player, context.getItemInHand(), context.getClickLocation().add(Vec3.atLowerCornerOf(context.getClickedFace().getNormal()).scale(0.06)));
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.noirm.wire").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.noirm.wire.trap").withStyle(ChatFormatting.DARK_GRAY));
    }
}
