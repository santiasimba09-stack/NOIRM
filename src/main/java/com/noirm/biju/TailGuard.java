package com.noirm.biju;

import com.noirm.Noirm;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The tails defend you themselves (the owner, 2026-12-15: "add the ability that they defend you themselves"; canon:
 * the Version 1 shroud acts on its own against threats its host hasn't seen).
 *
 * <p>When something hits you in the cloak, a free tail ({@link TailLash#freeTails}: one that isn't winding up or
 * striking) may swing across the blow: it takes {@link #GUARD_SHARE} of a melee hit, or swats a projectile out of the
 * air before it lands. Each guard costs beast chakra from your bar, more for harder hits. How often the tails bother
 * depends on the beast: {@link BondStep#guard} (a beast that hates you never guards), its mood and its power
 * (Shukaku's sand guards more and takes more). No beast chakra left on the bar, no guard.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class TailGuard {
    /** The share of a melee hit a guarding tail takes. */
    public static final float GUARD_SHARE = 0.6f;
    /** Beast chakra a guard costs per point of damage it takes. */
    public static final float COST_PER_DAMAGE = 8f;
    /** Beast chakra swatting a projectile costs, on top of {@link #COST_PER_DAMAGE} for its damage. */
    public static final float DEFLECT_COST = 15f;
    /** A melee attacker the tail swats is pushed back this much. */
    public static final float SWAT_KNOCKBACK = 0.4f;

    private TailGuard() {}

    /** The chance a free tail guards a blow, for this beast, bond and mood (0 … 1). */
    public static float chance(BijuData biju) {
        float base = BondStep.of(biju.bond()).guard;
        if (base <= 0f) {
            return 0f; // a prisoner's beast lets you take it
        }
        return Mth.clamp((base + BeastPowers.guardBonus(biju.tails())) * biju.mood().guard, 0f, 1f);
    }

    /** The share of a hit a guarding tail takes for this beast. */
    public static float share(BijuData biju) {
        float own = BeastPowers.guardShare(biju.tails());
        return own > 0f ? own : GUARD_SHARE;
    }

    /** Projectiles: a free tail may swat it away before it lands. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void attacked(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof Player host)
                || !(event.getSource().getDirectEntity() instanceof Projectile projectile)) {
            return;
        }
        if (deflect(host, projectile, event.getAmount(), host.getRandom().nextFloat())) {
            event.setCanceled(true);
        }
    }

    /** Melee and everything else from someone: a free tail may take part of it (after guards and armour). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide() || !(event.getEntity() instanceof Player host)) {
            return;
        }
        event.setAmount(guard(host, event.getSource(), event.getAmount(), host.getRandom().nextFloat()));
    }

    /**
     * A blow of {@code amount} from {@code source} on {@code host}: returns what's left after a tail guards it (all of
     * it when none does). {@code roll} (0 … 1) is the dice: below {@link #chance} a tail guards.
     */
    public static float guard(Player host, DamageSource source, float amount, float roll) {
        Entity from = source.getEntity() != null ? source.getEntity() : source.getDirectEntity();
        if (amount <= 0f || from == null || from == host) {
            return amount;
        }
        ShinobiData data = ShinobiCapability.get(host).orElse(null);
        if (data == null || !ready(host, data.biju(), roll)) {
            return amount;
        }
        BijuData biju = data.biju();
        float taken = amount * share(biju);
        float cost = Math.min(biju.lent(), taken * COST_PER_DAMAGE);
        if (cost <= 0f || !TailLash.guard(host, aim(host, from))) {
            return amount;
        }
        taken *= cost / (taken * COST_PER_DAMAGE); // the last of the chakra takes the last of the hit
        pay(data, cost);
        if (from instanceof LivingEntity attacker && attacker.distanceTo(host) <= TailLash.reach(host, TailLash.tails(host)) + 1f) {
            Vec3 away = attacker.position().subtract(host.position());
            attacker.knockback(SWAT_KNOCKBACK, -away.x, -away.z);
        }
        host.level().playSound(null, host.getX(), host.getY(), host.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 0.6f);
        return amount - taken;
    }

    /** A projectile worth {@code amount} on its way to {@code host}: true when a tail swatted it away (it's gone). */
    public static boolean deflect(Player host, Projectile projectile, float amount, float roll) {
        if (projectile.getOwner() == host) {
            return false;
        }
        ShinobiData data = ShinobiCapability.get(host).orElse(null);
        if (data == null || !ready(host, data.biju(), roll)) {
            return false;
        }
        float cost = DEFLECT_COST + Math.max(0f, amount) * COST_PER_DAMAGE;
        if (data.biju().lent() < cost || !TailLash.guard(host, projectile.position())) {
            return false;
        }
        pay(data, cost);
        projectile.discard();
        host.level().playSound(null, host.getX(), host.getY(), host.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1f, 0.8f);
        return true;
    }

    private static boolean ready(Player host, BijuData biju, float roll) {
        return biju.cloakStage() > 0 && TailLash.freeTails(host) > 0 && biju.lent() > 0f && roll < chance(biju);
    }

    private static Vec3 aim(Player host, Entity from) {
        return from.position().add(0, from.getBbHeight() * 0.5, 0);
    }

    private static void pay(ShinobiData data, float cost) {
        BijuData biju = data.biju();
        biju.setLent(biju.lent() - cost, biju.lentMax());
        data.markDirty();
    }
}