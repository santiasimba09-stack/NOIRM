package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.registry.NoirmBlocks;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.ground.Craters;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.noirm.jutsu.Arts.*;

/** Earth Release, jutsu by jutsu (docs/WAVE_CHAKRA_LOOKS.md). What stands is made of unseen blocks with the drawn rock round them. */
final class EarthArts {
    /** A raised wall falls once less than this share of it still stands. */
    static final float FALLS = 0.45f;
    private static int walls = 0;

    private EarthArts() {}

    /** Keeps the drawn slabs up as long as enough of the blocks behind them stand. {@code facing}: where their face looks. */
    static void slabs(LivingEntity caster, Vec3 foot, Vec3 facing, float wide, float tall, List<BlockPos> blocks, int ticks) {
        slabs(caster, foot, facing, wide, tall, blocks, ticks, InkLook.EARTH, NoirmBlocks.EARTH_WALL.get());
    }

    static void slabs(LivingEntity caster, Vec3 foot, Vec3 facing, float wide, float tall, List<BlockPos> blocks, int ticks, InkLook look, net.minecraft.world.level.block.Block made) {
        ServerLevel level = (ServerLevel) caster.level();
        int key = 0x4000000 + (++walls & 0xFFFF);
        goesOn(caster, t -> {
            if (t % 10 == 1) {
                long left = blocks.stream().filter(b -> level.getBlockState(b).is(made)).count();
                if (t > 14 && left < Math.max(1, blocks.size() * FALLS) || t >= ticks) {
                    blocks.stream().filter(b -> level.getBlockState(b).is(made)).forEach(b -> level.removeBlock(b, false));
                    show(look == InkLook.ICE ? InkKind.SLIVERS : InkKind.STONES, look, foot.add(0, tall * 0.4, 0)).size(wide * 0.45).life(26).send(level);
                    show(InkKind.SKIRT, InkLook.SMOKE, foot).size(wide * 0.6).wide(0.9).life(26).send(level);
                    sound(level, foot, look == InkLook.ICE ? NoirmSounds.ICE_SHATTER.get() : NoirmSounds.EARTH_CRACK.get(), 1f, 0.9f);
                    return true;
                }
                show(InkKind.WALL, look, foot).along(facing).size(tall).wide(wide).life(13).key(key).seed(key).send(level);
            }
            return false;
        });
    }

    /** Stone Fist: the ground makes a fist and throws an uppercut. */
    static void fist(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 at = ground(level, ElementalBehaviors.aim(caster, p.range())), lean = ctx.flatLook().scale(0.35);
        float big = p.radius() * 2.5f * grow(ctx);
        show(InkKind.SKIRT, InkLook.SMOKE, at).size(big * 0.9).wide(0.8).life(24).send(level);
        sound(level, at, NoirmSounds.EARTH_CRACK.get(), 1.8f, 0.7f);
        Vfx.quake(level, at, 0.5f, 16);
        goesOn(caster, t -> {
            double k = t < 3 ? 0 : t < 7 ? (t - 2) / 4.0 : t < 22 ? 1 : 1 - (t - 22) / 8.0, up = big * (-0.7 + 2.1 * k * (2 - k));
            Vec3 fist = at.add(lean.scale(up)).add(0, up, 0);
            show(InkKind.FIST, InkLook.EARTH, fist).along(lean.add(0, 1, 0)).size(big).life(4).key(caster, 18).send(level);
            if (t == 5) {
                show(InkKind.STONES, InkLook.EARTH, at).size(big).life(26).send(level);
                show(InkKind.SHOCK, InkLook.WIND, at.add(0, big, 0)).size(big * 1.6).life(12).send(level);
                sound(level, at, NoirmSounds.BIG_IMPACT.get(), 1.4f, 0.9f);
                for (LivingEntity victim : on(caster, at, p.radius() * grow(ctx) + 0.4, big * 2)) {
                    hit(ctx, victim, 1, ctx.flatLook());
                    victim.setDeltaMovement(lean.x * 0.6, 0.55 + p.knockback() * 0.35, lean.z * 0.6);
                    victim.hurtMarked = true;
                }
            }
            return t >= 30;
        });
    }

