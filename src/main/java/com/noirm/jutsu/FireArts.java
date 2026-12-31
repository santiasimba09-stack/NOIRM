package com.noirm.jutsu;

import com.noirm.clan.Nature;
import com.noirm.registry.NoirmEntities;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.FireVfx;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.noirm.jutsu.Arts.*;

/** Fire Release's own ways of burning (docs/WAVE_CHAKRA_LOOKS.md): flowers, nets, running fire, camps, spirals, rolling blasts. */
final class FireArts {
    private FireArts() {}

    /**
     * Phoenix Flower: {@code count} little fireballs spat one after the other, each flung out to its own side and curving back in.
     * {@code look} nails: a shuriken burns inside each one (they go on through whoever they hit first).
     */
    static void phoenix(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        int count = Math.max(1, p.count());
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, 40, 25);
        float size = 0.85f * grow(ctx) * (p.radius() > 0 ? 1.25f : 1);
        play(caster, t -> {
            int i = (t - 1) / 2;
            if ((t - 1) % 2 != 0) {
                return false;
            }
            JutsuProjectile shot = NoirmEntities.JUTSU_PROJECTILE.get().create(level);
            if (shot != null) {
                Vec3 look = caster.getViewVector(1f), side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look);
                double g = i * 2.39996 + 0.7, wide = Math.tan(p.spread() * 0.5 * Mth.DEG_TO_RAD);
                Vec3 way = look.add(side.scale(Math.cos(g) * wide)).add(up.scale(Math.abs(Math.sin(g)) * wide * 0.8 + 0.06)).normalize(), from = mouth(caster);
                shot.setOwner(caster);
                shot.moveTo(from.x, from.y, from.z, caster.getYRot(), caster.getXRot());
                shot.configure(Nature.FIRE, size, p.damage() * ctx.power(), p.knockback(), p.posture() * ctx.power(), p.radius() * grow(ctx), p.fireSeconds());
                shot.setLook(JutsuProjectile.Look.of(p.look()));
                shot.setOnHitEffect(p.effect(), p.effectTicks());
                if (p.homing() > 0) {
                    shot.setHoming(p.homing(), prey);
                }
                shot.setDeltaMovement(way.scale(p.speed()));
                level.addFreshEntity(shot);
                show(InkKind.LINES_OUT, InkLook.FIRE, from).size(0.7).life(5).send(level);
                sound(level, from, NoirmSounds.FIRE_BURST.get(), 0.6f, 1.3f + level.random.nextFloat() * 0.3f);
            }
            return i + 1 >= count;
        });
    }

    /** A net of burning (or cutting) strings {@code radius} wide thrown ahead: it goes through everybody and holds them a moment. */
    static void net(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Nature nature = JutsuBehaviors.nature(ctx);
        Vec3 way = ctx.look(), from = hands(caster).add(way.scale(0.5));
        double range = free(caster, from, way, p.range());
        float wide = p.radius() * 2 * grow(ctx);
        int life = Math.max(6, (int) Math.round(range / Math.max(0.3, p.speed())));
        show(InkKind.NET, InkLook.of(nature), from).to(from.add(way.scale(range))).size(nature == Nature.FIRE ? 0.09 : 0.055).wide(wide).life(life).send(level);
        sound(level, from, JutsuBehaviors.castSound(nature), 1f, 1.2f);
        Set<LivingEntity> caught = new HashSet<>();
        goesOn(caster, t -> {
            double k = Math.min(1, t / (double) life), open = wide * 0.5 * Math.min(1, 0.45 + k * 1.3);
            Vec3 at = from.add(way.scale(range * k));
            for (LivingEntity victim : near(caster, at, open)) {
                Vec3 d = chest(victim).subtract(at);
                if (Math.abs(d.dot(way)) < 1.1 + victim.getBbWidth() && caught.add(victim)) {
                    hit(ctx, victim, 1, way);
                    victim.setDeltaMovement(way.scale(0.35 * p.knockback()));
                    show(InkKind.HOOP, InkLook.of(nature), victim.position().add(0, victim.getBbHeight() * 0.5, 0)).on(victim).size(victim.getBbWidth() * 0.9).wide(0.07).power(victim.getBbHeight() * 0.7f)
                            .life(Math.max(16, p.stun())).send(level);
                }
            }
            if (nature == Nature.FIRE) {
                Destruction.scorch(level, at, (float) open * 0.5f);
            } else if (t % 2 == 0) {
                Destruction.shatterFragile(level, net.minecraft.core.BlockPos.containing(at), (int) Math.ceil(open * 0.6));
            }
            if (t >= life) {
                JutsuImpacts.burst(level, nature, at, wide * 0.32f);
                return true;
            }
            return false;
        });
    }

    /**
     * Running Fire: a line of flame races over the ground to the prey, closes a ring of {@code radius} round it and stands there for
     * {@code duration} ticks. Whoever crosses the ring burns.
     */
    static void running(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, p.range(), 25);
        Vec3 start = ground(level, caster.position().add(ctx.flatLook().scale(1.2)));
        Vec3 goal = ground(level, prey != null ? prey.position() : ElementalBehaviors.aim(caster, p.range()));
        float ring = p.radius() * grow(ctx);
        double[] g = {Math.atan2(start.z - goal.z, start.x - goal.x), 0};
        Vec3[] tip = {start, goal};
        sound(level, start, NoirmSounds.FIRE_BURST.get(), 1f, 0.9f);
        Set<LivingEntity> burnt = new HashSet<>();
        play(caster, t -> {
            if (g[1] == 0) { // it runs, snaking from side to side
                Vec3 left = tip[1].subtract(tip[0]).multiply(1, 0, 1);
                if (prey != null && prey.isAlive()) {
                    tip[1] = ground(level, prey.position());
                }
                if (left.length() <= ring + p.speed()) {
                    g[0] = Math.atan2(tip[0].z - tip[1].z, tip[0].x - tip[1].x);
                    g[1] = 0.001;
                } else {
                    Vec3 way = left.normalize(), side = new Vec3(-way.z, 0, way.x);
                    tip[0] = ground(level, tip[0].add(way.scale(p.speed())).add(side.scale(Math.cos(t * 0.9) * 0.35)));
                }
            } else { // it closes the ring
                double step = p.speed() * 1.5 / ring;
                g[1] += step;
                if (prey != null && prey.isAlive()) {
                    tip[1] = tip[1].lerp(ground(level, prey.position()), 0.3);
                }
                tip[0] = ground(level, tip[1].add(Math.cos(g[0] + g[1]) * ring, 0.5, Math.sin(g[0] + g[1]) * ring));
            }
            show(InkKind.FLAMES, InkLook.FIRE, tip[0]).size(0.55).power(0.55 + Math.min(0.4, ring * 0.06)).life(24).send(level);
            for (LivingEntity victim : on(caster, tip[0], 0.9, 2.2)) {
                if (victim != prey && burnt.add(victim)) {
                    hit(ctx, victim, 0.5f, victim.position().subtract(tip[0]));
                }
            }
            if (t % 2 == 0) {
                Destruction.scorch(level, tip[0], 0.6f);
            }
            if (g[1] >= Math.PI * 2) {
                Vec3 middle = tip[1];
                show(InkKind.FLAME_RING, InkLook.FIRE, middle).size(ring).power(0.9).life(p.duration()).send(level);
                show(InkKind.SHOCK, InkLook.FIRE, middle).size(ring * 1.3).life(12).send(level);
                sound(level, middle, NoirmSounds.FIRE_ROAR.get(), 1.2f, 1f);
                fence(ctx, middle, ring, p.duration(), false);
                return true;
            }
            return t > 160;
        });
    }

    /** Burns whoever crosses a standing ring of fire; {@code guards}: it also burns up what is thrown at those inside. */
    private static void fence(JutsuContext ctx, Vec3 middle, float ring, int life, boolean guards) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Map<LivingEntity, Integer> again = new HashMap<>();
        goesOn(caster, t -> {
            for (LivingEntity victim : on(caster, middle, ring + 0.8, 3)) {
                double far = Math.hypot(victim.getX() - middle.x, victim.getZ() - middle.z);
                if (far > ring - 0.9 && again.getOrDefault(victim, 0) <= t) {
                    again.put(victim, t + 12);
                    Vec3 out = victim.position().subtract(middle).multiply(1, 0, 1).normalize();
                    hit(ctx, victim, 0.5f, guards ? out : out.scale(-1));
                }
            }
            if (guards) {
                for (Projectile thrown : level.getEntitiesOfClass(Projectile.class, new AABB(middle, middle).inflate(ring + 1), e -> e.getOwner() != caster)) {
                    double far = thrown.position().distanceTo(middle);
                    boolean stronger = thrown instanceof JutsuProjectile j && (j.nature() == Nature.WATER || j.size() > 1.6f);
                    if (Math.abs(far - ring) < 1.2 && !stronger) {
                        show(InkKind.PUFF, InkLook.SMOKE, thrown.position()).size(0.5).life(14).send(level);
                        thrown.discard();
                    }
                }
            }
            if (t % 9 == 0) {
                double g = level.random.nextDouble() * Math.PI * 2;
                Vfx.one(level, FireVfx.ember(28), middle.add(Math.cos(g) * ring, 1, Math.sin(g) * ring), new Vec3(0, 0.1, 0));
                sound(level, middle, net.minecraft.sounds.SoundEvents.FIRE_AMBIENT, 1f, 1f);
            }
            return t >= life;
        });
    }

    /** Flame Encampment: a camp of standing fire, {@code radius} round the caster. Thrown things burn up in it; enemies are pushed out. */
    static void encampment(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 middle = ground(level, caster.position());
        float ring = p.radius() * grow(ctx);
        show(InkKind.FLAME_RING, InkLook.FIRE, middle).size(ring).power(1 + ring * 0.06).life(p.duration()).send(level);
        show(InkKind.SEAL, InkLook.FIRE, middle).size(ring * 0.9).life(p.duration()).send(level);
        show(InkKind.SHOCK, InkLook.FIRE, middle).size(ring * 1.7).life(14).send(level);
        sound(level, middle, NoirmSounds.FIRE_ROAR.get(), 1.5f, 0.85f);
        for (LivingEntity victim : on(caster, middle, ring, 3)) {
            Vec3 out = victim.position().subtract(middle).multiply(1, 0, 1).normalize();
            hit(ctx, victim, 0.7f, out);
            victim.setDeltaMovement(out.scale(0.9).add(0, 0.35, 0));
            victim.hurtMarked = true;
        }
        fence(ctx, middle, ring, p.duration(), true);
    }

    /** Blast Wave Dance: fire blown out in a spiral that winds wider and wider for {@code duration} ticks, hitting every few of them. */
    static void spiral(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        InkLook look = InkLook.of(JutsuBehaviors.nature(ctx));
        float wide = p.radius() * grow(ctx);
        Vec3[] way = {ctx.look()};
        int every = 5, hits = Math.max(1, p.duration() / every);
        sound(level, mouth(caster), NoirmSounds.FIRE_ROAR.get(), 1.8f, 0.7f);
        play(caster, t -> {
            way[0] = way[0].lerp(caster.getViewVector(1f), 0.25).normalize(); // it follows the look slowly: it is heavy
            Vec3 from = mouth(caster), dir = way[0];
            double range = free(caster, from, dir, p.range());
            Vec3 end = from.add(dir.scale(range));
            if (t % 2 == 1) {
                show(InkKind.SPIRAL, look, from).to(end).size(0.5 + wide * 0.16).wide(wide).life(12).key(caster, 31).send(level);
            }
            if (t % every == 0) {
                for (LivingEntity victim : cone(caster, from, dir, range * Math.min(1, t / 9.0), Math.toDegrees(Math.atan2(wide, range)) + 6)) {
                    hit(ctx, victim, 1f / hits, dir);
                    Vec3 in = from.add(dir.scale(chest(victim).subtract(from).dot(dir))).subtract(chest(victim));
                    victim.setDeltaMovement(dir.scale(0.35).add(in.scale(0.2)).add(0, 0.1, 0)); // wound into the middle and carried along
                    victim.hurtMarked = true;
                }
                Destruction.scorch(level, end, wide * 0.7f);
            }
            if (t >= p.duration()) {
                FireVfx.blast(level, end, wide * 0.7f);
                for (LivingEntity victim : near(caster, end, wide)) {
                    hit(ctx, victim, 0.4f, victim.position().subtract(end));
                }
                return true;
            }
            return false;
        });
    }

    /** Searing Migraine: one breath becomes a row of blasts rolling ahead over the ground, each bigger than the last. */
    static void rolling(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 dir = ctx.flatLook(), side = new Vec3(-dir.z, 0, dir.x), from = caster.position();
        float grow = grow(ctx) * (0.7f + 0.3f * ctx.charge());
        int blasts = Math.max(2, p.count());
        List<Vec3> spots = new ArrayList<>();
        sound(level, mouth(caster), NoirmSounds.FIRE_ROAR.get(), 2f, 0.6f);
        Map<LivingEntity, Integer> times = new HashMap<>();
        goesOn(caster, t -> {
            if (t <= 8 && t % 2 == 1) { // the breath first
                Vec3 m = mouth(caster);
                show(InkKind.JET, InkLook.FIRE, m).to(m.add(dir.scale(5)).add(0, -0.6, 0)).size(1.7 * grow).life(6).key(caster, 32).send(level);
            }
            if (t < 5 || (t - 5) % 4 != 0) {
                return false;
            }
            int i = (t - 5) / 4;
            float k = (i + 1f) / blasts, r = p.radius() * grow * (0.45f + 0.55f * k);
            Vec3 at = ground(level, from.add(dir.scale(3 + (p.range() - 3) * k)).add(0, 1, 0)).add(0, r * 0.35, 0);
            for (int n = -1; n <= 1; n++) {
                Vec3 spot = ground(level, at.add(side.scale(n * r * 1.25)).add(0, 1, 0)).add(0, r * 0.3, 0);
                show(InkKind.BLAST, InkLook.FIRE, spot).size(r * (n == 0 ? 1 : 0.7)).life((int) (26 + r * 7)).near().send(level);
            }
            show(InkKind.FLAME_ROW, InkLook.FIRE, ground(level, at)).along(dir).size(1.4).wide(r * 4).power(0.9 + r * 0.25).life(26).near().send(level);
            Vfx.quake(level, at, Math.min(1.3f, 0.3f + r * 0.14f), r * 6);
            sound(level, at, NoirmSounds.EXPLOSION_BOOM.get(), 1.6f, 1.1f - 0.3f * k);
            for (LivingEntity victim : on(caster, at.subtract(0, r * 0.35, 0), r * 1.9, r * 1.6)) {
                int n = times.merge(victim, 1, Integer::sum);
                hit(ctx, victim, n == 1 ? 0.7f : 0.3f, dir);
                victim.setDeltaMovement(dir.scale(0.9 * p.knockback()).add(0, 0.4, 0));
                victim.hurtMarked = true;
            }
            Destruction.natureImpact(level, at, Nature.FIRE, r * 0.7f, 1.4f);
            return i + 1 >= blasts;
        });
    }

    static void breath(LivingEntity caster) {
        show(InkKind.GATHER, InkLook.FIRE, mouth(caster)).size(0.4).life(8).send((ServerLevel) caster.level());
    }
}
