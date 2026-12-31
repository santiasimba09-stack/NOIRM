package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.registry.NoirmBlocks;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.WoodVfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.vfx.ink.InkPaths;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.noirm.jutsu.Arts.*;

/**
 * Wood Release, jutsu by jutsu (docs/WAVE_CHAKRA_LOOKS.md). Every trunk and root is drawn whole; what can be climbed, hidden behind and broken is
 * unseen timber set along the same line, and once too little of it stands the drawn one falls with it.
 */
final class WoodArts {
    /** How long a Deep Forest stands. */
    static final int FOREST_STANDS = 600;
    /** No trunk grows this close to the caster. */
    static final double CLEAR = 5;
    private static final float FALLS = 0.4f;
    private static int grown = 0;

    private WoodArts() {}

    private static int number() {
        return 0x4400000 + (++grown & 0xFFFFF);
    }

    /** Sets one unseen block if it stands in nobody. */
    static boolean set(ServerLevel level, BlockPos pos, Block block, int ticks) {
        if (!level.getBlockState(pos).canBeReplaced() || !level.getBlockState(pos).getFluidState().isEmpty() || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty()) {
            return false;
        }
        level.setBlock(pos, block.defaultBlockState(), 3);
        level.scheduleTick(pos, block, ticks + level.random.nextInt(8));
        return true;
    }

    /** One that is only drawn. */
    static void drawn(ServerLevel level, Vec3 from, Vec3 to, float thick, float bend, float leaf, int life, int seed) {
        show(InkKind.ROOT, InkLook.WOOD, from).to(to).size(thick).wide(bend).power(leaf).life(life).seed(seed).send(level);
    }

    /** A trunk that is really there, for {@code ticks}. */
    static void trunk(LivingEntity caster, Vec3 foot, Vec3 tip, float thick, float bend, float leaf, boolean blossoms, int ticks) {
        ServerLevel level = (ServerLevel) caster.level();
        int key = number(), seed = key & 0x7FFF;
        float s = InkPaths.seed(seed);
        double len = tip.distanceTo(foot);
        int rising = (int) (6 + len * 0.55);
        List<BlockPos> stands = new ArrayList<>();
        Set<BlockPos> tried = new HashSet<>();
        double[] done = {0};
        goesOn(caster, t -> {
            if (t <= rising) {
                double up = 1 - Math.pow(1 - t / (double) rising, 3);
                AABB spare = caster.getBoundingBox().inflate(0.3);
                for (; done[0] < up; done[0] += 0.7 / len) {
                    Vec3 p = InkPaths.root(foot, tip, done[0], thick, bend, s);
                    double r = Math.max(0.2, InkPaths.rootThick(done[0], thick) * 0.72);
                    BlockPos low = BlockPos.containing(p.subtract(r, r, r)), high = BlockPos.containing(p.add(r, r, r));
                    for (BlockPos b : BlockPos.betweenClosed(low, high)) {
                        if (Vec3.atCenterOf(b).distanceTo(p) <= r + 0.42 && tried.add(b.immutable()) && !new AABB(b).intersects(spare) && set(level, b, NoirmBlocks.TIMBER.get(), ticks)) {
                            stands.add(b.immutable());
                        }
                    }
                }
            }
            boolean end = t >= ticks;
            if (!end && t > rising + 5 && t % 10 == 0) {
                end = stands.size() > 3 && stands.stream().filter(b -> level.getBlockState(b).is(NoirmBlocks.TIMBER.get())).count() < stands.size() * FALLS;
            }
            if (end) {
                stands.stream().filter(b -> level.getBlockState(b).is(NoirmBlocks.TIMBER.get())).forEach(b -> level.removeBlock(b, false));
                for (double k = 0; k <= 1; k += Math.max(0.2, 2.5 / len)) {
                    WoodVfx.crumble(level, InkPaths.root(foot, tip, k, thick, bend, s), 0.6f + thick);
                }
                sound(level, foot, NoirmSounds.WOOD_CREAK.get(), 1.4f, 0.6f);
                return true;
            }
            if (t % 10 == 1) {
                show(InkKind.ROOT, InkLook.WOOD, foot).to(tip).size(thick).wide(bend).power(leaf).edge(blossoms ? 1 : 0).life(18).key(key).seed(seed).send(level);
            }
            return false;
        });
    }

