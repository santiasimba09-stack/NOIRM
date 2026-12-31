package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.combat.HiddenMist;
import com.noirm.registry.NoirmEntities;
import com.noirm.entity.ShadowClone;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.noirm.jutsu.Arts.*;

/** Water Release, jutsu by jutsu (docs/WAVE_CHAKRA_LOOKS.md). */
final class WaterArts {
    private WaterArts() {}

    /** Ground a jutsu left under water: beasts of water rise out of it, lightning runs through it. */
    private record Flood(ServerLevel level, Vec3 at, float radius, long until) {}

    private static final List<Flood> FLOODS = new ArrayList<>();
    /** What lightning does more to whoever stands in one. */
    static final float CONDUCTS = 1.25f;

    /** The flooded ground a body stands in or near ({@code reach} blocks from its edge), or null. */
    static Vec3 flooded(ServerLevel level, Vec3 at, double reach) {
        long now = level.getGameTime();
        FLOODS.removeIf(f -> f.level.getServer() != level.getServer() || f.level == level && now > f.until);
        for (Flood f : FLOODS) {
            if (f.level == level && Math.abs(f.at.y - at.y) < 3 && Math.hypot(f.at.x - at.x, f.at.z - at.z) <= f.radius + reach) {
                return f.at;
            }
        }
        return null;
    }

    /** Leaves water standing on the ground for {@code ticks}: enemies wade, fires go out. */
    static void flood(LivingEntity caster, Vec3 at, float radius, int ticks) {
        ServerLevel level = (ServerLevel) caster.level();
        FLOODS.add(new Flood(level, at, radius, level.getGameTime() + ticks));
        int which = caster.getRandom().nextInt(8);
        goesOn(caster, t -> {
            if (t % 5 == 1) {
                show(InkKind.POOL, InkLook.WATER, at).size(radius).life(9).key(caster, which).send(level);
            }
            if (t % 10 == 1) {
                Destruction.douse(level, at, radius);
                for (LivingEntity victim : on(caster, at, radius, 1.2)) {
                    JutsuEffects.applyEffects(victim, "slowness:1", 25);
                    victim.clearFire();
                }
            }
            return t >= ticks;
        });
    }

