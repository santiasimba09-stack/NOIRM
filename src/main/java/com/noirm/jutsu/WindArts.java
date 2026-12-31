package com.noirm.jutsu;

import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import com.noirm.world.ground.Craters;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

import static com.noirm.jutsu.Arts.*;

/** Wind Release, jutsu by jutsu (docs/WAVE_CHAKRA_LOOKS.md). */
final class WindArts {
    private WindArts() {}

    /** Pressure Damage: a whole storm pressed into one breath. It bores ahead as a lying whirlwind {@code radius} wide, drags everyone along and bursts at its end. */
    static void pressure(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 way = ctx.look(), from = mouth(caster);
        double range = free(caster, from, way, p.range());
        float wide = p.radius() * 0.75f * grow(ctx) * (0.7f + 0.3f * ctx.charge());
        Set<LivingEntity> swept = new HashSet<>();
        sound(level, from, NoirmSounds.WIND_GUST.get(), 2.4f, 0.5f);
        Vfx.quake(level, from, 0.6f, 24);
        show(InkKind.LINES_IN, InkLook.WIND, from).size(3).life(7).send(level);
        play(caster, t -> {
            double k = Math.min(range, Math.max(1.5, (t - 4) * p.speed() * 1.4));
            if (t < 5) {
                return false; // breathed in
            }
            Vec3 tip = from.add(way.scale(k));
            show(InkKind.SPIRAL, InkLook.WIND, from).to(tip).size(wide * 0.3).wide(wide).life(5).key(caster, 11).send(level);
            if (t % 3 == 0) {
                show(InkKind.RINGS, InkLook.WIND, from.add(way.scale(k * 0.6))).along(way).size(wide * 1.5).wide(wide * 0.7).life(8).send(level);
                show(InkKind.SKIRT, InkLook.SMOKE, ground(level, tip)).size(wide * 1.1).wide(1).life(20).send(level);
                sound(level, tip, NoirmSounds.WIND_GUST.get(), 1.6f, 0.7f);
            }
            for (LivingEntity victim : cone(caster, from, way, k + 1, 90)) {
                double along = chest(victim).subtract(from).dot(way), off = chest(victim).subtract(from.add(way.scale(along))).length();
                if (off > wide + 0.4) {
                    continue;
                }
                if (swept.add(victim)) {
                    hit(ctx, victim, 0.5f, way);
                }
                victim.setDeltaMovement(way.scale(p.speed() * 1.1).add(0, 0.1, 0));
                victim.hurtMarked = true;
            }
            Destruction.shatterFragile(level, BlockPos.containing(tip), (int) Math.ceil(wide));
            if (k < range || t < 16) {
                return false;
            }
            show(InkKind.BLAST, InkLook.WIND, tip).size(wide * 1.5).life(26).send(level);
            show(InkKind.SHOCK, InkLook.WIND, ground(level, tip)).size(wide * 3).life(16).send(level);
            for (LivingEntity victim : near(caster, tip, wide * 1.6)) {
                hit(ctx, victim, 0.7f, chest(victim).subtract(tip).add(way.scale(2)));
            }
            Craters.dig(level, ground(level, tip), wide * 0.7f, ctx.power(), Craters.Kind.SLAM);
            sound(level, tip, NoirmSounds.EXPLOSION_BOOM.get(), 2f, 0.7f);
            Vfx.quake(level, tip, 0.9f, 28);
            return true;
        });
    }

    /** Dust Cloud: a gust close over the ground throws up everything loose. Whoever is in it is blind and hits at nothing. */
    static void dust(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 way = ctx.flatLook(), feet = caster.position(), side = new Vec3(-way.z, 0, way.x);
        float grow = grow(ctx);
        sound(level, feet, NoirmSounds.WIND_GUST.get(), 1.3f, 0.9f);
        show(InkKind.JET, InkLook.WIND, feet.add(0, 0.5, 0)).to(feet.add(way.scale(p.range())).add(0, 0.6, 0)).size(1.6 * grow).life(7).send(level);
        goesOn(caster, t -> {
            double k = t * 1.3;
            if (t % 2 == 1) {
                Vec3 at = ground(level, feet.add(way.scale(k)).add(side.scale(((t / 2) % 2 == 0 ? 1 : -1) * k * 0.16)));
                show(InkKind.PUFF, InkLook.SAND, at.add(0, 0.5, 0)).size((1.1 + k * 0.17) * grow).life(56).send(level);
            }
            for (LivingEntity victim : cone(caster, feet.add(0, 0.8, 0), way, Math.min(k + 1.5, p.range()), p.radius())) {
                if (t % 4 == 0) {
                    JutsuEffects.applyEffects(victim, "blindness:0,slowness:1", 60);
                }
                if (t == 4 || t == 8) {
                    hit(ctx, victim, 0.5f, way);
                }
            }
            return k >= p.range();
        });
    }

