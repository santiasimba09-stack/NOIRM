package com.noirm.dojutsu;

import com.noirm.bounty.NinjaClass;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.Struggle;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * How a ninja fights when a Susanoo stands on the field (docs/WAVE_MANGEKYO.md). Inside its own, it uses the giant's
 * reach: the fists and the blade up close, the weapon's art from afar, a grab against a guard. Facing one without
 * having one, it raises its own if it can; otherwise it stays out of the arms' reach, throws jutsu, steps out of a blow
 * it sees coming and runs in only while the giant draws back from a miss.
 */
public final class SusanooTactics {
    /** What the fight goal does after this: go on as always, nothing more this tick, or only think of a jutsu. */
    public enum Answer { NONE, DONE, JUTSU }

    /** Past the arms' reach: a ninja without a giant keeps between these; a much weaker one further still. */
    static final double KEEP_MIN = 2, KEEP_MAX = 6, AFRAID = 5;
    /** It runs in while the giant is drawing back, from no further past its reach than this. */
    static final double RUSH = 4;

    private static final class Mind {
        long nextBlow;
        long nextArt;
        long nextLeap;
        long guardUntil;
        long rushUntil;
        int side = 1;
        boolean dodged;
    }

    private static final Map<SparringNinja, Mind> MINDS = BodyMaps.weak();

    private SusanooTactics() {}

    public static Answer tick(SparringNinja ninja, LivingEntity target, double distance) {
        boolean mine = Susanoo.stage(ninja) >= 2 && !Susanoo.isWorn(ninja), theirs = Susanoo.stage(target) >= 2 && !Susanoo.isWorn(target);
        if (!mine && !theirs) {
            return Answer.NONE;
        }
        Mind mind = MINDS.computeIfAbsent(ninja, n -> new Mind());
        return mine ? giant(ninja, target, distance, mind, theirs) : against(ninja, target, distance, mind);
    }

    // ---------------------------------------------------------------- inside its own

    private static Answer giant(SparringNinja ninja, LivingEntity target, double distance, Mind mind, boolean theirs) {
        long now = ninja.level().getGameTime();
        RandomSource random = ninja.getRandom();
        if (Struggle.isStruggling(ninja)) {
            ninja.getNavigation().stop();
            return Answer.DONE;
        }
        if (mind.guardUntil > 0 && now >= mind.guardUntil) {
            CombatSystem.setGuard(ninja, false);
            mind.guardUntil = 0;
        }
        double reach = Susanoo.reach(ninja) * 0.85;
        if (distance > reach) {
            ninja.getNavigation().moveTo(target, 1.15);
        } else {
            ninja.getNavigation().stop();
        }
        if (Susanoo.otherArms(ninja) != null && random.nextInt(260) == 0) {
            Susanoo.change(ninja);
        }
        if (Susanoo.stage(ninja) >= Susanoo.WARRIOR && ninja.onGround() && now >= mind.nextLeap && distance > 5 && distance < reach * 2.4
                && Susanoo.landsIn(ninja) < 0 && random.nextInt(50) == 0) { // it comes down on them
            face(ninja, target);
            Vec3 to = target.position().subtract(ninja.position()).multiply(1, 0, 1);
            ninja.getJumpControl().jump();
            ninja.setDeltaMovement(to.scale(Math.min(1.4, distance * 0.055) / Math.max(0.1, to.length())).add(0, 0.62 + SusanooBody.LEAP[Susanoo.stage(ninja)], 0));
            ninja.hurtMarked = true;
            mind.nextLeap = now + 160 + random.nextInt(120);
            return Answer.DONE;
        }
        if (Susanoo.held(ninja) != null) {
            if (random.nextInt(24) == 0) {
                Susanoo.strike(ninja, AttackInput.LIGHT); // thrown
            }
            return Answer.DONE;
        }
        if (now >= mind.nextArt && distance > 5 && distance < 30 + reach && random.nextInt(24) == 0 && ninja.hasLineOfSight(target)) {
            face(ninja, target);
            if (Susanoo.art(ninja)) {
                mind.nextArt = now + Susanoo.ART_COOLDOWN + 40 + random.nextInt(60);
                mind.nextBlow = now + 26;
                return Answer.DONE;
            }
        }
        if (theirs && Susanoo.threatens(target, ninja) && mind.guardUntil == 0) {
            if (now >= mind.nextBlow && random.nextFloat() < 0.35f) {
                blow(ninja, target, AttackInput.HEAVY, mind, now); // meet it: the weapons may lock
                return Answer.DONE;
            }
            if (random.nextFloat() < 0.12f) {
                CombatSystem.setGuard(ninja, true);
                mind.guardUntil = now + 14;
                return Answer.DONE;
            }
        }
        if (distance <= reach + 0.6 && now >= mind.nextBlow && mind.guardUntil == 0) {
            CombatState state = CombatStates.getIfPresent(target);
            boolean guarded = state != null && state.isGuarding();
            float roll = random.nextFloat();
            blow(ninja, target, guarded && roll < 0.45f || roll < 0.08f ? AttackInput.GRAB : roll < 0.38f ? AttackInput.HEAVY : AttackInput.LIGHT, mind, now);
        }
        return Answer.DONE;
    }

