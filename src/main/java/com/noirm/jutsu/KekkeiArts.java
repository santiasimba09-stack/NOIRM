package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.registry.NoirmBlocks;
import com.noirm.registry.NoirmEntities;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.noirm.jutsu.Arts.*;

/** The combined natures' own jutsu of the looks wave (docs/WAVE_CHAKRA_LOOKS.md); wood has {@link WoodArts}. */
final class KekkeiArts {
    /** What a jutsu thrown back by the magma wall keeps of its speed. */
    private static final double THROWN_BACK = 0.9;

    private KekkeiArts() {}

    // ------------------------------------------------------------------ shared

    /** Whoever the Particle Style touched goes blank, then comes apart. */
    static void unmake(LivingEntity victim, int ticks) {
        show(InkKind.UNMAKE, InkLook.DUST, Vec3.ZERO).on(victim).size(victim.getBbWidth()).wide(victim.getBbHeight()).life(ticks).send(victim.level());
    }

    /** Closes something round a body for {@code ticks}; ice bursts at the end. */
    static void encase(LivingEntity caster, LivingEntity victim, InkLook look, int ticks) {
        ServerLevel level = (ServerLevel) caster.level();
        goesOn(caster, t -> {
            if (!victim.isAlive() || t > ticks) {
                show(look == InkLook.ICE ? InkKind.SLIVERS : InkKind.STONES, look, chest(victim)).size(victim.getBbHeight() * 0.7).life(22).near().send(level);
                sound(level, victim.position(), look == InkLook.ICE ? NoirmSounds.ICE_SHATTER.get() : NoirmSounds.EARTH_CRACK.get(), 1.2f, 1f);
                return true;
            }
            if (t % 5 == 1) {
                show(InkKind.ENCASE, look, Vec3.ZERO).on(victim).size(victim.getBbWidth() * 0.75).wide(victim.getBbHeight()).life(7).key(victim, 23).seed(victim.getId() * 17).send(level);
            }
            return false;
        });
    }

    /** Where a lance hangs while it grows: over the right shoulder, a little ahead. */
    static Vec3 beside(LivingEntity caster) {
        Vec3 flat = Vec3.directionFromRotation(0, caster.getYRot()), side = new Vec3(-flat.z, 0, flat.x);
        return caster.position().add(0, caster.getBbHeight() + 0.35, 0).add(side.scale(0.9)).add(flat.scale(0.5));
    }

    private static boolean noTarget(LivingEntity caster, LivingEntity prey) {
        if (prey == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
        }
        return prey == null;
    }

    private static int held(JutsuContext ctx) {
        return Math.round(ctx.params().stun() * Math.min(1.5f, ctx.power()));
    }

