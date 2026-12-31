package com.noirm.jutsu;

import com.noirm.clan.Nature;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.vfx.ink.InkPaths;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Behaviour {@code beast}: a dragon or a shark of a nature (docs/WAVE_CHAKRA_LOOKS.md). It tears out of the ground, or out of water when
 * there is some close by (then a quarter bigger and stronger, for a water beast), coils up, turns after its target and comes down on it.
 * What its head and neck pass through is hit once on the way; where it lands it bursts over {@code radius}.
 *
 * <p>JSON: {@code look} dragon or shark, {@code speed} blocks a tick, {@code range}, {@code damage} + {@code charge_damage}, {@code radius},
 * {@code knockback}, {@code posture}, {@code effect}, {@code fire_seconds}, {@code homing} how far it turns after a runner (0-1 a tick).
 */
public final class BeastTechniques {
    /** Of its damage, what the body does in passing. */
    public static final float PASSING = 0.35f;
    /** How far it looks for water to rise from, in blocks, and what that gives a water beast. */
    public static final int WATER_NEAR = 9;
    public static final float FROM_WATER = 1.25f;

    private BeastTechniques() {}

    /** {@code count} of them, one after the other from different sides, each after its own prey if there are several. */
    static void beast(JutsuContext ctx) {
        int count = Math.max(1, ctx.params().count());
        if (count == 1) {
            one(ctx, 0, JutsuBehaviors.lookTarget(ctx.caster(), ctx.params().range() > 0 ? ctx.params().range() : 32, 25));
            return;
        }
        LivingEntity seen = JutsuBehaviors.lookTarget(ctx.caster(), ctx.params().range(), 25);
        java.util.List<LivingEntity> all = new java.util.ArrayList<>(Arts.cone(ctx.caster(), ctx.caster().getEyePosition(), ctx.look(), ctx.params().range(), 50));
        all.remove(seen);
        all.sort(java.util.Comparator.comparingDouble(ctx.caster()::distanceToSqr));
        if (seen != null) {
            all.add(0, seen);
        }
        Arts.play(ctx.caster(), t -> {
            int i = (t - 1) / 4;
            if ((t - 1) % 4 == 0) {
                one(ctx, i + 1, all.isEmpty() ? null : all.get(i % all.size()));
            }
            return i + 1 >= count;
        });
    }

