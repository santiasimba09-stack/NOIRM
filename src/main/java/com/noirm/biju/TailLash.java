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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The cloak's tails fight (docs/WAVE_UNIQUE_RUNS.md wave 4: "tails are real moving parts, they can hit"; the owner,
 * 2026-12-15: "the tails bigger ... a better attack animation ... make it so they can also defend").
 *
 * <p>Every strike has a <b>wind-up</b> you can read (the tail coils back on every client, {@link EffectPackets.Lash})
 * and then lands, if its target is still in reach (step out and it misses). Heavier stages swing slower and hit harder.
 * On their own the tails pick:
 * <ul>
 *   <li><b>jab</b>: the nearest enemy in reach, quick;</li>
 *   <li><b>sweep</b>: three or more enemies in reach, all of them at once, a little softer;</li>
 *   <li><b>stab</b>: an enemy just past reach, a long thrust;</li>
 *   <li><b>grab</b>: now and then (Gyūki's tentacles often), lifts the enemy and throws it.</li>
 * </ul>
 * Your own melee hit on an enemy sends one heavy <b>slam</b> down on it (everyone around it takes some). Tails
 * that are winding up or striking are <b>busy</b>: only the free ones can guard you ({@link TailGuard}). Reach, damage
 * and speed grow with the tails drawn; the tails are bigger in version 2 and full mode ({@link #lengthScale}).
 * Previews ({@code /noirm cloak preview}) don't hit.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class TailLash {
    public static final float BASE_REACH = 2.4f;
    public static final float REACH_PER_TAIL = 0.25f;
    public static final float BASE_DAMAGE = 2f;
    public static final float DAMAGE_PER_TAIL = 0.6f;
    /** Ticks between strikes with one tail; each more tail takes {@link #COOLDOWN_PER_TAIL} off (to {@link #MIN_COOLDOWN}). */
    public static final int COOLDOWN = 32;
    public static final int COOLDOWN_PER_TAIL = 2;
    public static final int MIN_COOLDOWN = 12;
    public static final float KNOCKBACK = 0.55f;
    /** Ticks between your own heavy slams. */
    public static final int SLAM_COOLDOWN = 40;
    /** A slam hurts everyone this close to where it lands. */
    public static final float SLAM_RADIUS = 2f;
    /** A stab reaches this much past the tails' reach. */
    public static final float STAB_EXTRA = 1.5f;
    /** Enemies in reach for a sweep. */
    public static final int SWEEP_MIN = 3;
    /** Chance a strike is a grab (Gyūki: {@link BeastPowers#grabChance}). */
    public static final float GRAB_CHANCE = 0.1f;
    /** A strike lands if its target is still within reach plus this. */
    public static final float MISS_SLACK = 1f;

    /** What a tail does: the order is the wire format of {@link EffectPackets.Lash}. */
    public enum Kind {
        JAB(5, 1f), STAB(7, 1.3f), SWEEP(9, 0.8f), GRAB(10, 0.9f), SLAM(12, 1.8f), GUARD(0, 0f);

        /** Wind-up ticks with one tail (heavier stages add {@link #windup(int)}'s extra). */
        public final int windup;
        /** Damage as a share of {@link #damage(int)}. */
        public final float hit;

        Kind(int windup, float hit) {
            this.windup = windup;
            this.hit = hit;
        }

        /** The wind-up with {@code tails} drawn: heavier tails swing slower. */
        public int windup(int tails) {
            return this == GUARD ? 0 : windup + tails / (this == JAB || this == STAB ? 3 : 2);
        }

        public static Kind of(int ordinal) {
            Kind[] all = values();
            return all[Math.floorMod(ordinal, all.length)];
        }
    }

    /** A strike on its way: it lands at {@code at}. */
    public record Strike(Kind kind, LivingEntity target, int tail, int tails, long at, Vec3 aim) {}

    private static final Map<LivingEntity, Long> NEXT = new WeakHashMap<>();
    private static final Map<LivingEntity, Long> NEXT_SLAM = new WeakHashMap<>();
    private static final Map<LivingEntity, List<Strike>> PENDING = new WeakHashMap<>();

    private TailLash() {}

    public static float reach(int tails) {
        return BASE_REACH + REACH_PER_TAIL * tails;
    }

    /** Reach for {@code owner}'s tails as they look now: bigger tails reach further. */
    public static float reach(LivingEntity owner, int tails) {
        CloakLooks.Look look = CloakLooks.natural(owner);
        return reach(tails) * (0.5f + 0.5f * lengthScale(look.version(), look.full())) + BeastPowers.extraReach(look.beast());
    }

    public static float damage(int tails) {
        return BASE_DAMAGE + DAMAGE_PER_TAIL * tails;
    }

    public static int cooldown(int tails) {
        return Math.max(MIN_COOLDOWN, COOLDOWN - COOLDOWN_PER_TAIL * tails);
    }

    /**
     * How long the tails are, against the 0.46 cloak (the owner, 2026-12-15, "go with yours": about 1.6× in version 2
     * and full mode, a little less in version 1). The client draws them this long (client.vfx.TailRig) and the reach
     * follows it.
     */
    public static float lengthScale(int version, boolean full) {
        return full || version >= 2 ? 1.6f : 1.4f;
    }

    /** How thick, against the 0.46 cloak (client.vfx.VfxWorld). */
    public static float thickScale(int version, boolean full) {
        return full || version >= 2 ? 1.5f : 1.35f;
    }

    /** Tails that can hit right now (0: none, or only a preview). */
    public static int tails(LivingEntity owner) {
        if (CloakLooks.previewing(owner)) {
            return 0;
        }
        CloakLooks.Look look = CloakLooks.natural(owner);
        return look.cloaked() ? look.tails() : 0;
    }

    /** Strikes on their way (tails winding up or striking). */
    public static List<Strike> pending(LivingEntity owner) {
        return PENDING.getOrDefault(owner, List.of());
    }

    /** Tails not busy striking: the ones that can guard. */
    public static int freeTails(LivingEntity owner) {
        return Math.max(0, tails(owner) - pending(owner).size());
    }

    /**
     * Every other tick while {@code owner} is cloaked: strikes whose wind-up is over land, then, when the tails are
     * ready, a free tail picks the next strike. One tail always stays free to guard (with two or more drawn).
     */
    public static void tick(LivingEntity owner) {
        long now = owner.level().getGameTime();
        land(owner, now, false);
        Long next = NEXT.get(owner);
        if (next != null && now < next) {
            return;
        }
        int tails = tails(owner);
        if (tails <= 0 || tails > 1 && freeTails(owner) <= 1 || tails == 1 && freeTails(owner) == 0) {
            return;
        }
        float reach = reach(owner, tails);
        List<LivingEntity> near = enemies(owner, reach + STAB_EXTRA, null);
        if (near.isEmpty()) {
            return;
        }
        LivingEntity nearest = near.get(0);
        long inReach = near.stream().filter(e -> e.distanceTo(owner) <= reach).count();
        Kind kind;
        if (inReach >= SWEEP_MIN) {
            kind = Kind.SWEEP;
        } else if (nearest.distanceTo(owner) > reach) {
            kind = Kind.STAB;
        } else if (owner.getRandom().nextFloat() < BeastPowers.grabChance(CloakLooks.natural(owner).beast()) && nearest.getBbWidth() <= 1.4f) {
            kind = Kind.GRAB;
        } else {
            kind = Kind.JAB;
        }
        start(owner, kind, nearest, tails, nextTail(owner, tails), nearest.position().add(0, nearest.getBbHeight() * 0.5, 0));
        NEXT.put(owner, now + kind.windup(tails) + cooldown(tails));
    }

    /** The cooldowns are over (game tests, {@code /noirm cloak lash}). */
    public static void ready(LivingEntity owner) {
        NEXT.remove(owner);
        NEXT_SLAM.remove(owner);
    }

    /** Every strike on its way lands now (game tests, {@code /noirm cloak lash}). */
    public static void landAll(LivingEntity owner) {
        land(owner, owner.level().getGameTime(), true);
    }

    /** Forget every strike on its way (the cloak ended). */
    public static void cancel(LivingEntity owner) {
        PENDING.remove(owner);
    }

    /** A cloaked player's melee hit: one heavy slam comes down on the enemy (and around it). */
    @SubscribeEvent
    public static void swing(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        int tails = tails(player);
        long now = player.level().getGameTime();
        Long next = NEXT_SLAM.get(player);
        if (tails <= 0 || next != null && now < next || freeTails(player) == 0 || target.distanceTo(player) > reach(player, tails) + MISS_SLACK) {
            return;
        }
        start(player, Kind.SLAM, target, tails, nextTail(player, tails), target.position());
        NEXT_SLAM.put(player, now + Kind.SLAM.windup(tails) + SLAM_COOLDOWN);
    }

    /** A tail starts {@code kind} at {@code target}: it winds up on every client and lands later ({@link #tick}). */
    public static void start(LivingEntity owner, Kind kind, LivingEntity target, int tails, int tail, Vec3 aim) {
        int windup = kind.windup(tails);
        PENDING.computeIfAbsent(owner, o -> new ArrayList<>())
                .add(new Strike(kind, target, tail, tails, owner.level().getGameTime() + windup, aim));
        NoirmNetwork.sendToTrackingAndSelf(owner, new EffectPackets.Lash(owner.getId(), tail, aim.x, aim.y, aim.z, kind.ordinal(), windup));
    }

    /** Ticks a tail stays busy after guarding (client.vfx.TailRig draws it across the blow as long). */
    public static final int GUARD_TICKS = 8;

    /**
     * A free tail swings across a blow from {@code aim} ({@link TailGuard}): every client sees it, and the tail is busy
     * for {@link #GUARD_TICKS}. Returns false when no tail is free.
     */
    public static boolean guard(LivingEntity owner, Vec3 aim) {
        int tails = tails(owner);
        if (tails <= 0 || freeTails(owner) <= 0) {
            return false;
        }
        int tail = nextTail(owner, tails);
        PENDING.computeIfAbsent(owner, o -> new ArrayList<>())
                .add(new Strike(Kind.GUARD, owner, tail, tails, owner.level().getGameTime() + GUARD_TICKS, aim));
        NoirmNetwork.sendToTrackingAndSelf(owner, new EffectPackets.Lash(owner.getId(), tail, aim.x, aim.y, aim.z, Kind.GUARD.ordinal(), 0));
        return true;
    }

    private static int nextTail(LivingEntity owner, int tails) {
        List<Strike> busy = pending(owner);
        int start = (int) (owner.level().getGameTime() % tails);
        for (int i = 0; i < tails; i++) {
            int t = (start + i) % tails;
            if (busy.stream().noneMatch(s -> s.tail() == t)) {
                return t;
            }
        }
        return start;
    }

    private static void land(LivingEntity owner, long now, boolean all) {
        List<Strike> list = PENDING.get(owner);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (Strike strike : new ArrayList<>(list)) {
            if (all || now >= strike.at()) {
                list.remove(strike);
                land(owner, strike);
            }
        }
    }

    /** The strike lands: on its target if it's still in reach, everyone in a sweep, everyone around a slam. */
    private static void land(LivingEntity owner, Strike strike) {
        float reach = reach(owner, strike.tails());
        switch (strike.kind()) {
            case GUARD -> { } // the tail is back from guarding: nothing lands
            case SWEEP -> enemies(owner, reach, null).forEach(e -> hit(owner, e, strike));
            case SLAM -> {
                LivingEntity target = strike.target();
                Vec3 at = target.isAlive() ? target.position() : strike.aim();
                if (at.distanceTo(owner.position()) <= reach + MISS_SLACK) {
                    owner.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(SLAM_RADIUS),
                                    e -> isEnemy(owner, e) || e == target && e.isAlive())
                            .forEach(e -> hit(owner, e, strike));
                    owner.level().playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5f, 1.3f);
                }
            }
            default -> {
                LivingEntity target = strike.target();
                float limit = reach + (strike.kind() == Kind.STAB ? STAB_EXTRA : 0f) + MISS_SLACK;
                if (target.isAlive() && target.distanceTo(owner) <= limit) {
                    hit(owner, target, strike);
                }
            }
        }
    }

    private static void hit(LivingEntity owner, LivingEntity target, Strike strike) {
        DamageSource source = owner instanceof Player player ? owner.damageSources().playerAttack(player) : owner.damageSources().mobAttack(owner);
        int beast = CloakLooks.natural(owner).beast();
        com.noirm.combat.CombatSystem.techniqueHurt(target, source, damage(strike.tails()) * strike.kind().hit * BeastPowers.damage(beast));
        Vec3 away = target.position().subtract(owner.position()).multiply(1, 0, 1);
        if (away.lengthSqr() > 1.0E-4) {
            away = away.normalize();
            if (strike.kind() == Kind.GRAB) { // lifted and thrown
                target.setDeltaMovement(away.x * 1.1, 0.85, away.z * 1.1);
                target.hurtMarked = true;
            } else {
                target.knockback(KNOCKBACK * (strike.kind() == Kind.SLAM ? 1.4f : 1f) * BeastPowers.knockback(beast), -away.x, -away.z);
            }
        }
        BeastPowers.onTailHit(owner, target, beast);
        owner.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 0.6f);
    }

    /**
     * One tail strikes {@code target} at once, with no wind-up (the old lash; ninja jinchūriki and commands). Returns
     * whether it hurt.
     */
    public static boolean lash(LivingEntity owner, LivingEntity target, int tails, int tail) {
        float before = target.getHealth();
        Strike strike = new Strike(Kind.JAB, target, tail, tails, owner.level().getGameTime(), target.position());
        NoirmNetwork.sendToTrackingAndSelf(owner, new EffectPackets.Lash(owner.getId(), tail, target.getX(), target.getY(0.5), target.getZ(), Kind.JAB.ordinal(), 0));
        hit(owner, target, strike);
        return target.getHealth() < before;
    }

    /** The closest enemy of {@code owner} within {@code reach} blocks (not {@code except}). */
    public static LivingEntity nearestEnemy(LivingEntity owner, float reach, LivingEntity except) {
        List<LivingEntity> near = enemies(owner, reach, except);
        return near.isEmpty() ? null : near.get(0);
    }

    /** Enemies of {@code owner} within {@code reach} blocks, closest first. */
    public static List<LivingEntity> enemies(LivingEntity owner, float reach, LivingEntity except) {
        List<LivingEntity> near = owner.level().getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(reach),
                e -> e != except && isEnemy(owner, e) && e.distanceTo(owner) <= reach);
        near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(owner)));
        return near;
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