    /** Drilling Air Bullet: a ball of air as big as a house pillar, turning on itself. It goes through people, trees' leaves and glass and bursts on what stops it. */
    static void drill(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 way = ctx.look(), from = mouth(caster);
        double range = free(caster, from, way, p.range());
        float big = p.radius() * grow(ctx) * (0.65f + 0.35f * ctx.charge());
        Set<LivingEntity> drilled = new HashSet<>();
        sound(level, from, NoirmSounds.WIND_GUST.get(), 1.6f, 0.75f);
        show(InkKind.FLASH, InkLook.WIND, from).size(big * 0.8).life(6).send(level);
        goesOn(caster, t -> {
            double k = Math.min(range, t * p.speed());
            Vec3 tip = from.add(way.scale(k)), tail = from.add(way.scale(Math.max(0, k - big * 3.2)));
            show(InkKind.SPIRAL, InkLook.WIND, tail).to(tip).size(big * 0.36).wide(big * 0.85).life(4).key(caster, 12).send(level);
            show(InkKind.BALL, InkLook.WIND, tip).size(big * 0.72).life(3).key(caster, 13).send(level);
            if (t % 2 == 0) {
                show(InkKind.RINGS, InkLook.WIND, tip).along(way).size(big * 1.7).wide(big * 0.6).life(7).send(level);
            }
            for (LivingEntity victim : near(caster, tip, big)) {
                if (drilled.add(victim)) {
                    hit(ctx, victim, 1, way);
                    show(InkKind.DRILL, InkLook.WIND, chest(victim)).along(way).size(1.1).life(9).send(level);
                }
            }
            Destruction.shatterFragile(level, BlockPos.containing(tip), (int) Math.ceil(big));
            if (k < range) {
                return false;
            }
            show(InkKind.BLAST, InkLook.WIND, tip).size(big * 1.35).life(22).send(level);
            for (LivingEntity victim : near(caster, tip, big * 1.7)) {
                if (!drilled.contains(victim)) {
                    hit(ctx, victim, 0.6f, chest(victim).subtract(tip));
                }
            }
            if (range < p.range() - 0.1) {
                Craters.dig(level, tip, big * 0.7f, ctx.power(), Craters.Kind.SLAM);
            }
            sound(level, tip, NoirmSounds.EXPLOSION_BOOM.get(), 1.4f, 1f);
            return true;
        });
    }

    /** Great Sickle Weasel: three sweeps, each one a wind full of blades that picks its prey up and cuts it in the air. */
    static void weasel(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        float grow = grow(ctx);
        play(caster, t -> {
            int sweep = (t - 1) / 7, step = (t - 1) % 7;
            Vec3 way = caster.getViewVector(1f), from = chest(caster).add(way), side = way.cross(new Vec3(0, 1, 0)).normalize();
            if (step == 0) {
                sound(level, from, NoirmSounds.WIND_GUST.get(), 1.8f, 0.8f + sweep * 0.12f);
                sound(level, from, NoirmSounds.SWING_HEAVY.get(), 1.2f, 0.8f);
                show(InkKind.JET, InkLook.WIND, from).to(from.add(way.scale(p.range()))).size(3.4 * grow).life(8).send(level);
                for (int i = 0; i < 5; i++) {
                    Vec3 d = way.yRot((float) ((i - 2) * 0.2 + (sweep - 1) * 0.06)).add(0, (i % 2) * 0.12, 0).normalize();
                    show(InkKind.BLADE, InkLook.WIND, from.add(side.scale((2 - i) * -0.4))).to(from.add(d.scale(free(caster, from, d, p.range())))).wide((2.6 + (i % 2)) * grow).life(9 + i % 3).send(level);
                }
                show(InkKind.SKIRT, InkLook.SMOKE, ground(level, caster.position())).size(3 * grow).wide(1).life(20).send(level);
            }
            if (step == 3) {
                for (LivingEntity victim : cone(caster, from, way, p.range(), p.spread() * 0.5)) {
                    victim.invulnerableTime = 0;
                    hit(ctx, victim, 1, way);
                    victim.setDeltaMovement(way.x * 0.25, sweep < 2 ? 0.62 : 0.3, way.z * 0.25);
                    victim.hurtMarked = true;
                    Vec3 c = chest(victim), a = new Vec3(caster.getRandom().nextGaussian(), caster.getRandom().nextGaussian(), caster.getRandom().nextGaussian()).normalize().scale(1.2);
                    show(InkKind.CUT, InkLook.WIND, c.subtract(a)).to(c.add(a)).size(0.35).life(8).send(level);
                    show(InkKind.WHIRL, InkLook.WIND, victim.position()).size(victim.getBbHeight() * 1.6).wide(victim.getBbWidth() * 1.6).life(12).send(level);
                }
                Destruction.shatterFragile(level, BlockPos.containing(from.add(way.scale(p.range() * 0.5))), 3);
            }
            return sweep >= 2 && step >= 4;
        });
    }