    private static void one(JutsuContext ctx, int nth, LivingEntity prey) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        boolean shark = "shark".equals(p.look());
        Nature nature = ctx.def().nature().orElse(null);
        InkLook look = nature == Nature.EXPLOSION ? InkLook.CLAY : InkLook.of(nature);
        double range = p.range() > 0 ? p.range() : 32;
        Vec3 pool = nature == Nature.WATER ? water(level, caster) : null;
        float better = pool == null ? 1 : FROM_WATER;
        float power = ctx.power() * better, grow = (float) Math.sqrt(Math.max(0.3f, power));
        float charge = 0.7f + 0.3f * ctx.charge(), size = Mth.clamp((0.5f + p.radius() * 0.25f) * grow * charge, 0.5f, 4.2f), radius = p.radius() * grow * charge;
        float damage = (p.damage() + p.chargeDamage() * ctx.charge()) * power;
        Vec3 side = ctx.flatLook().yRot(Mth.HALF_PI);
        Vec3 from = pool != null ? pool : ElementalBehaviors.ground(level, caster.position().subtract(ctx.flatLook().scale(1.4)).add(side.scale(nth == 0 ? caster.getRandom().nextBoolean() ? 2.2 : -2.2 : (nth % 2 == 0 ? 1 : -1) * (1.6 + nth * 1.5))));
        Vec3[] to = {(prey != null ? chest(prey) : ElementalBehaviors.aim(caster, range)).add(nth < 2 ? Vec3.ZERO : side.scale((nth % 2 == 0 ? 1 : -1) * p.radius() * 0.8))};
        int life = Mth.clamp((int) (from.distanceTo(to[0]) / Math.max(0.3f, p.speed()) / InkPaths.FLIES) + 22, 34, 76), lands = Math.round(life * InkPaths.FLIES);
        int seed = caster.getRandom().nextInt(30000), which = nth > 0 ? 40 + nth : 20 + caster.getRandom().nextInt(6);
        InkKind kind = shark ? InkKind.SHARK : InkKind.DRAGON;
        Ink.of(kind, look).at(from).to(to[0]).size(size).life(life).seed(seed).key(caster, which).send(level);
        level.playSound(null, from.x, from.y, from.z, voice(nature), SoundSource.PLAYERS, 2f, 0.6f);
        Set<LivingEntity> passed = new HashSet<>();
        int[] age = {0};
        GreatTechniques.later(now -> {
            int t = ++age[0];
            if (caster.level() != level) {
                return true;
            }
            if (prey != null && prey.isAlive() && t < lands - 3 && p.homing() > 0) {
                Vec3 turn = chest(prey).subtract(to[0]);
                double most = 0.15 + p.homing() * 5;
                to[0] = to[0].add(turn.length() > most ? turn.normalize().scale(most) : turn);
                if (t % 2 == 0) {
                    Ink.of(kind, look).at(from).to(to[0]).size(size).life(life).seed(seed).key(caster, which).send(level);
                }
            }
            float k = Math.min(1, InkPaths.head(t, life)), s = seed * 0.37f % 97f;
            Vec3 head = InkPaths.beast(from, to[0], k, t, s, size, shark), neck = InkPaths.beast(from, to[0], Math.max(0, k - 0.12f), t, s, size, shark);
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(head, neck).inflate(size * 1.1), e -> JutsuEffects.isTarget(caster, e))) {
                if (t < lands - 1 && passed.add(victim)) {
                    JutsuEffects.hit(caster, victim, damage * PASSING, p.knockback() * 0.5f, p.posture() * power * PASSING, p.fireSeconds() / 2, head.subtract(neck));
                }
            }
            if (t < lands && !level.getBlockState(net.minecraft.core.BlockPos.containing(head)).getCollisionShape(level, net.minecraft.core.BlockPos.containing(head)).isEmpty() && k > 0.45f) {
                to[0] = head;
                land(caster, level, nature, p, head, radius, damage, power);
                return true;
            }
            if (t >= lands) {
                land(caster, level, nature, p, to[0], radius, damage, power);
                return true;
            }
            return false;
        });
    }

    private static void land(LivingEntity caster, ServerLevel level, Nature nature, JutsuDefinition.Params p, Vec3 at, float radius, float damage, float power) {
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius), e -> JutsuEffects.isTarget(caster, e))) {
            double far = Math.max(0, victim.position().distanceTo(at) - victim.getBbWidth());
            if (far > radius) {
                continue;
            }
            float share = (float) Mth.clamp(1.15 - far / radius * 0.6, 0.4, 1);
            JutsuEffects.hit(caster, victim, damage * share, p.knockback(), p.posture() * power * share, p.fireSeconds(), victim.position().subtract(at).add(0, 0.4, 0));
            if (p.effectTicks() > 0) {
                JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
            }
        }
        JutsuImpacts.land(level, nature, at, new Vec3(0, -1, 0), radius, damage);
    }

    private static Vec3 chest(LivingEntity body) {
        return body.position().add(0, body.getBbHeight() * 0.5, 0);
    }

    private static net.minecraft.sounds.SoundEvent voice(Nature nature) {
        return nature == Nature.WATER ? com.noirm.sound.NoirmSounds.WATER_SURGE.get() : JutsuBehaviors.castSound(nature);
    }

    /** The top of the nearest open water around a body, or null. */
    static Vec3 water(ServerLevel level, LivingEntity caster) {
        Vec3 flood = WaterArts.flooded(level, caster.position(), WATER_NEAR);
        if (flood != null) {
            return flood;
        }
        net.minecraft.core.BlockPos feet = caster.blockPosition();
        net.minecraft.core.BlockPos best = null;
        double near = 1e9;
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(feet.offset(-WATER_NEAR, -3, -WATER_NEAR), feet.offset(WATER_NEAR, 1, WATER_NEAR))) {
            if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER) && level.getBlockState(p.above()).isAir()) {
                double d = p.distSqr(feet);
                if (d < near) {
                    near = d;
                    best = p.immutable();
                }
            }
        }
        return best == null ? null : new Vec3(best.getX() + 0.5, best.getY() + 0.9, best.getZ() + 0.5);
    }
}
