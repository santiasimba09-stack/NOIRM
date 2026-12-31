package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sealing arts with a body of their own (docs/WAVE_CHAKRA_LOOKS.md): the Uzumaki's chains out of the caster's back, which nothing breaks, and
 * the great barriers, four clear walls nobody hostile walks through and nothing flies through.
 */
final class SealArts {
    private static final int CHAINS = 6;

    private SealArts() {}

    private static void chain(LivingEntity caster, int which, Vec3 from, Vec3 to, double thick, double hang, int life) {
        Arts.show(InkKind.CHAIN, InkLook.CHAINS, from).to(to).size(thick).wide(hang).life(life).key(caster, 20 + which).send(caster.level());
    }

    private static Vec3 back(LivingEntity caster, int i, int n) {
        Vec3 look = Vec3.directionFromRotation(0, caster.yBodyRot), side = new Vec3(-look.z, 0, look.x);
        return caster.position().add(look.scale(-0.22)).add(side.scale((i - (n - 1) / 2.0) * 0.12)).add(0, caster.getBbHeight() * (0.62 + 0.08 * (i % 2)), 0);
    }

    /** Where a chain hangs in the air behind and over the caster before it dives. */
    private static Vec3 reared(LivingEntity caster, int i, int n, double far) {
        Vec3 look = Vec3.directionFromRotation(0, caster.yBodyRot), side = new Vec3(-look.z, 0, look.x);
        double g = (i / (n - 1.0) - 0.5) * 2.5;
        return caster.position().add(0, caster.getBbHeight() * 0.8, 0).add(side.scale(Math.sin(g) * far)).add(0, Math.cos(g) * far * 0.8, 0).add(look.scale(-0.5));
    }