    /** Mud Swamp: the ground turns to a bog. Whoever stands in it sinks, slower by the second. */
    static void swamp(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 at = ground(level, ElementalBehaviors.aim(caster, p.range()));
        float wide = p.radius() * 1.35f * grow(ctx);
        int key = 0x4100000 + (++walls & 0xFFFF);
        show(InkKind.SPLASH, InkLook.MUD, at).size(wide * 0.6).life(20).send(level);
        sound(level, at, NoirmSounds.EARTH_RUMBLE.get(), 1.4f, 0.7f);
        goesOn(caster, t -> {
            if (t % 8 == 1) {
                show(InkKind.POOL, InkLook.MUD, at).size(wide).life(12).key(key).send(level);
            }
            for (LivingEntity victim : on(caster, at, wide, 1)) {
                Vec3 v = victim.getDeltaMovement();
                victim.setDeltaMovement(v.x * 0.35, Math.min(v.y, 0), v.z * 0.35);
                victim.hurtMarked = true;
                if (t % 10 == 0) {
                    JutsuEffects.hit(caster, victim, p.damage() * ctx.power(), 0, 4, 0, Vec3.ZERO);
                    JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
                    show(InkKind.SPLASH, InkLook.MUD, victim.position()).size(0.55).life(12).send(level);
                }
            }
            return t >= p.duration();
        });
    }

