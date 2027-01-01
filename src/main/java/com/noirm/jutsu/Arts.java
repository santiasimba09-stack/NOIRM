package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.function.IntPredicate;

/** What the jutsu of the five natures share (docs/WAVE_CHAKRA_LOOKS.md): playing out over ticks, who stands in it, where it goes. */
final class Arts {
    private Arts() {}

    /** Plays out tick by tick: {@code step} gets 1, 2, 3… and says when it is done. Ends by itself when the caster is gone. */
    static void play(LivingEntity caster, IntPredicate step) {
        ServerLevel level = (ServerLevel) caster.level();
        int[] t = {0};
        GreatTechniques.later(now -> !caster.isAlive() || caster.level() != level || step.test(++t[0]));
    }

    /** Plays out even if the caster falls: what lies on the ground, what already flies. */
    static void goesOn(LivingEntity caster, IntPredicate step) {
        ServerLevel level = (ServerLevel) caster.level();
        int[] t = {0};
        GreatTechniques.later(now -> caster.level() != level || step.test(++t[0]));
    }

    /** How a jutsu's size follows its power. */
    static float grow(JutsuContext ctx) {
        return (float) Math.sqrt(Math.max(0.4f, ctx.power()));
    }

    static Vec3 chest(LivingEntity body) {
        return body.position().add(0, body.getBbHeight() * 0.55, 0);
    }

    static Vec3 mouth(LivingEntity body) {
        return body.getEyePosition().add(body.getViewVector(1f).scale(0.55)).add(0, -0.15, 0);
    }

    static Vec3 hands(LivingEntity body) {
        return body.position().add(0, body.getBbHeight() * 0.68, 0).add(body.getViewVector(1f).scale(0.7));
    }

    /** Enemies whose middle is within {@code radius} of a point. */
    static List<LivingEntity> near(LivingEntity caster, Vec3 at, double radius) {
        return caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius + 2), e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator()
                && chest(e).distanceTo(at) <= radius + e.getBbWidth() * 0.6);
    }

    /** Enemies standing within {@code radius} on the ground round a point, up to {@code height} over it. */
    static List<LivingEntity> on(LivingEntity caster, Vec3 at, double radius, double height) {
        return caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(at.x - radius, at.y - 1.5, at.z - radius, at.x + radius, at.y + height, at.z + radius),
                e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && Math.hypot(e.getX() - at.x, e.getZ() - at.z) <= radius + e.getBbWidth() * 0.5);
    }

    /** Enemies in a cone from the caster's mouth, {@code half} degrees to each side. */
    static List<LivingEntity> cone(LivingEntity caster, Vec3 from, Vec3 way, double range, double half) {
        double least = Math.cos(half * Mth.DEG_TO_RAD);
        return caster.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(range + 2), e -> {
            if (!JutsuEffects.isTarget(caster, e) || !e.isAlive() || e.isSpectator()) {
                return false;
            }
            Vec3 d = chest(e).subtract(from);
            double far = d.length();
            return far <= range + e.getBbWidth() && (far < 1.6 || d.normalize().dot(way) >= least);
        });
    }

    /** The one looked at, else the nearest enemy within {@code range}, or null. */
    static LivingEntity prey(LivingEntity caster, double range) {
        LivingEntity seen = JutsuBehaviors.lookTarget(caster, range, 25);
        return seen != null ? seen : near(caster, chest(caster), range).stream().filter(caster::hasLineOfSight).min(Comparator.comparingDouble(caster::distanceToSqr)).orElse(null);
    }

    /** A wall, a pillar, a boulder stands in its way and is not too big: it opens round it and comes together again behind. */
    static void parts(ServerLevel level, Vec3 at, Vec3 way, InkLook look, double thick) {
        Vec3 flat = way.multiply(1, 0, 1);
        if (flat.lengthSqr() < 0.04) {
            return;
        }
        flat = flat.normalize();
        Vec3 side = new Vec3(-flat.z, 0, flat.x), in = at.add(flat.scale(0.7));
        if (!solid(level, in) || !solid(level, in.add(0, 1, 0))) {
            return;
        }
        int left = 0, right = 0, up = 1;
        while (left < 5 && solid(level, in.add(side.scale(-left - 1)))) {
            left++;
        }
        while (right < 5 && solid(level, in.add(side.scale(right + 1)))) {
            right++;
        }
        while (up < 6 && solid(level, in.add(0, up + 1, 0))) {
            up++;
        }
        if (left >= 5 && right >= 5 && up >= 6) {
            return;
        }
        double wide = (left + right + 1) / 2.0;
        show(InkKind.SPLIT, look, in.add(side.scale((right - left) / 2.0))).along(way).size(Math.min(Math.max(wide, up * 0.6), 5) + 0.7).wide(thick).life(20).send(level);
    }

    /** How far a straight way is free. */
    static double free(LivingEntity caster, Vec3 from, Vec3 way, double range) {
        HitResult hit = caster.level().clip(new ClipContext(from, from.add(way.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? range : hit.getLocation().distanceTo(from);
    }

    static Vec3 ground(ServerLevel level, Vec3 at) {
        return ElementalBehaviors.ground(level, at);
    }

    static boolean solid(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** One hit with everything the jutsu's file says, {@code share} of its damage. */
    static void hit(JutsuContext ctx, LivingEntity victim, float share, Vec3 way) {
        JutsuDefinition.Params p = ctx.params();
        JutsuEffects.hit(ctx.caster(), victim, (p.damage() + p.chargeDamage() * ctx.charge()) * ctx.power() * share, p.knockback(), p.posture() * ctx.power() * share, p.fireSeconds(), way);
        if (p.effectTicks() > 0) {
            JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
        }
        if (p.stun() > 0) {
            CombatSystem.stun(victim, p.stun());
        }
    }

    static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    static Ink show(InkKind kind, InkLook look, Vec3 at) {
        return Ink.of(kind, look).at(at);
    }
}