    /** Six chains break out of the back, rear up and dive: whoever they wind round can't move and can't mould chakra. */
    static void chains(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        ServerLevel level = ctx.level();
        LivingEntity target = JutsuBehaviors.lookTarget(caster, p.range(), 15);
        if (target == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
            return;
        }
        int hold = Math.round(p.stun() * Math.min(1.5f, ctx.power()));
        CombatSystem.stun(target, 8);
        Arts.sound(level, caster.position(), SoundEvents.CHAIN_BREAK, 1.4f, 0.6f);
        int dive = 6, bite = 9;
        Arts.play(caster, t -> {
            boolean held = t >= bite;
            if (!target.isAlive() || t > bite + hold) {
                return true;
            }
            if (t % 2 == 0 || t < bite + 2) {
                for (int i = 0; i < CHAINS; i++) {
                    Vec3 from = back(caster, i, CHAINS), high = reared(caster, i, CHAINS, 2.6);
                    Vec3 end = t < dive ? from.lerp(high, Math.min(1, t / 4.0)) : target.position().add(0, target.getBbHeight() * (0.25 + 0.11 * i), 0);
                    chain(caster, i, from, end, 0.085, t < dive ? 0.4 : 0.9 + 0.35 * Math.abs(i - 2.5), 6);
                }
            }
            if (t == bite) {
                JutsuEffects.hit(caster, target, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
                CombatSystem.stun(target, hold);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, hold, 9, false, false));
                JutsuEffects.applyEffects(target, p.effect(), p.effectTicks());
                Arts.sound(level, target.position(), SoundEvents.CHAIN_PLACE, 1.6f, 0.5f);
                Arts.sound(level, target.position(), SoundEvents.ANVIL_LAND, 0.5f, 1.5f);
                Arts.show(InkKind.FLASH, InkLook.CHAINS, Arts.chest(target)).size(0.9).life(6).send(level);
                Arts.show(InkKind.SKIRT, InkLook.EARTH, target.position()).size(1.6).wide(0.8).life(18).send(level);
            }
            if (held) {
                target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
                target.hurtMarked = true;
                if (t % 3 == 0) {
                    Arts.show(InkKind.COIL, InkLook.CHAINS, Vec3.ZERO).on(target).size(target.getBbWidth() * 0.62).wide(target.getBbHeight() * 0.95).power(0.085).life(6).key(target, 19).send(level);
                }
            }
            return false;
        });
    }

    /** The same chains as lances: one after the other they shoot out over the shoulders and through whoever stands ahead. */
    static void chainLances(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        ServerLevel level = ctx.level();
        int n = Math.max(3, p.count());
        Vec3[] ends = new Vec3[n];
        Set<UUID> pinned = new HashSet<>();
        Arts.sound(level, caster.position(), SoundEvents.CHAIN_BREAK, 1.4f, 0.7f);
        Arts.play(caster, t -> {
            for (int i = 0; i < n; i++) {
                int from = 5 + i * 3;
                Vec3 root = back(caster, i % CHAINS, CHAINS);
                if (t < from) {
                    chain(caster, i, root, root.lerp(reared(caster, i, n, 2.2), Math.min(1, t / 4.0)), 0.075, 0.4, 5);
                    continue;
                }
                if (t == from) {
                    List<LivingEntity> ahead = Arts.cone(caster, caster.getEyePosition(), caster.getViewVector(1f), p.range(), 28);
                    ahead.sort(Comparator.comparingInt((LivingEntity e) -> pinned.contains(e.getUUID()) ? 1 : 0).thenComparingDouble(caster::distanceToSqr));
                    LivingEntity prey = ahead.isEmpty() ? null : ahead.get(0);
                    Vec3 way = prey != null ? Arts.chest(prey).subtract(root).normalize() : caster.getViewVector(1f).yRot((i - (n - 1) / 2f) * 0.09f);
                    ends[i] = root.add(way.scale(prey != null ? Arts.chest(prey).distanceTo(root) + 1.6 : Arts.free(caster, root, way, p.range())));
                    Arts.show(InkKind.STREAK, InkLook.CHAINS, root).to(ends[i]).size(0.5).life(7).send(level);
                    Arts.sound(level, root, SoundEvents.TRIDENT_THROW, 1f, 0.7f + 0.08f * i);
                    if (prey != null) {
                        pinned.add(prey.getUUID());
                        prey.invulnerableTime = 0;
                        Arts.hit(ctx, prey, 1, way);
                        Arts.show(InkKind.FLASH, InkLook.CHAINS, Arts.chest(prey)).size(0.7).life(5).send(level);
                    }
                }
                if (ends[i] != null && t < 5 + n * 3 + 14) { // they stay in until the last one is through
                    chain(caster, i, root, ends[i], 0.085, 0.12, 5);
                }
            }
            return t > 5 + n * 3 + 14;
        });
    }

    /** Chains come up out of the ground all round and lock over the caster's head: a cage for everyone in it, a roof against what is thrown. */
    static void chainCage(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        ServerLevel level = ctx.level();
        Vec3 at = Arts.ground(level, ElementalBehaviors.aim(caster, p.range()));
        float r = p.radius() * Arts.grow(ctx), high = r * 0.85f;
        int n = 7;
        Arts.sound(level, at, SoundEvents.CHAIN_BREAK, 2f, 0.45f);
        Arts.show(InkKind.SCRIPT, InkLook.WRITING, at).along(new Vec3(r * 0.95, 0, 0)).size(0.4).power(8).life(p.duration()).send(level);
        Arts.show(InkKind.SKIRT, InkLook.EARTH, at).size(r * 1.1).wide(1).life(20).send(level);
        Vfx.quake(level, at, 0.5f, r * 4);
        Arts.goesOn(caster, t -> {
            if (t % 3 == 1) {
                for (int i = 0; i < n; i++) {
                    double g = i * Math.PI / n;
                    Vec3 out = new Vec3(Math.cos(g) * r, 0, Math.sin(g) * r);
                    double up = Math.min(1, t / 9.0);
                    Arts.show(InkKind.CHAIN, InkLook.CHAINS, at.add(out).add(0, -0.3, 0)).to(at.add(out.scale(1 - 2 * up)).add(0, -0.3, 0)).size(0.12).wide(high * 1.2).life(7).key(caster, 20 + i).send(level);
                }
            }
            for (LivingEntity e : Arts.on(caster, at, r, high + 1)) {
                if (t % 10 == 5) {
                    JutsuEffects.applyEffects(e, p.effect(), Math.max(30, p.effectTicks()));
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3, false, false));
                }
                if (t == 9) {
                    Arts.hit(ctx, e, 1, Vec3.ZERO);
                }
                keepIn(e, at, r - 0.5);
            }
            for (Projectile shot : level.getEntitiesOfClass(Projectile.class, new AABB(at, at).inflate(r + 1), q -> q.getOwner() != caster)) {
                if (Math.abs(shot.position().distanceTo(at) - r) < 1.2) {
                    Arts.show(InkKind.FLASH, InkLook.CHAINS, shot.position()).size(0.6).life(5).send(level);
                    shot.discard();
                }
            }
            return t >= p.duration();
        });
    }

    private static void keepIn(LivingEntity e, Vec3 at, double r) {
        Vec3 out = e.position().subtract(at).multiply(1, 0, 1);
        if (out.length() > r) {
            Vec3 in = out.normalize().scale(-0.35);
            e.setDeltaMovement(in.x, Math.min(0.1, e.getDeltaMovement().y), in.z);
            e.hurtMarked = true;
        }
    }

    // ------------------------------------------------------------------ great barriers

    private static final List<Box> BOXES = new ArrayList<>();

    private record Box(ServerLevel level, Vec3 at, float r, float h) {
        boolean holds(Vec3 p, double more) {
            return Math.abs(p.x - at.x) <= r + more && Math.abs(p.z - at.z) <= r + more && p.y >= at.y - 2 && p.y <= at.y + h;
        }
    }

    static int barriers() {
        return BOXES.size();
    }

    /**
     * Four walls and a lid of light. Who is inside stays inside, who is outside stays outside, the caster and friends walk as they like; touching a
     * wall burns, and whatever flies against it is gone.
     */
    static void barrier(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        ServerLevel level = ctx.level();
        boolean red = !p.effect().contains("wither") && ctx.id().getPath().contains("red");
        InkLook look = red ? InkLook.BARRIER : InkLook.VIOLET;
        Vec3 at = p.range() <= 0 ? caster.position() : Arts.ground(level, ElementalBehaviors.aim(caster, p.range()));
        float r = p.radius() * Arts.grow(ctx), h = r * 1.5f;
        Box box = new Box(level, at, r, h);
        BOXES.add(box);
        Set<UUID> inside = new HashSet<>();
        AABB all = new AABB(at.x - r, at.y - 1, at.z - r, at.x + r, at.y + h, at.z + r);
        level.getEntitiesOfClass(LivingEntity.class, all, LivingEntity::isAlive).forEach(e -> inside.add(e.getUUID()));
        Arts.show(InkKind.SCRIPT, look, at).along(new Vec3(r * 0.9, 0, 0)).size(0.45).power(4).life(40).send(level);
        Arts.sound(level, at, SoundEvents.BEACON_ACTIVATE, 2f, 0.55f);
        Arts.sound(level, at, NoirmSounds.FIRE_BURST.get(), 1f, 0.6f);
        Vfx.quake(level, at, 0.5f, r * 4);
        int key = 6000000 + (caster.getId() * 31 + BOXES.size()) % 900000;
        Arts.goesOn(caster, t -> {
            if (t % 4 == 1) {
                Arts.show(InkKind.BARRIER, look, at).size(r).wide(h).power(red ? 1 : 0).life(9).key(key).send(level);
            }
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, all.inflate(1.2, 0, 1.2), e -> e.isAlive() && !e.isSpectator() && JutsuEffects.isTarget(caster, e))) {
                boolean in = inside.contains(e.getUUID()), now = box.holds(e.position(), 0);
                double wall = Math.max(Math.abs(e.getX() - at.x), Math.abs(e.getZ() - at.z)) - r;
                if (in != now || Math.abs(wall) < e.getBbWidth() * 0.5 + 0.15) {
                    Vec3 d = e.position().subtract(at);
                    boolean byX = Math.abs(d.x) > Math.abs(d.z);
                    Vec3 out = byX ? new Vec3(Math.signum(d.x), 0, 0) : new Vec3(0, 0, Math.signum(d.z));
                    double stand = r + (in ? -1 : 1) * (e.getBbWidth() * 0.5 + 0.35);
                    if (in != now) {
                        e.teleportTo(byX ? at.x + out.x * stand : e.getX(), e.getY(), byX ? e.getZ() : at.z + out.z * stand);
                    }
                    Vec3 thrown = out.scale(in ? -0.55 : 0.55);
                    e.setDeltaMovement(thrown.x, 0.12, thrown.z);
                    e.hurtMarked = true;
                    if (t % 5 == 0 || in != now) {
                        JutsuEffects.hit(caster, e, p.damage() * ctx.power(), 0, p.posture(), p.fireSeconds(), Vec3.ZERO);
                        Arts.show(InkKind.FLASH, look, Arts.chest(e).add(out.scale(in ? 0.4 : -0.4))).size(1).life(6).send(level);
                        Arts.sound(level, e.position(), NoirmSounds.FIRE_BURST.get(), 0.6f, 1.5f);
                    }
                }
            }
            for (Projectile shot : level.getEntitiesOfClass(Projectile.class, all.inflate(2))) {
                if (shot.getOwner() == caster || box.holds(shot.position(), 0) == box.holds(shot.position().add(shot.getDeltaMovement()), 0)) {
                    continue;
                }
                Arts.show(InkKind.RINGS, look, shot.position()).along(shot.getDeltaMovement()).size(1.2).wide(0.2).life(9).send(level);
                Arts.show(InkKind.FLASH, look, shot.position()).size(0.9).life(6).send(level);
                shot.discard();
            }
            if (t % 34 == 0) {
                Arts.sound(level, at, SoundEvents.BEACON_AMBIENT, 1.4f, 0.7f);
            }
            if (t >= p.duration() || !caster.isAlive()) {
                BOXES.remove(box);
                Arts.sound(level, at, SoundEvents.BEACON_DEACTIVATE, 1.4f, 0.8f);
                return true;
            }
            return false;
        });
    }

}