    /**
     * Rasenshuriken: raised over the head, thrown, it flies flat, turning after its prey a little, and opens into a ball of a thousand tiny
     * blades that cuts for two seconds.
     */
    static void rasenshuriken(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 18);
        ServerLevel level = ctx.level();
        float big = 2.1f * grow(ctx) * (0.75f + 0.25f * ctx.charge()), open = p.radius() * grow(ctx) * (0.75f + 0.25f * ctx.charge());
        Vec3[] at = {null, null};
        int[] opened = {0};
        sound(level, caster.position(), NoirmSounds.WIND_GUST.get(), 2f, 1.4f);
        play(caster, t -> {
            if (t <= 12) { // held up, screaming
                Vec3 up = caster.position().add(0, caster.getBbHeight() + 0.7 + big * 0.12, 0).add(caster.getViewVector(1f).scale(0.25));
                show(InkKind.STAR, InkLook.WIND, up).to(up.add(caster.getViewVector(1f).scale(-0.35)).add(0, 1, 0)).size(big * Math.min(1, t / 7.0)).life(4).key(caster, 14).send(level);
                if (t % 4 == 1) {
                    show(InkKind.SKIRT, InkLook.SMOKE, ground(level, caster.position())).size(2.6).wide(0.8).life(18).send(level);
                    sound(level, up, NoirmSounds.WIND_GUST.get(), 1.4f, 1.5f + t * 0.03f);
                }
                at[0] = up;
                return false;
            }
            if (opened[0] == 0) {
                if (at[1] == null) {
                    Vec3 aim = prey != null && prey.isAlive() ? chest(prey) : caster.getEyePosition().add(caster.getViewVector(1f).scale(p.range()));
                    at[1] = aim.subtract(at[0]).normalize();
                    sound(level, at[0], NoirmSounds.SWING_HEAVY.get(), 2f, 0.6f);
                }
                if (prey != null && prey.isAlive()) {
                    at[1] = at[1].lerp(chest(prey).subtract(at[0]).normalize(), p.homing()).normalize();
                }
                Vec3 next = at[0].add(at[1].scale(p.speed()));
                boolean stop = free(caster, at[0], at[1], p.speed() + 0.6) < p.speed() + 0.5 || !near(caster, next, big * 0.5).isEmpty() || (t - 12) * p.speed() >= p.range();
                at[0] = next;
                show(InkKind.STAR, InkLook.WIND, next).to(next.add(at[1].cross(new Vec3(0, 0.4, 0))).add(0, 1, 0)).size(big).life(4).key(caster, 14).send(level);
                show(InkKind.LINES_OUT, InkLook.WIND, next).size(big * 0.8).life(5).near().send(level);
                if (stop) {
                    opened[0] = t;
                    show(InkKind.FLASH, InkLook.CHAKRA, next).size(open * 0.9).life(7).send(level);
                    show(InkKind.SHOCK, InkLook.WIND, ground(level, next)).size(open * 2.4).life(18).send(level);
                    sound(level, next, NoirmSounds.EXPLOSION_BOOM.get(), 3f, 0.8f);
                    Vfx.quake(level, next, 1.1f, open * 7);
                }
                return false;
            }
            int age = t - opened[0];
            Vec3 c = at[0];
            show(InkKind.SLICES, InkLook.WIND, c).size(open * Math.min(1, age / 6.0)).life(5).key(caster, 15).send(level);
            for (LivingEntity victim : near(caster, c, open)) {
                victim.setDeltaMovement(c.subtract(chest(victim)).scale(0.14));
                victim.hurtMarked = true;
                victim.fallDistance = 0;
                com.noirm.combat.CombatSystem.stun(victim, 4);
                if (age % 4 == 0) {
                    victim.invulnerableTime = 0;
                    JutsuEffects.hit(caster, victim, (p.damage() + p.chargeDamage() * ctx.charge()) * ctx.power() / 10, 0, p.posture() * 0.1f, 0, Vec3.ZERO);
                }
            }
            if (age % 5 == 0) {
                sound(level, c, NoirmSounds.WIND_GUST.get(), 2f, 1.3f + level.random.nextFloat() * 0.4f);
                Destruction.shatterFragile(level, BlockPos.containing(c), (int) Math.ceil(open));
            }
            if (age < p.duration()) {
                return false;
            }
            Craters.dig(level, ground(level, c), open * 0.8f, ctx.power() * 1.6f, Craters.Kind.SLAM);
            show(InkKind.BLAST, InkLook.WIND, c).size(open).life(28).send(level);
            for (LivingEntity victim : near(caster, c, open * 1.1)) {
                hit(ctx, victim, 0.15f, chest(victim).subtract(c).add(0, 0.6, 0));
            }
            return true;
        });
    }
}
