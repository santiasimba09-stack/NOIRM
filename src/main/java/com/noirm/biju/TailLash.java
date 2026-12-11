package com.noirm.biju;

import com.noirm.Noirm;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.NoirmNetwork;
import com.noirm.vfx.EffectPackets;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The cloak's tails hit (docs/WAVE_UNIQUE_RUNS.md wave 4: "tails are real moving parts, they can hit"). While a
 * jinchūriki is cloaked, a tail lashes the nearest enemy in reach on a cooldown, and a melee swing also lashes the
 * other enemies around them. Reach, damage and speed grow with the tails drawn. The client's tail chains whip toward
 * the target ({@link EffectPackets.Lash}). Previews ({@code /noirm cloak preview}) don't hit.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class TailLash {
    public static final float BASE_REACH = 2.4f;
    public static final float REACH_PER_TAIL = 0.25f;
    public static final float BASE_DAMAGE = 2f;
    public static final float DAMAGE_PER_TAIL = 0.6f;
    /** Ticks between lashes with one tail; each more tail takes {@link #COOLDOWN_PER_TAIL} off (to {@link #MIN_COOLDOWN}). */
    public static final int COOLDOWN = 32;
    public static final int COOLDOWN_PER_TAIL = 2;
    public static final int MIN_COOLDOWN = 12;
    public static final float KNOCKBACK = 0.55f;

    private static final Map<LivingEntity, Long> NEXT = new WeakHashMap<>();

    private TailLash() {}

    public static float reach(int tails) {
        return BASE_REACH + REACH_PER_TAIL * tails;
    }

    public static float damage(int tails) {
        return BASE_DAMAGE + DAMAGE_PER_TAIL * tails;
    }

    public static int cooldown(int tails) {
        return Math.max(MIN_COOLDOWN, COOLDOWN - COOLDOWN_PER_TAIL * tails);
    }

    /** Tails that can hit right now (0: none, or only a preview). */
    public static int tails(LivingEntity owner) {
        if (CloakLooks.previewing(owner)) {
            return 0;
        }
        CloakLooks.Look look = CloakLooks.natural(owner);
        return look.cloaked() ? look.tails() : 0;
    }

    /** Every tick while {@code owner} is cloaked: lash the nearest enemy in reach when the tails are ready. */
    public static void tick(LivingEntity owner) {
        long now = owner.level().getGameTime();
        Long next = NEXT.get(owner);
        if (next != null && now < next) {
            return;
        }
        int tails = tails(owner);
        if (tails <= 0) {
            return;
        }
        LivingEntity target = nearestEnemy(owner, reach(tails), null);
        if (target != null) {
            lash(owner, target, tails, (int) (now % tails));
            NEXT.put(owner, now + cooldown(tails));
        }
    }

    /** The cooldown is over (game tests, {@code /noirm cloak lash}). */
    public static void ready(LivingEntity owner) {
        NEXT.remove(owner);
    }

    /** A cloaked player's melee swing: the tails lash the other enemies around them (one per tail drawn). */
    @SubscribeEvent
    public static void swing(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        int tails = tails(player);
        if (tails <= 0) {
            return;
        }
        float reach = reach(tails);
        List<LivingEntity> around = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach),
                e -> e != event.getTarget() && isEnemy(player, e) && e.distanceTo(player) <= reach);
        around.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
        for (int i = 0; i < Math.min(tails, around.size()); i++) {
            lash(player, around.get(i), tails, i);
        }
    }

    /** One tail strikes {@code target}: damage, a shove away from {@code owner}, the whip on every client. */
    public static boolean lash(LivingEntity owner, LivingEntity target, int tails, int tail) {
        DamageSource source = owner instanceof Player player ? owner.damageSources().playerAttack(player) : owner.damageSources().mobAttack(owner);
        boolean hurt = target.hurt(source, damage(tails));
        Vec3 away = target.position().subtract(owner.position()).multiply(1, 0, 1);
        if (away.lengthSqr() > 1.0E-4) {
            away = away.normalize();
            target.knockback(KNOCKBACK, -away.x, -away.z);
        }
        owner.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 0.6f);
        NoirmNetwork.sendToTrackingAndSelf(owner, new EffectPackets.Lash(owner.getId(), tail, target.getX(), target.getY(0.5), target.getZ()));
        return hurt;
    }

    /** The closest enemy of {@code owner} within {@code reach} blocks (not {@code except}). */
    public static LivingEntity nearestEnemy(LivingEntity owner, float reach, LivingEntity except) {
        return owner.level().getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(reach),
                        e -> e != except && isEnemy(owner, e) && e.distanceTo(owner) <= reach)
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(owner))).orElse(null);
    }

    /** Monsters, whoever is after {@code owner} or who it's after, and who hurt it or was hurt by it; never its own side. */
    public static boolean isEnemy(LivingEntity owner, LivingEntity e) {
        if (!e.isAlive() || e instanceof ArmorStand || !JutsuEffects.isTarget(owner, e) || e.isSpectator()) {
            return false;
        }
        if (e instanceof Player p && p.isCreative()) {
            return false;
        }
        if (e instanceof Enemy) {
            return true;
        }
        if (e instanceof Mob mob && mob.getTarget() == owner) {
            return true;
        }
        if (owner instanceof Mob mob && mob.getTarget() == e) {
            return true;
        }
        return owner.getLastHurtByMob() == e || owner.getLastHurtMob() == e;
    }
}