    /** Holds somebody in coils for {@code ticks}. */
    static void hold(LivingEntity caster, LivingEntity prey, InkLook look, float thick, int ticks) {
        CombatSystem.stun(prey, ticks);
        prey.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, false));
        prey.setDeltaMovement(Vec3.ZERO);
        prey.hurtMarked = true;
        goesOn(caster, t -> {
            if (!prey.isAlive() || t > ticks) {
                if (look == InkLook.WOOD) {
                    WoodVfx.crumble((ServerLevel) caster.level(), chest(prey), 0.8f);
                }
                return true;
            }
            if (t % 5 == 1) {
                show(InkKind.COIL, look, Vec3.ZERO).on(prey).size(prey.getBbWidth() * 0.72 + thick * 0.5).wide(prey.getBbHeight()).power(thick).life(7).key(prey, 24).seed(prey.getId() * 31).send(caster.level());
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ the known ones

    /** Root Snare: roots leap along the ground from the caster's feet, one out of the other, and shut round the prey's legs. */
    static void snare(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 18);
        ServerLevel level = ctx.level();
        Vec3 from = caster.position().add(ctx.flatLook().scale(0.9)), to = prey != null ? prey.position() : ground(level, ElementalBehaviors.aim(caster, p.range()));
        int hops = Math.max(2, (int) Math.round(to.distanceTo(from) / 3)), reach = hops * 2 + 2;
        sound(level, from, NoirmSounds.EARTH_RUMBLE.get(), 1.2f, 0.9f);
        Vec3 side = to.subtract(from).cross(new Vec3(0, 1, 0)).normalize();
        goesOn(caster, t -> {
            if (t % 2 == 1 && t / 2 < hops) {
                int i = t / 2;
                for (int k = -1; k <= 1; k += 2) {
                    Vec3 a = ground(level, from.lerp(to, i / (double) hops).add(side.scale(k * 0.45))).add(0, -0.3, 0), b = ground(level, from.lerp(to, (i + 1.15) / hops).add(side.scale(-k * 0.35))).add(0, -0.3, 0);
                    drawn(level, a, b, 0.2f, 0.9f + 0.4f * (i % 2), 0, 50 - t, t * 77 + k);
                }
                show(InkKind.STONES, InkLook.EARTH, ground(level, from.lerp(to, (i + 1) / (double) hops))).size(0.7).life(20).send(level);
                sound(level, from.lerp(to, i / (double) hops), NoirmSounds.WOOD_CREAK.get(), 0.9f, 1.1f);
            }
            if (t == reach) {
                WoodVfx.emerge(level, to, 1.2f);
                sound(level, to, NoirmSounds.WOOD_BURST.get(), 1.2f, 0.8f);
                List<LivingEntity> caught = prey != null && prey.position().distanceTo(to) < 3 ? List.of(prey) : on(caster, to, 1.5, 2);
                for (LivingEntity victim : caught) {
                    JutsuEffects.hit(caster, victim, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
                    JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
                    hold(caster, victim, InkLook.WOOD, 0.11f, Math.round(p.stun() * Math.min(1.5f, ctx.power())));
                }
            }
            return t >= reach;
        });
    }

    /** Wood Binding: four great roots bow out of the ground round the prey, bite down beside it, and the rest wind up it to the neck. */
    static void binding(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 15);
        ServerLevel level = ctx.level();
        if (prey == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
            return;
        }
        int ticks = Math.round(p.stun() * Math.min(1.5f, ctx.power()));
        Vec3 at = prey.position();
        float r = 1.7f + prey.getBbWidth(), h = prey.getBbHeight();
        WoodVfx.emerge(level, at, 2);
        sound(level, at, NoirmSounds.WOOD_BURST.get(), 1.5f, 0.7f);
        for (int i = 0; i < 5; i++) {
            double g = i * Mth.TWO_PI / 5 + 0.4;
            Vec3 foot = ground(level, at.add(Math.cos(g) * r, 0.5, Math.sin(g) * r)).add(0, -0.4, 0);
            drawn(level, foot, at.add(Math.cos(g + 2.6) * 0.5, h * 0.35, Math.sin(g + 2.6) * 0.5), 0.3f, h * 0.9f, i % 2 == 0 ? 0.6f : 0, ticks, i * 311 + prey.getId());
        }
        JutsuEffects.hit(caster, prey, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
        JutsuEffects.applyEffects(prey, p.effect(), p.effectTicks());
        hold(caster, prey, InkLook.WOOD, 0.17f, ticks);
    }

    /** Cutting branches: they run at the prey underground and come up as a thicket of spears, bigger each time. */
    static void spears(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 from = caster.position().add(ctx.flatLook().scale(1.5)), to = ground(level, ElementalBehaviors.aim(caster, p.range()));
        float big = p.radius() * grow(ctx);
        Vec3 way = to.subtract(from).multiply(1, 0, 1).normalize();
        int steps = from.distanceTo(to) < 5 ? 2 : 3;
        Set<LivingEntity> hit = new HashSet<>();
        goesOn(caster, t -> {
            if (t % 4 == 1) {
                int i = t / 4 + 1;
                boolean last = i == steps;
                float k = last ? 1 : 0.4f + 0.18f * i;
                Vec3 at = ground(level, from.lerp(to, i / (double) steps));
                show(InkKind.STAKES, InkLook.WOOD, at).along(way).size(big * 1.9 * k).wide(big * 1.25 * k).life(last ? 46 : 38).send(level);
                sound(level, at, NoirmSounds.WOOD_BURST.get(), last ? 1.7f : 0.9f, last ? 0.75f : 1.1f);
                Vfx.quake(level, at, last ? 0.6f : 0.25f, 14);
                for (LivingEntity victim : on(caster, at, big * 1.05 * k, 3)) {
                    if (hit.add(victim)) {
                        hit(ctx, victim, last ? 1 : 0.7f, way);
                        Vec3 v = victim.getDeltaMovement();
                        victim.setDeltaMovement(v.x * 0.4, Math.max(v.y, p.knockback() * (last ? 1 : 0.5)), v.z * 0.4);
                        victim.hurtMarked = true;
                    }
                }
            }
            return t >= steps * 4;
        });
    }

    /** Wood Locking Wall: ribs of wood close over the caster and whoever stands with them. */
    static void house(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 at = ground(level, caster.position());
        float r = Mth.clamp(p.radius() * grow(ctx), 2.5f, 6f), h = r * 1.02f;
        ribs(caster, at, r, h, p.duration());
        sound(level, at, NoirmSounds.EARTH_RUMBLE.get(), 1.6f, 0.71f);
    }

    /** The drawn ribs with a shell of timber in them. */
    static void ribs(LivingEntity caster, Vec3 at, float r, float h, int ticks) {
        ServerLevel level = (ServerLevel) caster.level();
        int key = number(), n = (int) Math.ceil(r) + 1;
        List<BlockPos> shell = new ArrayList<>();
        BlockPos c = BlockPos.containing(at);
        for (BlockPos b : BlockPos.betweenClosed(c.offset(-n, 0, -n), c.offset(n, n, n))) {
            double d = Math.sqrt(Vec3.atCenterOf(b).subtract(at).multiply(1, r / h, 1).lengthSqr());
            if (d > r - 0.5 && d <= r + 0.5) {
                shell.add(b.immutable());
            }
        }
        WoodVfx.emerge(level, at, r * 0.7f);
        int[] stood = {0};
        goesOn(caster, t -> {
            if (t <= 9) {
                int y = t - 1;
                shell.stream().filter(b -> b.getY() - c.getY() == y).forEach(b -> stood[0] += set(level, b, NoirmBlocks.TIMBER.get(), ticks) ? 1 : 0);
                sound(level, at, NoirmSounds.WOOD_CREAK.get(), 1f, 0.5f + t * 0.06f);
            }
            if (t >= ticks || t > 14 && t % 10 == 0 && shell.stream().filter(b -> level.getBlockState(b).is(NoirmBlocks.TIMBER.get())).count() < stood[0] * FALLS) {
                shell.stream().filter(b -> level.getBlockState(b).is(NoirmBlocks.TIMBER.get())).forEach(b -> level.removeBlock(b, false));
                for (int i = 0; i < 6; i++) {
                    WoodVfx.crumble(level, at.add(Math.cos(i * 1.05) * r * 0.8, h * (0.3 + 0.12 * i), Math.sin(i * 1.05) * r * 0.8), 1.3f);
                }
                sound(level, at, NoirmSounds.WOOD_BURST.get(), 1.2f, 1f);
                return true;
            }
            if (t % 10 == 1) {
                show(InkKind.RIBS, InkLook.WOOD, at).size(r + 0.35).wide(h + 0.4).life(13).key(key).seed(key).send(level);
            }
            return false;
        });
    }

    /** One tree of a forest: where, how thick, how tall, when. */
    private record Tree(Vec3 foot, Vec3 tip, float thick, int when) {}

    /**
     * Deep Forest Emergence: the ground tears open and a wall of trees thicker than houses rolls from the caster over the prey and far beyond. Roots as
     * thick as a man come after whoever is in it, wind round them and crush. It stands long after.
     */
    static void forest(JutsuContext ctx) {
        forest(ctx, false);
    }

    /** World of Flowering Trees: the same forest in bloom. Its pollen hangs between the trunks and puts to sleep whoever breathes it. */
    static void flowers(JutsuContext ctx) {
        forest(ctx, true);
    }

    private static void forest(JutsuContext ctx, boolean blossoms) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        ServerLevel level = ctx.level();
        RandomSource random = level.random;
        Vec3 heart = ground(level, prey != null ? prey.position() : ElementalBehaviors.aim(caster, p.range()));
        float r = Mth.clamp(p.radius() * grow(ctx), 5f, 18f);
        List<Tree> trees = new ArrayList<>();
        for (int i = 0; i < p.count() * 6 && trees.size() < Math.max(4, p.count()); i++) {
            double g = random.nextDouble() * Math.PI * 2, d = trees.isEmpty() ? 1.2 : r * Math.sqrt(0.06 + 0.94 * random.nextDouble());
            Vec3 at = heart.add(Math.cos(g) * d, 0, Math.sin(g) * d), foot = ground(level, at.add(0, 4, 0));
            if (foot.distanceTo(caster.position()) < CLEAR || !solid(level, foot.add(0, -0.4, 0)) || trees.stream().anyMatch(t -> t.foot().distanceTo(foot) < 3.4)) {
                continue;
            }
            boolean great = trees.size() % 3 != 2;
            double tall = (great ? 15 + random.nextInt(8) : 9 + random.nextInt(4)) * Math.min(1.5, grow(ctx));
            Vec3 lean = foot.subtract(caster.position()).multiply(1, 0, 1).normalize().scale(tall * 0.16).add(random.nextGaussian() * 1.2, 0, random.nextGaussian() * 1.2);
            trees.add(new Tree(foot.add(0, -0.6, 0), foot.add(lean).add(0, tall, 0), great ? 1.25f + random.nextFloat() * 0.5f : 0.7f + random.nextFloat() * 0.25f, 0));
        }
        double nearest = trees.stream().mapToDouble(t -> t.foot().distanceTo(caster.position())).min().orElse(0);
        trees.replaceAll(t -> new Tree(t.foot(), t.tip(), t.thick(), 4 + (int) ((t.foot().distanceTo(caster.position()) - nearest) * 0.9)));
        trees.sort(Comparator.comparingInt(Tree::when));
        int stands = Math.max(FOREST_STANDS, p.duration());
        Set<LivingEntity> thrown = new HashSet<>();
        sound(level, heart, SoundEvents.WARDEN_EMERGE, 3f, 0.5f);
        sound(level, caster.position(), NoirmSounds.EARTH_RUMBLE.get(), 3f, 0.6f);
        WoodVfx.gather(level, Arts.hands(caster));
        goesOn(caster, t -> {
            if (t % 4 == 1 && t < 30) {
                Vfx.quake(level, heart, 1.1f, r * 4);
                sound(level, heart, NoirmSounds.EARTH_RUMBLE.get(), 2f, 0.55f);
            }
            for (Tree tree : trees) {
                if (tree.when() != t) {
                    continue;
                }
                trunk(caster, tree.foot(), tree.tip(), tree.thick(), 0, blossoms ? 1.15f : 0.85f, blossoms, stands - t);
                WoodVfx.emerge(level, tree.foot().add(0, 0.6, 0), 1.6f + tree.thick());
                sound(level, tree.foot(), NoirmSounds.WOOD_BURST.get(), 1.8f, 0.45f + random.nextFloat() * 0.2f);
                for (int i = 0; i < 2; i++) { // roots looping out of the ground between the trees
                    double g = random.nextDouble() * Math.PI * 2, d = 4 + random.nextDouble() * 4;
                    Vec3 end = ground(level, tree.foot().add(Math.cos(g) * d, 3, Math.sin(g) * d)).add(0, -0.5, 0);
                    drawn(level, tree.foot(), end, 0.32f + random.nextFloat() * 0.35f, 1.6f + random.nextFloat() * 2.4f, 0, stands - t, random.nextInt(9999));
                }
                double reach = tree.thick() + 1.5;
                for (LivingEntity victim : on(caster, tree.foot(), reach, 3.5)) {
                    boolean first = thrown.add(victim);
                    hit(ctx, victim, first ? 1 : 0.4f, victim.position().subtract(tree.foot()));
                    Vec3 v = victim.getDeltaMovement();
                    victim.setDeltaMovement(v.x * 0.3, Math.max(v.y, p.knockback()), v.z * 0.3);
                    victim.hurtMarked = true;
                    WoodDragon.hitStop(victim, 3);
                }
            }
            if (t == 26 || t == 26 + p.duration() / 2) { // the roots come for them
                for (LivingEntity victim : on(caster, heart, r, 8)) {
                    if (blossoms) {
                        continue;
                    }
                    Vec3 at = victim.position();
                    for (int i = 0; i < 3; i++) {
                        double g = random.nextDouble() * 6.28;
                        drawn(level, ground(level, at.add(Math.cos(g) * 3.2, 1, Math.sin(g) * 3.2)).add(0, -0.4, 0), at.add(0, victim.getBbHeight() * 0.4, 0), 0.26f, 2.6f, 0, 44, random.nextInt(9999));
                    }
                    JutsuEffects.hit(caster, victim, p.damage() * ctx.power() * 0.35f, 0, p.posture() * ctx.power() * 0.5f, 0, Vec3.ZERO);
                    hold(caster, victim, InkLook.WOOD, 0.16f, 40);
                    sound(level, at, NoirmSounds.WOOD_CREAK.get(), 1.4f, 0.6f);
                }
            }
            if (t % 10 == 0 && t < 26 + p.duration()) {
                for (LivingEntity victim : on(caster, heart, r, 8)) {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 25, 1, false, false));
                    JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
                    if (blossoms && t > 30 && t % 40 == 0) {
                        CombatSystem.stun(victim, 30);
                        victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false));
                        victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, false));
                    }
                }
                if (blossoms && t > 20) {
                    show(InkKind.MIST, InkLook.COLOR, heart).edge(0xF6D6A0).size(r).wide(2.2).power(0.7).life(14).key(caster, 25).send(level);
                }
            }
            return t >= 26 + p.duration();
        });
    }

    // ------------------------------------------------------------------ the new ones

    /** Great Forest: the caster's arm turns to wood and bursts out in branches that fork toward the prey and run it through. */
    static void arm(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        ServerLevel level = ctx.level();
        Vec3 look = ctx.look(), from = Arts.hands(caster), to = prey != null ? chest(prey) : from.add(look.scale(free(caster, from, look, p.range())));
        Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look);
        sound(level, from, NoirmSounds.WOOD_BURST.get(), 1.6f, 0.9f);
        sound(level, from, NoirmSounds.WOOD_CREAK.get(), 1.6f, 0.7f);
        float len = (float) from.distanceTo(to);
        for (int i = 0; i < 7; i++) {
            double g = i * 0.898, out = i == 0 ? 0 : 0.5 + len * 0.14;
            Vec3 end = to.add(side.scale(Math.cos(g) * out)).add(up.scale(Math.sin(g) * out * 0.7)).add(look.scale(i == 0 ? 1 : -0.6 + 0.4 * (i % 3)));
            drawn(level, from, end, i == 0 ? 0.3f : 0.17f, i == 0 ? 0.3f : 0.6f * (float) Math.sin(g), 0, 48 - i, i * 531 + caster.getId());
        }
        int arrives = (int) (4 + len * 0.3);
        play(caster, t -> {
            if (t == arrives) {
                show(InkKind.STAKES, InkLook.WOOD, to.add(look.scale(-0.8))).along(look).size(2).wide(1).life(24).send(level);
                Set<LivingEntity> hit = new HashSet<>();
                for (double d = 1; d <= len + 1; d += 1) {
                    for (LivingEntity victim : near(caster, from.add(to.subtract(from).normalize().scale(d)), 0.7 + d * 0.1)) {
                        if (hit.add(victim)) {
                            hit(ctx, victim, 1, look);
                            show(InkKind.SLIVERS, InkLook.WOOD, chest(victim)).size(0.9).life(18).send(level);
                        }
                    }
                }
                Vfx.quake(level, to, 0.4f, 14);
            }
            return t >= arrives;
        });
    }

    /** Laughing Buddha: hands as large as houses come up on both sides of the prey, and clap. */
    static void hands(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        ServerLevel level = ctx.level();
        Vec3[] at = {ground(level, prey != null ? prey.position() : ElementalBehaviors.aim(caster, p.range()))};
        float big = p.radius() * 2.4f * grow(ctx);
        Vec3 side = ctx.flatLook().cross(new Vec3(0, 1, 0)).normalize();
        int claps = Math.max(1, p.count()), first = 18, each = 14, over = first + claps * each;
        sound(level, at[0], NoirmSounds.EARTH_RUMBLE.get(), 2.2f, 0.6f);
        for (int k = -1; k <= 1; k += 2) {
            WoodVfx.emerge(level, ground(level, at[0].add(side.scale(k * big * 0.95))), big * 0.4f);
        }
        goesOn(caster, t -> {
            if (prey != null && prey.isAlive() && t < first - 5) {
                at[0] = at[0].lerp(ground(level, prey.position()), 0.4);
            }
            int now = t - first;
            double apart, rise = Math.min(1, t / 12.0), sink = Math.max(0, (t - over) / 14.0);
            if (now < -4) {
                apart = 0.95;
            } else {
                int in = Math.floorMod(now + 4, each);
                apart = t > over ? 0.6 : in < 5 ? Mth.lerp(Math.pow(in / 4.0, 2), 0.95, 0.12) : in < 8 ? 0.12 : Mth.lerp((in - 7) / 6.0, 0.12, 0.95);
            }
            for (int k = -1; k <= 1; k += 2) {
                Vec3 wrist = at[0].add(side.scale(k * big * apart)).add(0, big * (0.25 - 1.5 * Math.pow(1 - rise, 2) - 1.6 * sink), 0);
                show(InkKind.HAND, InkLook.WOOD, wrist).along(side.scale(-k)).size(big).wide(big * 0.7).power(apart < 0.2 ? 0.12 : 0).life(4).key(caster, 26 + (k + 1) / 2).seed(40 + k).send(level);
            }
            if (now >= 0 && now % each == 0 && now / each < claps) {
                Vec3 palm = at[0].add(0, big * 0.45, 0);
                sound(level, at[0], NoirmSounds.BIG_IMPACT.get(), 2.4f, 0.7f);
                sound(level, at[0], NoirmSounds.WOOD_BURST.get(), 2f, 0.6f);
                show(InkKind.RINGS, InkLook.WIND, palm).along(side).size(big * 1.5).wide(big * 0.4).life(12).send(level);
                show(InkKind.SLIVERS, InkLook.WOOD, palm).size(big * 0.6).life(24).send(level);
                show(InkKind.SKIRT, InkLook.SMOKE, at[0]).size(big * 1.1).wide(1).life(30).send(level);
                Vfx.quake(level, at[0], 1.1f, 34);
                for (LivingEntity victim : on(caster, at[0], big * 0.55, big)) {
                    hit(ctx, victim, 1f / (now / each + 1), Vec3.ZERO);
                    WoodDragon.hitStop(victim, 6);
                }
            }
            return t >= over + 14;
        });
    }

    /** Four-Pillar Prison: four posts with a beast's face come up round the prey, bars grow between them, a roof falls shut. */
    static void prison(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster(), prey = JutsuBehaviors.lookTarget(caster, p.range(), 18);
        ServerLevel level = ctx.level();
        if (prey == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
            return;
        }
        Vec3 at = ground(level, prey.position());
        float r = Math.max(p.radius(), prey.getBbWidth() * 0.5f + 1.4f), h = Math.max(3.4f, prey.getBbHeight() + 1.2f);
        int ticks = p.duration();
        CombatSystem.stun(prey, 16);
        prey.setDeltaMovement(Vec3.ZERO);
        prey.hurtMarked = true;
        WoodVfx.emerge(level, at, r);
        sound(level, at, NoirmSounds.WOOD_BURST.get(), 1.8f, 0.6f);
        Vec3[] corner = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            corner[i] = at.add((i == 0 || i == 3 ? -1 : 1) * r, -0.5, (i < 2 ? -1 : 1) * r);
            drawn(level, corner[i], corner[i].add(0, h + 1.1, 0), 0.42f, 0, 0, ticks, 900 + i);
        }
        int n = Math.max(2, Math.round(r * 2 / 0.72f));
        goesOn(caster, t -> {
            if (t == 5) {
                for (int i = 0; i < 4; i++) {
                    Vec3 a = corner[i], b = corner[(i + 1) % 4];
                    for (int j = 1; j < n; j++) {
                        Vec3 foot = a.lerp(b, j / (double) n);
                        drawn(level, foot, foot.add(0, h + 0.5, 0), 0.13f, 0, 0, ticks - 5, i * 50 + j);
                    }
                    drawn(level, a.add(0, h + 0.4, 0), b.add(0, h + 0.4, 0), 0.24f, 0.1f, 0, ticks - 5, i * 91);
                }
                sound(level, at, NoirmSounds.WOOD_CREAK.get(), 1.4f, 0.8f);
            }
            if (t == 9) {
                for (int j = 0; j <= n; j++) {
                    drawn(level, corner[0].lerp(corner[1], j / (double) n).add(0, h + 0.45, 0), corner[3].lerp(corner[2], j / (double) n).add(0, h + 0.45, 0), 0.17f, 0.35f, 0, ticks - 9, j * 17);
                }
                int m = Math.round(r);
                BlockPos c = BlockPos.containing(at.add(0, 0.2, 0));
                for (BlockPos b : BlockPos.betweenClosed(c.offset(-m, 0, -m), c.offset(m, (int) h, m))) {
                    if (Math.max(Math.abs(b.getX() - c.getX()), Math.abs(b.getZ() - c.getZ())) == m || b.getY() - c.getY() == (int) h) {
                        set(level, b.immutable(), NoirmBlocks.TIMBER.get(), ticks - 9);
                    }
                }
                JutsuEffects.hit(caster, prey, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), 0, Vec3.ZERO);
            }
            if (t > 9 && t % 10 == 0 && prey.isAlive() && prey.position().distanceTo(at) < r + 1) { // it holds chakra down
                JutsuEffects.applyEffects(prey, p.effect(), p.effectTicks());
            }
            return t >= ticks;
        });
    }
}