    /** Earth Prison Dome: rock closes over the prey and drinks its chakra. It can be broken from outside. */
    static void dome(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        ServerLevel level = ctx.level();
        if (prey == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
            return;
        }
        Vec3 at = ground(level, prey.position());
        float r = Math.max(p.radius(), prey.getBbWidth() + 1);
        List<BlockPos> shell = new ArrayList<>();
        BlockPos c = BlockPos.containing(at);
        int n = (int) Math.ceil(r) + 1;
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-n, 0, -n), c.offset(n, n, n))) {
            double d = Math.sqrt(Vec3.atCenterOf(b).subtract(at).multiply(1, 1.05, 1).lengthSqr());
            if (d > r - 0.45 && d <= r + 0.55 && level.getBlockState(b).canBeReplaced() && level.getEntities(null, new AABB(b)).isEmpty()) {
                shell.add(b.immutable());
            }
        }
        int key = 0x4200000 + (++walls & 0xFFFF);
        sound(level, at, NoirmSounds.EARTH_CRACK.get(), 2f, 0.6f);
        Vfx.quake(level, at, 0.6f, 18);
        CombatSystem.stun(prey, 14);
        show(InkKind.STONES, InkLook.EARTH, at).size(r).life(26).send(level);
        goesOn(caster, t -> {
            if (t == 5) {
                shell.removeIf(b -> !level.getBlockState(b).canBeReplaced() || !level.getEntities(null, new AABB(b)).isEmpty());
                shell.forEach(b -> {
                    level.setBlock(b, NoirmBlocks.EARTH_WALL.get().defaultBlockState(), 3);
                    level.scheduleTick(b, NoirmBlocks.EARTH_WALL.get(), p.duration() + 10);
                });
            }
            long left = t <= 5 ? shell.size() : t % 5 == 0 ? shell.stream().filter(b -> level.getBlockState(b).is(NoirmBlocks.EARTH_WALL.get())).count() : shell.size();
            if (t >= p.duration() || !prey.isAlive() || left < shell.size() * 0.8 || prey.position().distanceTo(at) > r + 1.5) {
                shell.stream().filter(b -> level.getBlockState(b).is(NoirmBlocks.EARTH_WALL.get())).forEach(b -> level.removeBlock(b, false));
                show(InkKind.STONES, InkLook.EARTH, at.add(0, r * 0.6, 0)).size(r * 1.1).life(28).send(level);
                show(InkKind.SKIRT, InkLook.SMOKE, at).size(r * 1.3).wide(1).life(28).send(level);
                sound(level, at, NoirmSounds.EARTH_CRACK.get(), 1.6f, 0.8f);
                return true;
            }
            if (t % 8 == 1) {
                show(InkKind.DOME, InkLook.EARTH, at.add(0, -0.1, 0)).size(r + 0.5).life(12).key(key).seed(key).send(level);
            }
            if (t % 10 == 0 && t > 5) { // it drinks
                drain(prey, caster, p.damage() * 3);
                show(InkKind.LINES_UP, InkLook.CHAKRA, at).size(r * 1.6).wide(r * 1.1).life(14).send(level);
                JutsuEffects.hit(caster, prey, p.damage() * ctx.power() * 0.4f, 0, p.posture() * 0.2f, 0, Vec3.ZERO);
            }
            return false;
        });
    }

    private static void drain(LivingEntity from, LivingEntity to, float much) {
        float got = 0;
        if (from instanceof net.minecraft.world.entity.player.Player player) {
            got = com.noirm.player.ShinobiCapability.get(player).map(d -> {
                float g = Math.min(much, d.getChakra());
                d.setChakra(d.getChakra() - g);
                return g;
            }).orElse(0f);
        } else if (from instanceof com.noirm.entity.SparringNinja ninja) {
            got = Math.min(much, ninja.chakra());
            ninja.setChakra(ninja.chakra() - got);
        }
        float back = got * 0.5f;
        if (to instanceof net.minecraft.world.entity.player.Player player) {
            com.noirm.player.ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() + back));
        } else if (to instanceof com.noirm.entity.SparringNinja ninja) {
            ninja.setChakra(ninja.chakra() + back);
        }
    }

    /** Opening Earth: the ground splits from your feet to {@code range} ahead, swallows whoever stands on the line to the waist, and bites shut. */
    static void open(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 way = ctx.flatLook(), from = ground(level, caster.position().add(way.scale(1.4)));
        float wide = p.radius() * grow(ctx);
        int stays = Math.max(24, p.duration());
        Vec3 to = ground(level, from.add(way.scale(p.range())).add(0, 1, 0));
        show(InkKind.CRACK, InkLook.EARTH, from).to(new Vec3(to.x, from.y, to.z)).wide(wide).life(stays).send(level);
        sound(level, from, NoirmSounds.EARTH_CRACK.get(), 2.2f, 0.5f);
        Vfx.quake(level, from, 0.9f, 26);
        Set<LivingEntity> swallowed = new HashSet<>();
        goesOn(caster, t -> {
            double k = p.range() * Math.min(1, t / 9.0);
            for (LivingEntity victim : on(caster, from.add(way.scale(k * 0.5)), k * 0.5 + 1, 1.2)) {
                Vec3 d = victim.position().subtract(from);
                double along = d.dot(way), off = d.subtract(way.scale(along)).horizontalDistance();
                if (along > -0.5 && along < k + 0.5 && off < wide * 0.6 + victim.getBbWidth() * 0.4 && swallowed.add(victim)) {
                    hit(ctx, victim, 0.4f, Vec3.ZERO);
                }
            }
            for (LivingEntity victim : swallowed) {
                if (victim.isAlive() && t < stays - 4) {
                    CombatSystem.stun(victim, 5);
                    Vec3 d = victim.position().subtract(from);
                    Vec3 line = from.add(way.scale(d.dot(way)));
                    victim.setDeltaMovement((line.x - victim.getX()) * 0.25, -0.4, (line.z - victim.getZ()) * 0.25);
                    victim.hurtMarked = true;
                    if (t % 6 == 0) {
                        show(InkKind.STONES, InkLook.EARTH, victim.position()).size(0.8).life(14).send(level);
                    }
                }
            }
            if (t == stays - 4) { // it shuts
                sound(level, from.add(way.scale(p.range() * 0.5)), NoirmSounds.BIG_IMPACT.get(), 2.2f, 0.6f);
                Vfx.quake(level, from, 0.8f, 26);
                for (LivingEntity victim : swallowed) {
                    if (victim.isAlive()) {
                        victim.invulnerableTime = 0;
                        hit(ctx, victim, 1, new Vec3(0, 1, 0));
                        victim.setDeltaMovement(0, 0.5, 0);
                        victim.hurtMarked = true;
                        show(InkKind.STONES, InkLook.EARTH, victim.position()).size(1.6).life(24).send(level);
                    }
                }
                for (int i = 0; i < 4; i++) {
                    show(InkKind.SKIRT, InkLook.SMOKE, from.add(way.scale(p.range() * (0.15 + i * 0.25)))).size(wide * 1.4).wide(1).life(28).send(level);
                }
            }
            return t >= stays;
        });
    }

    /** Sandwich: two slabs of the ground as high as houses rise at both sides of the prey and clap together. */
    static void sandwich(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 25);
        ServerLevel level = ctx.level();
        Vec3[] at = {ground(level, prey != null ? prey.position() : ElementalBehaviors.aim(caster, p.range()))};
        Vec3 way = ctx.flatLook(), side = new Vec3(-way.z, 0, way.x);
        float tall = p.radius() * 1.7f * grow(ctx), wide = p.radius() * 1.9f * grow(ctx), gap = p.radius() * 1.5f * grow(ctx);
        int shuts = 20;
        sound(level, at[0], NoirmSounds.EARTH_RUMBLE.get(), 2.4f, 0.6f);
        Vfx.quake(level, at[0], 0.8f, 28);
        int seed = level.random.nextInt(20000);
        goesOn(caster, t -> {
            if (prey != null && prey.isAlive() && t < 9) {
                at[0] = ground(level, prey.position());
            }
            double k = t < 13 ? 0 : Math.min(1, (t - 13) / (double) (shuts - 13)), off = gap * (1 - k * k) + 0.35;
            if (t <= shuts + 16) {
                for (int s = -1; s <= 1; s += 2) {
                    show(InkKind.WALL, InkLook.EARTH, at[0].add(side.scale(s * off))).along(side.scale(-s)).size(tall).wide(wide).life(4).seed(seed + s).key(caster, 20 + s).send(level);
                }
            }
            if (t < shuts) {
                for (LivingEntity victim : on(caster, at[0], off + 0.5, tall)) { // no way out sideways
                    if (t > 10) {
                        CombatSystem.stun(victim, 4);
                    }
                }
                return false;
            }
            if (t == shuts) {
                for (LivingEntity victim : on(caster, at[0], p.radius() * grow(ctx), tall)) {
                    hit(ctx, victim, 1, Vec3.ZERO);
                }
                show(InkKind.STONES, InkLook.EARTH, at[0].add(0, tall * 0.5, 0)).size(wide * 0.6).life(32).send(level);
                show(InkKind.SHOCK, InkLook.WIND, at[0]).size(wide * 1.5).life(16).send(level);
                show(InkKind.SKIRT, InkLook.SMOKE, at[0]).size(wide).wide(1).life(36).send(level);
                Craters.dig(level, at[0], p.radius() * 0.6f, ctx.power(), Craters.Kind.SLAM);
                sound(level, at[0], NoirmSounds.BIG_IMPACT.get(), 3f, 0.55f);
                Vfx.quake(level, at[0], 1.3f, 36);
            }
            return t > shuts + 18;
        });
    }

    /** The drawn cage round legs the ground has seized ({@link BasicNatureTechniques#headhunter}). */
    static void seized(LivingEntity prey, int ticks) {
        show(InkKind.SPIKE_RING, InkLook.EARTH, ground((ServerLevel) prey.level(), prey.position())).size(prey.getBbHeight() * 0.62).wide(prey.getBbWidth() * 0.7).life(ticks).send(prey.level());
    }
}