    private static void blow(SparringNinja ninja, LivingEntity target, AttackInput input, Mind mind, long now) {
        face(ninja, target);
        Susanoo.strike(ninja, input);
        mind.nextBlow = now + (input == AttackInput.LIGHT ? 17 : 27) + ninja.getRandom().nextInt(14);
    }

    // ---------------------------------------------------------------- facing one

    private static Answer against(SparringNinja ninja, LivingEntity target, double distance, Mind mind) {
        long now = ninja.level().getGameTime();
        RandomSource random = ninja.getRandom();
        if (random.nextInt(12) == 0 && raise(ninja)) {
            return Answer.DONE; // a giant answers a giant
        }
        int rank = NinjaClass.of(ninja).ordinal();
        if (Susanoo.threatens(target, ninja)) {
            if (!mind.dodged && Susanoo.landsIn(target) <= 4) {
                mind.dodged = true; // one try for each blow
                if (random.nextFloat() < 0.25f + 0.13f * rank) {
                    CombatSystem.setGuard(ninja, false);
                    CombatSystem.requestDodge(ninja, distance < 4 ? -1f : 0f, distance < 4 ? 0f : mind.side);
                }
            }
        } else {
            mind.dodged = false;
        }
        double far = Math.max(8, Susanoo.reach(target));
        float nerve = NinjaClass.power(ninja) / Math.max(1f, NinjaClass.power(target));
        boolean brave = nerve > 0.45f;
        if (brave && mind.rushUntil < now && Susanoo.isSpent(target) && distance < far + RUSH && random.nextInt(4) == 0) {
            mind.rushUntil = now + 34; // it missed: in, one blow, and out again
        }
        if (mind.rushUntil >= now) {
            if (distance > 2.9) {
                ninja.getNavigation().moveTo(target, 1.6);
            } else {
                ninja.getNavigation().stop();
                if (CombatSystem.requestAttack(ninja, AttackInput.HEAVY)) {
                    mind.rushUntil = now + 8;
                }
            }
            return Answer.DONE;
        }
        double extra = far + (brave ? 0 : AFRAID);
        if (random.nextInt(70) == 0) {
            mind.side = -mind.side;
        }
        if (distance < KEEP_MIN + extra) {
            Vec3 away = ninja.position().subtract(target.position()).multiply(1, 0, 1).normalize();
            Vec3 to = ninja.position().add(away.scale(5)).add(away.yRot(Mth.HALF_PI).scale(2.5 * mind.side));
            ninja.getNavigation().moveTo(to.x, to.y, to.z, 1.3);
        } else if (distance > KEEP_MAX + extra) {
            ninja.getNavigation().moveTo(target, 1.0);
        } else {
            ninja.getNavigation().stop();
            ninja.getMoveControl().strafe(0f, 0.45f * mind.side);
        }
        return Answer.JUTSU;
    }

    /** Raises its own, if it has the eyes, the chakra and the nerve left for it. */
    static boolean raise(SparringNinja ninja) {
        JutsuDefinition def = JutsuData.get(Mangekyo.SUSANOO);
        if (def == null || Susanoo.isActive(ninja) || Susanoo.earned(ninja) < 1 || !ninja.knownJutsu().contains(Mangekyo.SUSANOO) || !Mangekyo.canUse(ninja, null)
                || !SusanooRoom.fits(ninja, 2) || !CombatSystem.canAct(ninja) || !JutsuCaster.npcReady(ninja, Mangekyo.SUSANOO)
                || JutsuCaster.checkRequirements(ninja, Mangekyo.SUSANOO, def) != JutsuCaster.Result.OK) {
            return false;
        }
        float cost = JutsuCaster.cost(ninja, Mangekyo.SUSANOO, def);
        return ninja.chakra() >= cost && JutsuCaster.npcCast(ninja, Mangekyo.SUSANOO, 1f) && ninja.tryUseChakra(cost);
    }

    static void face(SparringNinja ninja, LivingEntity target) {
        Vec3 to = target.getBoundingBox().getCenter().subtract(ninja.getEyePosition());
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        ninja.setYRot(yaw);
        ninja.setYHeadRot(yaw);
        ninja.setXRot((float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG));
    }
}