    /**
     * Water Prison: water runs up round the prey and closes into a ball that lifts it off its feet. It hangs in there for {@code stun}
     * ticks and gets no air ({@code damage} every half second); the caster's own blows at it, or its own chakra, don't break it.
     */
    static void prison(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 18);
        ServerLevel level = ctx.level();
        if (prey == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
            return;
        }
        int hold = Math.round(p.stun() * Math.min(1.5f, ctx.power()));
        float size = Math.max(1.3f, Math.max(prey.getBbHeight() * 0.72f, prey.getBbWidth() * 1.1f));
        JutsuEffects.hit(caster, prey, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
        CombatSystem.stun(prey, hold);
        prey.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, hold, 9, false, false));
        Vec3 foot = ground(level, prey.position());
        show(InkKind.ARM, InkLook.WATER, hands(caster)).to(chest(prey)).size(0.3).wide(-0.4).life(12).send(level);
        show(InkKind.SPLASH, InkLook.WATER, foot).size(size * 1.2).life(16).send(level);
        show(InkKind.WHIRL, InkLook.WATER, foot).size(size * 2).wide(size * 0.95).life(16).send(level);
        sound(level, foot, NoirmSounds.WATER_SURGE.get(), 1.4f, 0.9f);
        prey.clearFire();
        double floats = Math.min(1, size * 0.35);
        goesOn(caster, t -> {
            if (!prey.isAlive() || prey.level() != level || t >= hold) {
                Vec3 at = prey.position().add(0, size * 0.6, 0);
                show(InkKind.SPLASH, InkLook.WATER, ground(level, prey.position())).size(size * 1.6).life(18).send(level);
                sound(level, at, NoirmSounds.WATER_SPLASH.get(), 1.2f, 0.8f);
                return true;
            }
            if (t >= 7 && t % 2 == 1) {
                show(InkKind.BALL, InkLook.WATER, new Vec3(0, prey.getBbHeight() * 0.5, 0)).size(size * Math.min(1, 0.7 + (t - 7) * 0.05)).power(1).life(6).on(prey).key(prey, 9).send(level);
            }
            double lift = foot.y + floats * Math.min(1, t / 12.0) + Math.sin(t * 0.12) * 0.08 - prey.getY();
            prey.setDeltaMovement(Mth.clamp((foot.x - prey.getX()) * 0.3, -0.2, 0.2), Mth.clamp(lift * 0.4, -0.15, 0.15) + (prey.isNoGravity() ? 0 : 0.078), Mth.clamp((foot.z - prey.getZ()) * 0.3, -0.2, 0.2));
            prey.hurtMarked = true;
            prey.fallDistance = 0;
            if (t % 10 == 0) {
                JutsuEffects.hit(caster, prey, p.damage() * ctx.power(), 0, 0, 0, Vec3.ZERO);
            }
            return false;
        });
    }

    /**
     * Water Whip: a tentacle of water lashed across from one side to the other, {@code range} long. Everyone it passes is cut; the nearest one
     * (or the one looked at) is caught by it at the end and hauled in.
     */
    static void whip(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        double range = p.range() * Math.min(1.5, grow(ctx));
        int from = caster.getRandom().nextBoolean() ? 1 : -1;
        Set<LivingEntity> cut = new HashSet<>();
        LivingEntity[] caught = {null};
        sound(level, hands(caster), NoirmSounds.WATER_SURGE.get(), 0.9f, 1.4f);
        play(caster, t -> {
            Vec3 hand = hands(caster), look = caster.getViewVector(1f);
            if (t <= 11) { // the lash
                double k = t / 11.0, g = from * (1.25 - 2.5 * (k * k * (3 - 2 * k)));
                Vec3 way = look.yRot((float) g), tip = hand.add(way.scale(range * (0.55 + 0.45 * Math.sin(k * Math.PI)))).add(0, Math.sin(k * Math.PI) * 0.5, 0);
                show(InkKind.ARM, InkLook.WATER, hand).to(tip).size(0.34).wide(0.5 + k * 0.4).life(4).key(caster, 11).send(level);
                for (LivingEntity victim : near(caster, hand, range)) {
                    Vec3 d = chest(victim).subtract(hand);
                    if (Math.abs(d.y) < 2.5 && d.multiply(1, 0, 1).normalize().dot(way.multiply(1, 0, 1).normalize()) > 0.86 && cut.add(victim)) {
                        hit(ctx, victim, 1, way.cross(new Vec3(0, from, 0)));
                        show(InkKind.SPLASH, InkLook.WATER, chest(victim)).size(0.9).life(10).send(level);
                    }
                }
                if (t == 11) {
                    LivingEntity seen = JutsuBehaviors.lookTarget(caster, range + 1, 25);
                    caught[0] = seen != null && cut.contains(seen) ? seen : cut.stream().filter(LivingEntity::isAlive).min(java.util.Comparator.comparingDouble(caster::distanceToSqr)).orElse(null);
                    if (caught[0] != null) {
                        sound(level, hand, NoirmSounds.WATER_SPLASH.get(), 1f, 1.3f);
                        CombatSystem.stun(caught[0], 16);
                    }
                }
                return t == 11 && caught[0] == null;
            }
            LivingEntity prey = caught[0]; // wrapped up and pulled
            if (!prey.isAlive()) {
                return true;
            }
            show(InkKind.ARM, InkLook.WATER, hand).to(chest(prey)).size(0.34).wide(0.25).life(4).key(caster, 11).send(level);
            if (t % 3 == 0) {
                show(InkKind.HOOP, InkLook.WATER, new Vec3(0, prey.getBbHeight() * 0.5, 0)).size(prey.getBbWidth() * 0.85).wide(0.13).power(prey.getBbHeight() * 0.6).life(5).on(prey).key(prey, 10).send(level);
            }
            Vec3 pull = caster.position().subtract(prey.position());
            if (pull.horizontalDistance() > 2) {
                prey.setDeltaMovement(pull.normalize().scale(0.62).add(0, prey.onGround() ? 0.12 : 0, 0));
                prey.hurtMarked = true;
            }
            return t > 24 || pull.horizontalDistance() <= 2;
        });
    }

    /** Water Clone: {@code count} of water rise beside you. Weaker than shadow clones, they ask no share of your chakra; one struck down drenches whoever did it. */
    static void clones(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        int count = Math.max(1, ctx.params().count());
        List<ShadowClone> before = level.getEntitiesOfClass(ShadowClone.class, caster.getBoundingBox().inflate(64), c -> c.isOwnedBy(caster));
        for (int i = 0; i < before.size() + count - ShadowClone.MAX_PER_OWNER; i++) {
            before.get(i).dispel();
        }
        Vec3 side = ctx.flatLook().yRot(Mth.HALF_PI);
        for (int i = 0; i < count; i++) {
            ShadowClone clone = NoirmEntities.SHADOW_CLONE.get().create(level);
            if (clone == null) {
                continue;
            }
            Vec3 at = caster.position().add(side.scale((i % 2 == 0 ? 1 : -1) * (1.6 + i / 2 * 1.3)));
            if (!level.noCollision(clone, clone.getType().getAABB(at.x, at.y, at.z))) {
                at = caster.position();
            }
            clone.moveTo(at.x, at.y, at.z, caster.getYRot(), 0);
            clone.setOwner(caster);
            clone.setMadeOf(ShadowClone.Made.WATER);
            clone.setLife(ctx.params().duration());
            level.addFreshEntity(clone);
            show(InkKind.PILLAR, InkLook.WATER, at).size(2.3).wide(0.5).life(16).send(level);
            show(InkKind.SPLASH, InkLook.WATER, at).size(1.3).life(16).send(level);
        }
        sound(level, caster.position(), NoirmSounds.WATER_SPLASH.get(), 1.2f, 0.9f);
    }

    /** Hidden Mist: breathed out round you, until nobody sees past their own arm ({@link HiddenMist}). */
    static void mist(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        if (HiddenMist.raise(caster, true)) {
            Vec3 feet = ground(ctx.level(), caster.position());
            show(InkKind.SHOCK, InkLook.STEAM, feet).size(5).life(16).send(ctx.level());
        }
    }

    /**
     * Exploding Water Wave: you spit out more water than you can hold, it heaps up under you and carries you off, higher the longer it goes
     * ({@code duration} ticks, {@code speed} blocks a tick, it turns where you look). It rolls over everyone in its way; sneaking or its end
     * lets it crash: {@code radius} round everything is flooded.
     */
    static void ride(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        float grow = grow(ctx), wide = p.radius() * 1.7f * grow;
        Set<LivingEntity> rolled = new HashSet<>();
        Vec3[] way = {ctx.flatLook()};
        double[] high = {0, caster.getY()};
        show(InkKind.SPLASH, InkLook.WATER, caster.position()).size(3 * grow).life(20).send(level);
        sound(level, caster.position(), NoirmSounds.WATER_SURGE.get(), 2f, 0.6f);
        play(caster, t -> {
            Vec3 at = caster.position(), under = ground(level, at), foot = under == at || under.y > at.y ? at.subtract(0, high[0] + 3, 0) : under;
            boolean over = t >= p.duration() || t > 14 && caster.isShiftKeyDown() || t > 10 && caster.horizontalCollision && !free(level, at, way[0]);
            if (over) {
                crash(ctx, foot.add(way[0].scale(2)), p.radius() * 1.5f * grow, rolled);
                caster.setDeltaMovement(way[0].scale(p.speed() * 0.6).add(0, 0.35, 0));
                caster.hurtMarked = true;
                caster.fallDistance = 0;
                return true;
            }
            Vec3 look = caster.getViewVector(1f).multiply(1, 0, 1);
            if (look.lengthSqr() > 1e-4) {
                way[0] = way[0].lerp(look.normalize(), 0.14).normalize();
            }
            high[0] = Math.min(2.6 * grow, high[0] + 0.12);
            double speed = p.speed() * Math.min(1, 0.3 + t * 0.05), lift = foot.y + high[0] - at.y;
            caster.setDeltaMovement(way[0].x * speed, Mth.clamp(lift * 0.35, -0.5, 0.55) + 0.078, way[0].z * speed);
            caster.hurtMarked = true;
            caster.fallDistance = 0;
            if (t % 2 == 0) {
                show(InkKind.SURGE, InkLook.WATER, new Vec3(0, -(at.y - foot.y), 0).add(way[0].scale(0.35))).along(way[0]).size(high[0] + 0.35).wide(wide).life(6).on(caster).key(caster, 12).send(level);
            }
            if (t % 7 == 0) {
                show(InkKind.POOL, InkLook.WATER, foot.subtract(way[0].scale(2))).size(wide * 0.45).life(44).send(level);
                sound(level, at, NoirmSounds.WATER_SURGE.get(), 1.2f, 0.75f);
                Destruction.douse(level, foot, wide * 0.5f);
            }
            for (LivingEntity victim : on(caster, foot.add(way[0].scale(1.2)), wide * 0.55, high[0] + 2)) {
                if (rolled.add(victim)) {
                    hit(ctx, victim, 1, way[0]);
                }
                victim.setDeltaMovement(way[0].scale(speed * 1.05).add(0, 0.16, 0)); // carried along
                victim.hurtMarked = true;
            }
            return false;
        });
    }

    private static boolean free(ServerLevel level, Vec3 at, Vec3 way) {
        return !solid(level, at.add(way.scale(0.9)).add(0, 1.2, 0));
    }

    private static void crash(JutsuContext ctx, Vec3 at, float radius, Set<LivingEntity> rolled) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 foot = ground(level, at);
        show(InkKind.SPLASH, InkLook.WATER, foot).size(radius * 0.9).life(26).send(level);
        show(InkKind.SHOCK, InkLook.WATER, foot).size(radius * 1.6).life(18).send(level);
        sound(level, foot, NoirmSounds.WATER_SPLASH.get(), 2.4f, 0.55f);
        com.noirm.vfx.Vfx.quake(level, foot, 0.7f, radius * 4);
        for (LivingEntity victim : on(caster, foot, radius, 3.5)) {
            hit(ctx, victim, rolled.contains(victim) ? 0.6f : 1, victim.position().subtract(foot).add(0, 0.3, 0));
        }
        flood(caster, foot, radius, 200);
    }
}