    private static void still(LivingEntity victim, int ticks) {
        CombatSystem.stun(victim, ticks);
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, false));
        victim.setDeltaMovement(Vec3.ZERO);
        victim.hurtMarked = true;
    }

    /** Raises real blocks nobody sees, for a drawn wall of {@code look}. */
    private static void raise(JutsuContext ctx, InkLook look, net.minecraft.world.level.block.Block made) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Direction facing = Direction.fromYRot(caster.getYRot()), side = facing.getClockWise();
        BlockPos center = caster.blockPosition().relative(facing, 3);
        int half = Math.max(1, Math.round(p.radius())), tall = Math.max(3, p.count());
        List<BlockPos> stands = new ArrayList<>();
        for (int w = -half; w <= half; w++) {
            for (int h = 0; h < tall; h++) {
                BlockPos pos = center.relative(side, w).above(h);
                if (level.getBlockState(pos).canBeReplaced() && level.getEntities(null, new AABB(pos)).isEmpty() && WoodArts.set(level, pos, made, p.duration() + 4)) {
                    stands.add(pos.immutable());
                }
            }
        }
        Vec3 foot = Vec3.atBottomCenterOf(center);
        EarthArts.slabs(caster, foot, Vec3.atLowerCornerOf(facing.getNormal()), half * 2 + 1.8f, tall + 0.9f, stands, p.duration(), look, made);
        show(InkKind.SKIRT, look == InkLook.ICE ? InkLook.WHITE : InkLook.SMOKE, foot).size(half * 1.3).wide(1).life(24).send(level);
        Vfx.quake(level, foot, 0.5f, 14);
    }

    // ------------------------------------------------------------------ ice

    /** The lance that grew beside the caster goes: one long true spear of ice. */
    static void iceLance(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        JutsuProjectile shot = NoirmEntities.JUTSU_PROJECTILE.get().create(level);
        if (shot == null) {
            return;
        }
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, 40, 8);
        Vec3 start = beside(caster), aim = prey != null ? chest(prey) : caster.getEyePosition().add(ctx.look().scale(30)), way = aim.subtract(start).normalize();
        float size = (0.35f + 0.5f * ctx.charge()) * grow(ctx);
        shot.setOwner(caster);
        shot.moveTo(start.x, start.y, start.z, caster.getYRot(), caster.getXRot());
        shot.configure(com.noirm.clan.Nature.ICE, size, (p.damage() + p.chargeDamage() * ctx.charge()) * ctx.power(), p.knockback(), p.posture() * ctx.power(), p.radius() * ctx.charge(), 0);
        shot.setOnHitEffect(p.effect(), p.effectTicks());
        shot.setLook(JutsuProjectile.Look.LANCE);
        shot.setDeltaMovement(way.scale(p.speed()));
        level.addFreshEntity(shot);
        show(InkKind.RINGS, InkLook.ICE, start).along(way).size(0.6 + size).wide(0.3).life(8).send(level);
        sound(level, start, NoirmSounds.ICE_SHATTER.get(), 1f, 1.5f);
        sound(level, start, NoirmSounds.WIND_GUST.get(), 1f, 1.5f);
    }

    /** Ice Prison: cold runs over the ground and crystals close round the prey. */
    static void icePrison(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 15);
        ServerLevel level = ctx.level();
        if (noTarget(caster, prey)) {
            return;
        }
        Vec3 from = caster.position().add(ctx.flatLook());
        show(InkKind.SPIKE_LINE, InkLook.ICE, from).to(prey.position()).size(0.9).wide(0.5).life(34).send(level);
        sound(level, from, NoirmSounds.ICE_SHATTER.get(), 1.2f, 1.2f);
        goesOn(caster, t -> {
            if (t < 6) {
                return false;
            }
            Vec3 at = prey.position();
            int hold = held(ctx);
            JutsuEffects.hit(caster, prey, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
            JutsuEffects.applyEffects(prey, p.effect(), p.effectTicks());
            prey.setTicksFrozen(Math.max(prey.getTicksFrozen(), 140 + hold));
            still(prey, hold);
            encase(caster, prey, InkLook.ICE, hold);
            show(InkKind.SPIKE_RING, InkLook.ICE, at).size(prey.getBbHeight() * 0.8).wide(prey.getBbWidth() * 1.7).life(hold).send(level);
            Destruction.freeze(level, at, 2.2f);
            sound(level, at, NoirmSounds.ICE_SHATTER.get(), 1.8f, 0.7f);
            return true;
        });
    }

    /** Ice Rock Dome's little sister: a wall of clear crystal. */
    static void iceWall(JutsuContext ctx) {
        raise(ctx, InkLook.ICE, NoirmBlocks.RIME.get());
        sound(ctx.level(), ctx.caster().position(), NoirmSounds.ICE_SHATTER.get(), 1.6f, 0.7f);
    }

    /** One-Horned White Whale: it breaks out of the frozen ground before the caster, hangs in the air and comes down on the prey. */
    static void whale(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 25);
        ServerLevel level = ctx.level();
        float r = p.radius() * grow(ctx);
        Vec3 to = prey != null ? prey.position() : ground(level, ElementalBehaviors.aim(caster, p.range()));
        Vec3 way = to.subtract(caster.position()).multiply(1, 0, 1).normalize(), side = way.yRot(Mth.HALF_PI);
        Vec3 from = ground(level, caster.position().add(side.scale(4)).subtract(way.scale(2)));
        int life = 46, lands = 32;
        show(InkKind.WHALE, InkLook.ICE, from).to(to).size(r * 0.85).life(life).key(caster, 22).send(level);
        show(InkKind.SPIKE_RING, InkLook.ICE, from).size(r * 0.7).wide(r * 0.8).life(40).send(level);
        Destruction.freeze(level, from, r);
        sound(level, from, NoirmSounds.ICE_SHATTER.get(), 2.5f, 0.5f);
        sound(level, from, SoundEvents.ELDER_GUARDIAN_AMBIENT, 2f, 0.5f);
        Vfx.quake(level, from, 0.8f, 30);
        goesOn(caster, t -> {
            if (t == lands - 12) {
                show(InkKind.SHADOW, InkLook.SHADOW, to).to(to.add(0.1, 0, 0)).size(r).life(12).send(level);
            }
            if (t < lands) {
                return false;
            }
            for (LivingEntity victim : on(caster, to, r, r * 2)) {
                float share = (float) Mth.clamp(1.15 - victim.position().distanceTo(to) / r * 0.6, 0.4, 1);
                hit(ctx, victim, share, victim.position().subtract(to).add(0, 0.3, 0));
                victim.setTicksFrozen(Math.max(victim.getTicksFrozen(), 200));
                encase(caster, victim, InkLook.ICE, Math.max(16, p.stun()));
            }
            show(InkKind.SPIKES, InkLook.ICE, to).size(r * 1.5).wide(r * 0.9).power(1).life(60).send(level);
            show(InkKind.SPIKE_RING, InkLook.ICE, to).size(r * 0.9).wide(r * 1.3).life(54).send(level);
            show(InkKind.SHOCK, InkLook.ICE, to).size(r * 2.2).life(16).send(level);
            show(InkKind.MIST, InkLook.WHITE, to).size(r * 1.6).wide(1.4).life(60).send(level);
            show(InkKind.SLIVERS, InkLook.ICE, to.add(0, 1, 0)).size(r * 1.2).life(30).near().send(level);
            Destruction.natureImpact(level, to, com.noirm.clan.Nature.ICE, r * 1.3f, ctx.power());
            Destruction.crater(level, to, r * 0.4f, ctx.power());
            Vfx.quake(level, to, 1.4f, 40);
            sound(level, to, NoirmSounds.BIG_IMPACT.get(), 3f, 0.6f);
            sound(level, to, NoirmSounds.ICE_SHATTER.get(), 3f, 0.6f);
            return true;
        });
    }

    // ------------------------------------------------------------------ lava

    /** A wall of cooling magma. Weapons and jutsu thrown at it sink in and come flying back. */
    static void magmaWall(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        raise(ctx, InkLook.LAVA, NoirmBlocks.EARTH_WALL.get());
        sound(level, caster.position(), NoirmSounds.LAVA_HISS.get(), 1.8f, 0.7f);
        Vec3 way = Vec3.atLowerCornerOf(Direction.fromYRot(caster.getYRot()).getNormal()), side = new Vec3(-way.z, 0, way.x), foot = Vec3.atBottomCenterOf(caster.blockPosition()).add(way.scale(3));
        double half = p.radius() + 0.9;
        show(InkKind.POOL, InkLook.LAVA, foot).size(half * 1.1).life(p.duration()).send(level);
        goesOn(caster, t -> {
            AABB box = new AABB(foot.add(side.scale(half)).subtract(way.scale(0.4)), foot.add(side.scale(-half)).add(way.scale(3.2)).add(0, p.count() + 1, 0));
            for (Projectile thrown : level.getEntitiesOfClass(Projectile.class, box, e -> e.getOwner() != caster && e.getDeltaMovement().dot(way) < -0.05)) {
                thrown.setDeltaMovement(thrown.getDeltaMovement().scale(-THROWN_BACK));
                thrown.setOwner(caster);
                thrown.hurtMarked = true;
                show(InkKind.SPLASH, InkLook.LAVA, thrown.position()).size(1).life(16).send(level);
                sound(level, thrown.position(), NoirmSounds.LAVA_HISS.get(), 1.2f, 1.2f);
            }
            if (t % 10 == 0) {
                for (LivingEntity victim : on(caster, foot.add(way), half * 0.7, 3)) {
                    if (Math.abs(victim.position().subtract(foot).dot(way)) < 1.4) {
                        hit(ctx, victim, 1, way);
                    }
                }
            }
            return t >= p.duration();
        });
    }

    /** Scorching Stream Rock: fists of molten rock rain down one after the other, each leaves its lava behind. */
    static void moltenFists(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        Vec3 middle = prey != null ? prey.position() : ground(level, ElementalBehaviors.aim(caster, p.range()));
        float big = p.radius() * grow(ctx);
        int every = 4, falls = 9, n = p.count();
        Vec3 back = ctx.flatLook().scale(-7).add(0, 13, 0);
        Vec3[] marks = new Vec3[n];
        sound(level, caster.position(), NoirmSounds.LAVA_HISS.get(), 1.8f, 0.6f);
        show(InkKind.PILLAR, InkLook.LAVA, caster.position().add(ctx.flatLook().scale(1.6))).size(7).wide(0.9).life(20).send(level);
        goesOn(caster, t -> {
            for (int i = 0; i < n; i++) {
                int age = t - 6 - i * every;
                if (age == 1) {
                    Vec3 heart = prey != null && prey.isAlive() ? prey.position() : middle;
                    double a = level.random.nextDouble() * Mth.TWO_PI, off = i == 0 ? 0 : level.random.nextDouble() * big * 1.8;
                    marks[i] = ground(level, heart.add(Math.cos(a) * off, 1, Math.sin(a) * off));
                }
                if (age >= 1 && age <= falls) {
                    Vec3 at = marks[i].add(back.scale(1 - age / (double) falls)).add(0, big * 0.4, 0);
                    show(InkKind.FIST, InkLook.LAVA, at).along(back.scale(-1)).size(big * 1.05).life(4).key(caster, 8 + i % 8).send(level);
                    show(InkKind.PUFF, InkLook.SMOKE, at.add(back.normalize().scale(big))).size(big * 0.5).life(16).send(level);
                }
                if (age == falls) {
                    Vec3 at = marks[i];
                    show(InkKind.BLAST, InkLook.LAVA, at.add(0, 0.6, 0)).size(big * 1.5).life(24).send(level);
                    show(InkKind.POOL, InkLook.LAVA, at).size(big * 1.2).life(70).send(level);
                    show(InkKind.STONES, InkLook.LAVA, at).size(big).life(26).send(level);
                    for (LivingEntity victim : on(caster, at, big * 1.3, 3)) {
                        hit(ctx, victim, 1, victim.position().subtract(at).add(0, 0.3, 0));
                    }
                    Destruction.natureImpact(level, at, com.noirm.clan.Nature.LAVA, big, ctx.power());
                    Vfx.quake(level, at, 0.55f, 20);
                    sound(level, at, NoirmSounds.BIG_IMPACT.get(), 1.5f, 0.9f + i * 0.04f);
                }
            }
            return t > 6 + n * every + falls;
        });
    }

    // ------------------------------------------------------------------ storm

    /** Black hounds of storm let go together, each after its own prey, joined to the caster by rays. */
    static void stormHounds(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        int n = Math.max(2, p.count());
        float tall = 1.25f * grow(ctx), blast = p.radius() * grow(ctx);
        List<LivingEntity> all = new ArrayList<>(cone(caster, caster.getEyePosition(), ctx.look(), p.range(), 60));
        all.sort(java.util.Comparator.comparingDouble(caster::distanceToSqr));
        Vec3 side = ctx.flatLook().yRot(Mth.HALF_PI);
        com.noirm.vfx.KekkeiVfxA.cloud(level, caster.position().add(0, 5.5, 0), 2.6f, 40);
        sound(level, caster.position(), SoundEvents.WOLF_GROWL, 1.8f, 0.6f);
        sound(level, caster.position(), NoirmSounds.LIGHTNING_SNAP.get(), 1.6f, 0.7f);
        for (int i = 0; i < n; i++) {
            int nth = i, late = i * 3;
            Vec3[] at = {ground(level, caster.position().add(side.scale((i - (n - 1) / 2.0) * 1.9)).add(ctx.flatLook().scale(1.2))), ctx.flatLook()};
            play(caster, tick -> {
                int t = tick - late;
                if (t < 1) {
                    return false;
                }
                LivingEntity prey = all.isEmpty() ? null : all.get(nth % all.size());
                if (prey != null && prey.isAlive()) {
                    Vec3 to = prey.position().subtract(at[0]).multiply(1, 0, 1);
                    if (to.lengthSqr() > 0.01) {
                        at[1] = at[1].lerp(to.normalize(), 0.3).normalize();
                    }
                }
                Vec3 over = ground(level, at[0].add(at[1].scale(p.speed())).add(0, 1.6, 0));
                boolean wall = solid(level, at[0].add(at[1].scale(p.speed())).add(0, 1.7, 0)) || over.y - at[0].y > 1.7;
                if (!wall) {
                    at[0] = over;
                }
                show(InkKind.HOUND, InkLook.STORM, at[0]).along(at[1]).size(tall).life(4).key(caster, 24 + nth).send(level);
                if (t % 5 == 1) {
                    show(InkKind.RAY, InkLook.STORM, hands(caster)).to(at[0].add(0, tall * 0.8, 0)).size(0.05).wide(0.8).power(nth * 0.33f).life(7).send(level);
                }
                Vec3 jaws = at[0].add(at[1].scale(tall * 0.8)).add(0, tall * 0.7, 0);
                List<LivingEntity> met = near(caster, jaws, tall * 0.7);
                if (met.isEmpty() && !wall && t * p.speed() < p.range() * 1.6) {
                    return false;
                }
                show(InkKind.BLAST, InkLook.STORM, jaws).size(blast).life(22).send(level);
                show(InkKind.FORKS, InkLook.STORM, ground(level, jaws)).size(blast * 1.8).wide(7).life(12).send(level);
                for (LivingEntity victim : near(caster, jaws, blast)) {
                    hit(ctx, victim, 1, chest(victim).subtract(jaws).add(at[1]));
                }
                Destruction.natureImpact(level, jaws, com.noirm.clan.Nature.LIGHTNING, blast, ctx.power());
                Vfx.quake(level, jaws, 0.4f, 16);
                sound(level, jaws, NoirmSounds.LIGHTNING_SNAP.get(), 1.8f, 0.9f);
                return true;
            });
        }
    }

    // ------------------------------------------------------------------ explosion

    /** Clay underfoot: the ground swells round a white seam, then goes up. */
    static void landmine(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 at = ground(level, ElementalBehaviors.aim(caster, p.range()));
        float r = p.radius() * grow(ctx);
        show(InkKind.CRACK, InkLook.EXPLOSION, at.subtract(ctx.flatLook().scale(r * 0.8))).to(at.add(ctx.flatLook().scale(r * 0.8))).wide(0.5).size(0.4).life(16).send(level);
        sound(level, at, SoundEvents.CREEPER_PRIMED, 1.4f, 1.2f);
        goesOn(caster, t -> {
            show(InkKind.ENCASE, InkLook.CLAY, at.add(0, -0.5, 0)).size(r * 0.25 + t * 0.09).wide(0.7 + t * 0.09).life(4).key(caster, 17).send(level);
            if (t < 8) {
                return false;
            }
            show(InkKind.BLAST, InkLook.EXPLOSION, at.add(0, r * 0.4, 0)).size(r * 1.25).life(34).send(level);
            show(InkKind.PILLAR, InkLook.EXPLOSION, at).size(r * 2.6).wide(r * 0.7).life(18).send(level);
            show(InkKind.STONES, InkLook.EARTH, at).size(r * 1.3).life(30).send(level);
            show(InkKind.SHOCK, InkLook.WHITE, at).size(r * 2.4).life(12).send(level);
            for (LivingEntity victim : on(caster, at, r, 4)) {
                hit(ctx, victim, 1, Vec3.ZERO);
                victim.setDeltaMovement(victim.getDeltaMovement().x, p.knockback(), victim.getDeltaMovement().z);
                victim.hurtMarked = true;
            }
            Destruction.natureImpact(level, at, com.noirm.clan.Nature.EXPLOSION, r, ctx.power());
            Vfx.quake(level, at, 0.9f, 24);
            sound(level, at, NoirmSounds.EXPLOSION_BOOM.get(), 2.6f, 0.9f);
            return true;
        });
    }

    /** Clay Spiders: dropped at the feet, they run for whoever is near, cling to them and go off. */
    static void spiders(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        int n = Math.max(3, p.count());
        float r = p.radius() * grow(ctx);
        sound(level, caster.position(), SoundEvents.SPIDER_STEP, 1.6f, 1.2f);
        for (int i = 0; i < n; i++) {
            int nth = i, seed = level.random.nextInt(9999);
            double fan = Math.toRadians((i - (n - 1) / 2.0) * p.spread() / n);
            Vec3[] at = {ground(level, caster.position().add(ctx.flatLook().yRot((float) fan).scale(1.3))), ctx.flatLook().yRot((float) fan)};
            LivingEntity[] on = {null, null};
            int[] fuse = {0};
            goesOn(caster, t -> {
                if (on[0] == null || !on[0].isAlive()) {
                    List<LivingEntity> close = near(caster, at[0], 12);
                    close.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(at[0])));
                    on[0] = close.isEmpty() ? null : close.get(nth % Math.min(close.size(), 3));
                }
                if (fuse[0] > 0 && on[1] != null) { // it sits on them and glows
                    double g = nth * 2.1;
                    at[0] = on[1].position().add(Math.cos(g) * on[1].getBbWidth() * 0.6, on[1].getBbHeight() * (0.35 + 0.18 * (nth % 3)), Math.sin(g) * on[1].getBbWidth() * 0.6);
                } else {
                    if (on[0] != null) {
                        Vec3 to = on[0].position().subtract(at[0]).multiply(1, 0, 1);
                        at[1] = to.lengthSqr() < 0.01 ? at[1] : at[1].lerp(to.normalize(), 0.35).normalize();
                    }
                    Vec3 sway = at[1].yRot((float) Math.sin(t * 0.5 + nth * 2) * 0.5f);
                    at[0] = ground(level, at[0].add(sway.scale(p.speed())).add(0, 1.1, 0));
                    LivingEntity met = near(caster, at[0].add(0, 0.8, 0), 1).stream().findFirst().orElse(null);
                    if (met != null) {
                        on[1] = met;
                        fuse[0] = 1;
                    }
                }
                show(InkKind.SPIDER, InkLook.CLAY, at[0]).along(at[1]).size(0.62).life(4).key(caster, nth).seed(seed).send(level);
                if (fuse[0] > 0) {
                    fuse[0]++;
                }
                if (fuse[0] < 14 && t < p.duration()) {
                    return false;
                }
                show(InkKind.BLAST, InkLook.EXPLOSION, at[0].add(0, 0.3, 0)).size(r).life(24).send(level);
                show(InkKind.LINES_OUT, InkLook.WHITE, at[0]).size(r * 1.6).life(8).send(level);
                for (LivingEntity victim : near(caster, at[0], r)) {
                    hit(ctx, victim, victim == on[1] ? 1 : 0.6f, chest(victim).subtract(at[0]).add(0, 0.2, 0));
                }
                Destruction.natureImpact(level, ground(level, at[0]), com.noirm.clan.Nature.EXPLOSION, r * 0.7f, ctx.power());
                Vfx.quake(level, at[0], 0.35f, 14);
                sound(level, at[0], NoirmSounds.EXPLOSION_BOOM.get(), 1.5f, 1.2f + nth * 0.05f);
                return true;
            });
        }
    }

    // ------------------------------------------------------------------ scorch

    /** The great sun held overhead comes down: everything under it dries out, then burns. */
    static void greatSun(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        float big = (0.35f + p.radius() * 0.62f * ctx.charge()) * grow(ctx), blast = p.radius() * (0.5f + 0.5f * ctx.charge()) * grow(ctx) * 1.4f;
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        Vec3 from = caster.position().add(0, caster.getBbHeight() + 1.2 + 2.6 * ctx.charge(), 0), to = prey != null ? prey.position() : ground(level, ElementalBehaviors.aim(caster, p.range()));
        int flies = Math.max(8, (int) (from.distanceTo(to) / p.speed()));
        sound(level, from, NoirmSounds.FIRE_ROAR.get(), 2f, 0.6f);
        goesOn(caster, t -> {
            double k = Math.min(1, t / (double) flies);
            Vec3 at = from.lerp(to, k * k * 0.6 + k * 0.4).add(0, Math.sin(k * Math.PI) * 2.5 + big * 0.3, 0);
            show(InkKind.SUN, InkLook.SCORCH, at).size(big).life(4).key(caster, 20).seed(9).send(level);
            if (t % 3 == 0) {
                for (LivingEntity victim : near(caster, at, big * 2.2)) { // its heat alone drinks the water out of them
                    hit(ctx, victim, 0.12f, Vec3.ZERO);
                }
                Destruction.scorch(level, ground(level, at), big);
            }
            if (k < 1) {
                return false;
            }
            show(InkKind.BLAST, InkLook.SCORCH, to.add(0, big * 0.5, 0)).size(blast).life(44).send(level);
            show(InkKind.FLAME_RING, InkLook.SCORCH, to).size(blast * 0.9).power(2.4f).life(50).send(level);
            show(InkKind.SHOCK, InkLook.SCORCH, to).size(blast * 2).life(18).send(level);
            show(InkKind.LINES_UP, InkLook.SCORCH, to).size(blast).wide(5).life(30).send(level);
            show(InkKind.MIST, InkLook.STEAM, to).size(blast).wide(1.6).life(70).send(level);
            for (LivingEntity victim : near(caster, to.add(0, 1, 0), blast)) {
                float share = (float) Mth.clamp(1.15 - victim.position().distanceTo(to) / blast * 0.6, 0.4, 1);
                hit(ctx, victim, share, victim.position().subtract(to).add(0, 0.3, 0));
            }
            Destruction.natureImpact(level, to, com.noirm.clan.Nature.SCORCH, blast, ctx.power() * 1.3f);
            Vfx.quake(level, to, 1.4f, 44);
            sound(level, to, NoirmSounds.EXPLOSION_BOOM.get(), 3f, 0.55f);
            sound(level, to, NoirmSounds.SCORCH_SIZZLE.get(), 2.4f, 0.6f);
            return true;
        });
    }

    // ------------------------------------------------------------------ dust

    /** The Particle Style's cube: a clear box round a white grain, thrown wide around the target; all in it goes blank and is gone. */
    static void dustCube(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 from = hands(caster), to = ground(level, ElementalBehaviors.aim(caster, p.range())).add(0, 1, 0);
        float half = p.radius() * grow(ctx);
        sound(level, from, SoundEvents.BEACON_POWER_SELECT, 1.6f, 1.6f);
        show(InkKind.FLASH, InkLook.DUST, from).size(0.9).life(6).send(level);
        goesOn(caster, t -> {
            boolean flying = t < 8;
            Vec3 at = flying ? from.lerp(to, t / 8.0) : to;
            float big = flying ? 0.22f + 0.02f * t : half * Mth.clamp((t - 7) / 4f, 0.15f, 1);
            if (t < 26) {
                show(InkKind.FRAME, InkLook.DUST, at).size(big * 2).power(flying ? 0 : 1).life(4).near().key(caster, 21).seed(3).send(level);
            }
            if (t == 12) {
                show(InkKind.FLASH, InkLook.WHITE, to).size(half * 1.4).life(7).near().send(level);
                sound(level, to, SoundEvents.BEACON_ACTIVATE, 2f, 1.8f);
                for (LivingEntity victim : inBox(caster, level, to, half)) {
                    still(victim, 14);
                    unmake(victim, 28);
                }
            }
            if (t < 25) {
                return false;
            }
            comesApart(ctx, to, half, 1);
            return true;
        });
    }

    private static List<LivingEntity> inBox(LivingEntity caster, ServerLevel level, Vec3 at, float half) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(half), e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator());
    }

    /** The box goes off: what stood in it is not there any more. */
    private static void comesApart(JutsuContext ctx, Vec3 at, float half, float share) {
        ServerLevel level = ctx.level();
        show(InkKind.SLIVERS, InkLook.DUST, at).size(half * 1.1).life(26).near().send(level);
        show(InkKind.LINES_OUT, InkLook.WHITE, at).size(half * 1.8).life(9).near().send(level);
        for (LivingEntity victim : inBox(ctx.caster(), level, at, half)) {
            hit(ctx, victim, share, victim.position().subtract(at));
        }
        Destruction.natureImpact(level, ground(level, at), com.noirm.clan.Nature.DUST, half, ctx.power());
        Vfx.quake(level, at, 0.3f + half * 0.2f, 14 + half * 6);
        sound(level, at, NoirmSounds.EXPLOSION_BOOM.get(), 1.4f + half * 0.4f, 1.4f - half * 0.12f);
    }

    /** Detachment of the Primitive World, let loose: a ray from between the hands, and a great box where it ends. */
    static void dustRay(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 from = hands(caster), way = ctx.look();
        Vec3 to = from.add(way.scale(free(caster, from, way, p.range())));
        boolean great = p.radius() > 0;
        float half = p.radius() * grow(ctx) * (0.6f + 0.4f * ctx.charge()), thick = great ? 0.9f : 0.16f;
        Set<LivingEntity> met = new HashSet<>();
        double long_ = from.distanceTo(to);
        for (double d = 0.5; d < long_; d += 0.6) {
            for (LivingEntity victim : near(caster, from.add(way.scale(d)), 0.35 + thick * 0.6)) {
                if (met.add(victim)) {
                    unmake(victim, 20);
                    hit(ctx, victim, great ? 0.6f : 1, way);
                }
            }
        }
        show(InkKind.BEAM, InkLook.DUST, from).to(to).size(thick).life(great ? 16 : 9).send(level);
        show(InkKind.FRAME, InkLook.DUST, from).size(great ? 1.3 : 0.45).life(great ? 16 : 9).send(level);
        show(InkKind.RINGS, InkLook.WHITE, from).along(way).size(great ? 2.2 : 0.7).wide(0.3).life(9).send(level);
        sound(level, from, SoundEvents.BEACON_ACTIVATE, great ? 2.4f : 1f, great ? 1.2f : 2f);
        if (!great) {
            show(InkKind.FRAME, InkLook.DUST, to).size(0.7).life(10).send(level);
            show(InkKind.SLIVERS, InkLook.DUST, to).size(0.5).life(14).near().send(level);
            return;
        }
        Vfx.quake(level, from, 0.5f, 20);
        goesOn(caster, t -> {
            show(InkKind.FRAME, InkLook.DUST, to).size(half * 2 * Math.min(1, t / 5f)).power(1).life(4).near().key(caster, 21).seed(3).send(level);
            if (t == 5) {
                for (LivingEntity victim : inBox(caster, level, to, half)) {
                    still(victim, 14);
                    unmake(victim, 26);
                }
            }
            if (t < 18) {
                return false;
            }
            comesApart(ctx, to, half, 1);
            return true;
        });
    }

    /** Hundreds in little: a handful of small boxes snap open all round the prey, one after the other. */
    static void dustGrains(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        Vec3 heart = prey != null ? chest(prey) : ElementalBehaviors.aim(caster, p.range()).add(0, 1, 0);
        float half = p.radius() * grow(ctx);
        int n = p.count();
        Vec3[] at = new Vec3[n];
        sound(level, caster.position(), SoundEvents.BEACON_POWER_SELECT, 1.4f, 1.9f);
        goesOn(caster, t -> {
            for (int i = 0; i < n; i++) {
                int age = t - i * 2;
                if (age == 1) {
                    Vec3 now = prey != null && prey.isAlive() ? chest(prey) : heart;
                    double a = i * 2.4, off = i % 3 == 0 ? 0.3 : 1.2 + half * (0.5 + level.random.nextDouble());
                    at[i] = now.add(Math.cos(a) * off, (level.random.nextDouble() - 0.35) * 1.8, Math.sin(a) * off);
                    show(InkKind.FRAME, InkLook.DUST, at[i]).size(half * 2).power(1).life(12).seed(i * 7).send(level);
                    sound(level, at[i], SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.4f + i * 0.07f);
                } else if (age == 10) {
                    for (LivingEntity victim : inBox(caster, level, at[i], half)) {
                        unmake(victim, 14);
                    }
                    comesApart(ctx, at[i], half, 1);
                }
            }
            return t > n * 2 + 10;
        });
    }

    // ------------------------------------------------------------------ iron sand

    /** Iron Sand Bind: it runs over the ground like water, climbs the prey and sets. At the end it closes. */
    static void sandBind(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 15);
        ServerLevel level = ctx.level();
        if (noTarget(caster, prey)) {
            return;
        }
        Vec3 from = caster.position().add(ctx.flatLook());
        show(InkKind.ROOT, InkLook.IRON_SAND, from.add(0, 0.05, 0)).to(prey.position().add(0, 0.1, 0)).size(0.42).wide(0.35).life(26).send(level);
        sound(level, from, NoirmSounds.MAGNET_HISS.get(), 1.5f, 0.9f);
        goesOn(caster, t -> {
            if (t < 7) {
                return false;
            }
            int hold = held(ctx);
            JutsuEffects.hit(caster, prey, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
            JutsuEffects.applyEffects(prey, p.effect(), p.effectTicks());
            show(InkKind.POOL, InkLook.IRON_SAND, prey.position()).size(prey.getBbWidth() * 2.2).life(hold).send(level);
            WoodArts.hold(caster, prey, InkLook.IRON_SAND, 0.2f, hold);
            sound(level, prey.position(), NoirmSounds.MAGNET_HISS.get(), 1.6f, 0.6f);
            goesOn(caster, k -> {
                if (k < hold - 4 && prey.isAlive()) {
                    return false;
                }
                if (prey.isAlive()) {
                    JutsuEffects.hit(caster, prey, p.damage() * 2 * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
                    show(InkKind.SPIKES, InkLook.IRON_SAND, prey.position()).size(prey.getBbHeight() * 1.1).wide(prey.getBbWidth() * 1.1).life(16).send(level);
                    sound(level, prey.position(), NoirmSounds.EARTH_CRACK.get(), 1.4f, 0.8f);
                }
                return true;
            });
            return true;
        });
    }

    /** Iron Sand Gathering: all of it drawn together overhead into one great wedge, and dropped. */
    static void gathering(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        Vec3[] mark = {prey != null ? prey.position() : ground(level, ElementalBehaviors.aim(caster, p.range()))};
        float r = p.radius() * grow(ctx);
        int gathers = 18, falls = 7;
        sound(level, mark[0], NoirmSounds.MAGNET_HISS.get(), 2.2f, 0.6f);
        goesOn(caster, t -> {
            if (prey != null && prey.isAlive() && t < gathers) {
                mark[0] = ground(level, prey.position());
            }
            Vec3 over = mark[0].add(0, 9, 0);
            if (t < gathers) {
                float k = t / (float) gathers;
                show(InkKind.MASS, InkLook.IRON_SAND, over).size(r * (1.7 - 0.9 * k)).wide(r * (0.4 + 0.8 * k)).life(5).key(caster, 19).send(level);
                if (t % 4 == 1) {
                    double a = t * 1.3;
                    show(InkKind.ROOT, InkLook.IRON_SAND, ground(level, mark[0].add(Math.cos(a) * r * 2, 0, Math.sin(a) * r * 2))).to(over).size(0.28).wide(1.6).life(14).send(level);
                }
                if (t % 5 == 0) {
                    show(InkKind.SHADOW, InkLook.SHADOW, mark[0]).to(mark[0].add(0.1, 0, 0)).size(r * 0.8 * k + 0.3).life(7).send(level);
                }
                return false;
            }
            double k = (t - gathers) / (double) falls;
            Vec3 at = over.lerp(mark[0], Math.min(1, k * k));
            show(InkKind.SPEAR, InkLook.IRON_SAND, at.add(0, r * 1.3, 0)).along(new Vec3(0.001, -1, 0)).size(r * 3).wide(3.4).life(k >= 1 ? 30 : 4).key(caster, 18).send(level);
            if (k < 1) {
                return false;
            }
            show(InkKind.SPIKE_RING, InkLook.IRON_SAND, mark[0]).size(r * 1.1).wide(r * 1.1).life(40).send(level);
            show(InkKind.STONES, InkLook.EARTH, mark[0]).size(r * 1.5).life(30).send(level);
            show(InkKind.SKIRT, InkLook.SMOKE, mark[0]).size(r * 2).wide(1.4).life(30).send(level);
            show(InkKind.SHOCK, InkLook.WHITE, mark[0]).size(r * 2.2).life(12).send(level);
            for (LivingEntity victim : on(caster, mark[0], r * 1.2, 4)) {
                hit(ctx, victim, 1, victim.position().subtract(mark[0]).add(0, 0.3, 0));
            }
            Destruction.crater(level, mark[0], r * 0.8f, ctx.power() * 1.3f);
            Vfx.quake(level, mark[0], 1.2f, 32);
            sound(level, mark[0], NoirmSounds.BIG_IMPACT.get(), 3f, 0.6f);
            return true;
        });
    }
}
