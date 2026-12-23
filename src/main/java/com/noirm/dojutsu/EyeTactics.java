package com.noirm.dojutsu;

import com.noirm.ally.Tactics;
import com.noirm.bounty.NinjaClass;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.gifts.GiftRules;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuEffects;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * Which of its Mangekyō's powers a ninja uses, and when (docs/WAVE_MANGEKYO.md). Each power has its moment: Kamui and the
 * crows answer a blow or an arrow on its way, thorns stand up when someone is close, black fire and spheres are for a foe
 * at a distance, Tsukuyomi wants a foe who meets its eyes, the cord is for when it is losing. {@link #wish} says how much
 * the moment asks for a power (0: not now); Susanoo has its own mind ({@link SusanooTactics}).
 */
public final class EyeTactics {
    /** It looks for a moment this often (ticks). */
    static final int THINK = 5;
    /** Ticks between two powers, for the weakest ninja; each class above it waits {@link #REST_PER_CLASS} less. */
    static final int REST = 120, REST_PER_CLASS = 10, REST_LEAST = 45;
    /** A crew mate keeps its eyes for a foe at least this strong next to it, or for when it is hurt. */
    static final float WORTH = 0.6f;
    /** Kotoamatsukami rests a whole day in a ninja's eyes. */
    private static final String KOTO_DAY = "NoirmKotoDay";

    private static final Map<SparringNinja, Long> RESTS = BodyMaps.weak();

    private EyeTactics() {}

    /** Uses a power if the moment asks for one. True when it did (nothing else this tick). */
    public static boolean tick(SparringNinja ninja, LivingEntity target, double distance) {
        if (ninja.mangekyoLook() == 0 || (ninja.tickCount + ninja.getId()) % THINK != 0 || !CombatSystem.canAct(ninja)) {
            return false;
        }
        long now = ninja.level().getGameTime();
        if (RESTS.getOrDefault(ninja, 0L) > now || Tactics.jutsuUse(ninja) == Tactics.JutsuUse.NONE || MangekyoNpcs.spares(ninja)
                || ninja.leaderId() != null && !worthIt(ninja, target)) {
            return false;
        }
        MangekyoAbility best = null;
        float most = 0;
        for (MangekyoAbility ability : MangekyoAbility.values()) {
            if (ninja.knownJutsu().contains(ability.jutsu()) && ready(ninja, ability)) {
                float wish = wish(ninja, target, ability);
                if (wish > most) {
                    most = wish;
                    best = ability;
                }
            }
        }
        RandomSource random = ninja.getRandom();
        int rank = NinjaClass.of(ninja).ordinal();
        if (best == null || random.nextFloat() > most * (most >= 0.8f ? 0.45f + 0.09f * rank : 0.14f)) {
            return false;
        }
        if (!use(ninja, target, best)) {
            return false;
        }
        RESTS.put(ninja, now + Math.max(REST_LEAST, REST - REST_PER_CLASS * rank) + random.nextInt(40));
        return true;
    }

    private static boolean worthIt(SparringNinja ninja, LivingEntity target) {
        return ninja.getHealth() < ninja.getMaxHealth() * 0.5f || NinjaClass.power(target) >= NinjaClass.power(ninja) * WORTH || Susanoo.isActive(target);
    }

    private static boolean ready(SparringNinja ninja, MangekyoAbility ability) {
        JutsuDefinition def = JutsuData.get(ability.jutsu());
        return def != null && JutsuCaster.npcReady(ninja, ability.jutsu())
                && JutsuCaster.checkRequirements(ninja, ability.jutsu(), def) == JutsuCaster.Result.OK
                && ninja.chakra() >= JutsuCaster.cost(ninja, ability.jutsu(), def);
    }

    /** How much this moment asks for {@code ability}: 0 (not now) to about 1 (now or never). Public for tests. */
    public static float wish(SparringNinja ninja, LivingEntity target, MangekyoAbility ability) {
        double distance = ninja.distanceTo(target);
        float health = ninja.getHealth() / ninja.getMaxHealth();
        boolean sees = ninja.hasLineOfSight(target);
        boolean far = sees && distance > 5 && distance < 24;
        return switch (ability) {
            case AMATERASU -> {
                FlameShape shape = shape(ninja, target);
                yield shape == FlameShape.THORNS ? MangekyoArts.hasThorns(ninja) ? 0 : health < 0.6f || foesNear(ninja, 5) > 1 ? 0.8f : 0.45f
                        : shape == FlameShape.SPEAR ? far ? 0.65f : 0
                        : sees && distance > 3.5 && distance < 23 && !BlackFire.isBurning(target) ? 0.6f + (Susanoo.isActive(target) ? 0.2f : 0) : 0;
            }
            case KAGUTSUCHI -> 0; // a part of Amaterasu now
            case TSUKUYOMI -> sees && distance < 11 && !Mangekyo.isActive(target) && !GiftRules.blindTo(target) && MangekyoAbilities.facing(target, ninja) ? 0.75f : 0;
            case KAMUI -> MangekyoAbilities.isPhased(ninja) ? 0 : incoming(ninja) || swinging(target, ninja) ? 0.9f : sees && distance < 8 ? 0.4f + (health < 0.4f ? 0.3f : 0) : 0;
            case KOTOAMATSUKAMI -> sees && distance < 9.5 && MangekyoAbilities.facing(target, ninja) && rested(ninja) && !Mangekyo.isActive(target) ? 0.6f : 0;
            case OHIRUME -> far && MangekyoArts.spheres(ninja) < 2 ? 0.5f + 0.15f * Math.min(3, foesNear(target, ninja, 5) - 1) : 0;
            case TELEKINESIS -> sees && distance > 3 && distance < 26 ? 0.55f : 0;
            case TOKOYO -> !sees || distance > 20 || MangekyoArts.isHeld(target) ? 0 : health < 0.5f || swinging(target, ninja) ? 0.85f : 0.35f;
            case YATAGARASU -> MangekyoArts.isCrows(ninja) ? 0 : incoming(ninja) || swinging(target, ninja) ? 0.85f : distance < 6 && health < 0.6f ? 0.6f : 0;
            case YASAKANI -> !sees || distance > 18 || MangekyoArts.tied(ninja) != null ? 0 : health < 0.7f ? 0.7f : 0.3f;
            case IZANAGI -> health < 0.35f && !MangekyoAbilities.isArmed(ninja) ? 0.9f : 0;
        };
    }

    /** The shape a ninja gives its black fire now: thorns with a foe this close, a spear at one who already burns; null just burns. */
    static FlameShape shape(LivingEntity caster) {
        return caster instanceof SparringNinja ninja && ninja.getTarget() != null ? shape(ninja, ninja.getTarget()) : null;
    }

    private static FlameShape shape(SparringNinja ninja, LivingEntity target) {
        if (NinjaClass.of(ninja).ordinal() < NinjaClass.A.ordinal()) {
            return null; // only the strong have learned to shape it
        }
        return ninja.distanceTo(target) < 4 ? FlameShape.THORNS : BlackFire.isBurning(target) ? FlameShape.SPEAR : null;
    }

    private static boolean use(SparringNinja ninja, LivingEntity target, MangekyoAbility ability) {
        JutsuDefinition def = JutsuData.get(ability.jutsu());
        float cost = JutsuCaster.cost(ninja, ability.jutsu(), def);
        SusanooTactics.face(ninja, target);
        // an arrow or a blow on its way: through it, rather than at whoever sent it
        boolean through = ability == MangekyoAbility.KAMUI && (incoming(ninja) || swinging(target, ninja));
        ninja.setShiftKeyDown(through);
        boolean cast = JutsuCaster.npcCast(ninja, ability.jutsu(), charge(ninja, target, ability));
        ninja.setShiftKeyDown(false);
        if (!cast) {
            return false;
        }
        ninja.tryUseChakra(cost);
        if (ability == MangekyoAbility.KOTOAMATSUKAMI) {
            ninja.getPersistentData().putLong(KOTO_DAY, ninja.level().getDayTime() / 24000L);
        }
        return true;
    }

    /** How long it would have held the key: bigger spheres for a crowd or a strong foe. */
    private static float charge(SparringNinja ninja, LivingEntity target, MangekyoAbility ability) {
        return ability == MangekyoAbility.OHIRUME ? Mth.clamp(0.25f + 0.2f * foesNear(target, ninja, 5) + 0.3f * NinjaClass.power(target) / Math.max(1f, NinjaClass.power(ninja)), 0.3f, 1f)
                : 0.6f + 0.4f * ninja.getRandom().nextFloat();
    }

    private static boolean rested(SparringNinja ninja) {
        return !ninja.getPersistentData().contains(KOTO_DAY) || ninja.level().getDayTime() / 24000L > ninja.getPersistentData().getLong(KOTO_DAY);
    }

    /** Something flying at {@code ninja} that will be here in a moment. */
    static boolean incoming(SparringNinja ninja) {
        Vec3 middle = ninja.getBoundingBox().getCenter();
        return !ninja.level().getEntitiesOfClass(Projectile.class, ninja.getBoundingBox().inflate(9), shot -> {
            Vec3 speed = shot.getDeltaMovement();
            return speed.lengthSqr() > 0.05 && (shot.getOwner() == null || !JutsuEffects.isFriendly(ninja, shot.getOwner())) && shot.getOwner() != ninja
                    && speed.normalize().dot(middle.subtract(shot.position()).normalize()) > 0.95;
        }).isEmpty();
    }

    /** {@code foe}'s blow is on its way to {@code ninja}. */
    static boolean swinging(LivingEntity foe, SparringNinja ninja) {
        if (Susanoo.threatens(foe, ninja)) {
            return true;
        }
        CombatState state = CombatStates.getIfPresent(foe);
        return state != null && state.phase() == com.noirm.combat.CombatPhase.WINDUP && foe.distanceTo(ninja) < 4.2 && MangekyoAbilities.facing(foe, ninja);
    }

    private static int foesNear(SparringNinja ninja, double reach) {
        return foesNear(ninja, ninja, reach);
    }

    /** How many {@code ninja} would strike within {@code reach} of {@code round}. */
    private static int foesNear(LivingEntity round, SparringNinja ninja, double reach) {
        return round.level().getEntitiesOfClass(LivingEntity.class, round.getBoundingBox().inflate(reach),
                e -> e != ninja && e.isAlive() && JutsuEffects.isTarget(ninja, e) && (e == ninja.getTarget() || e instanceof Player
                        || e instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() != null)).size();
    }
}
