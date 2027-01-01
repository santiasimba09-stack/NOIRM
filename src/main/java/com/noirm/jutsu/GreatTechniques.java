package com.noirm.jutsu;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.combat.CombatSystem;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Large-scale techniques that play out over time:
 * <ul>
 *   <li><b>strike</b>: Kirin. The sky darkens over the target for {@code duration} ticks, then a
 *       colossal bolt falls: everything within {@code radius} is blasted and the ground cratered.</li>
 *   <li><b>wave</b>: a wall of the jutsu's nature ({@code radius} wide each side) rolls forward
 *       {@code range} blocks at {@code speed} blocks a tick, hitting and carrying whatever it passes
 *       (Great Fire Annihilation, Great Waterfall, Pressure Damage).</li>
 *   <li><b>nova</b>: a discharge in every direction around you (Chidori Current).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class GreatTechniques {
    private static final List<Pending> PENDING = new ArrayList<>();

    private GreatTechniques() {}

    private interface Pending {
        /** Returns true when done. */
        boolean tick(long now);
    }

    /** Plays something out over the next ticks: {@code step} gets the game time and returns true when done. */
    static void later(java.util.function.LongPredicate step) {
        PENDING.add(JutsuMeeting.canBeCut(step)::test);
    }

    // ---------------------------------------------------------------- strike (Kirin)

    static void strike(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        JutsuDefinition.Params p = ctx.params();
        LivingEntity target = JutsuBehaviors.lookTarget(caster, p.range(), 25);
        Vec3 at;
        if (target != null) {
            at = target.position();
        } else {
            Vec3 eye = caster.getEyePosition();
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(ctx.look().scale(p.range())), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            at = hit.getType() == HitResult.Type.MISS ? eye.add(ctx.look().scale(p.range())) : hit.getLocation();
        }
        float power = ctx.power();
        int[] countdown = {Math.max(1, p.duration())};
        level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 2f, 0.6f);
        Vec3[] spot = {at};
        later(now -> {
            if (target != null && target.isAlive()) {
                spot[0] = target.position(); // it follows its target, like the dragon it's named for
            }
            Vec3 ground = spot[0];
            if (--countdown[0] > 0) {
                // Gathering: a dark storm and stray bolts in the clouds above.
                Vec3 sky = ground.add(0, 22, 0);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, sky.x, sky.y, sky.z, 12, 4, 0.8, 4, 0.01);
                if (level.random.nextInt(3) == 0) {
                    Vec3 a = sky.add((level.random.nextDouble() - 0.5) * 8, 0, (level.random.nextDouble() - 0.5) * 8);
                    Vec3 b = sky.add((level.random.nextDouble() - 0.5) * 8, -1, (level.random.nextDouble() - 0.5) * 8);
                    com.noirm.vfx.LightningVfx.bolt(level, a, b, Vfx.LIGHTNING, 0.1f, 4, 2, com.noirm.vfx.LightningVfx.GROUND | com.noirm.vfx.LightningVfx.FORKY);
                }
                if (countdown[0] < 8) {
                    // The air under it starts to glow and crackle: the strike is coming.
                    com.noirm.vfx.LightningVfx.pool(level, ground, 2.5f + (8 - countdown[0]) * 0.4f, 3);
                }
                return false;
            }
            float radius = p.radius() * (float) Math.sqrt(Math.max(0.5f, power));
            com.noirm.vfx.LightningVfx.bolt(level, ground.add(0, 45, 0), ground, 0xC8E6FF, 0.9f, 14, 8,
                    com.noirm.vfx.LightningVfx.FORKY | com.noirm.vfx.LightningVfx.IMPACT);
            for (int i = 0; i < 3; i++) {
                Vec3 side = ground.add((level.random.nextDouble() - 0.5) * radius, 0, (level.random.nextDouble() - 0.5) * radius);
                com.noirm.vfx.LightningVfx.bolt(level, ground.add(0, 40, 0), side, Vfx.LIGHTNING, 0.3f, 10, 4,
                        com.noirm.vfx.LightningVfx.FORKY | com.noirm.vfx.LightningVfx.IMPACT);
            }
            com.noirm.vfx.LightningVfx.groundForks(level, ground, radius * 1.6f, 9);
            com.noirm.vfx.LightningVfx.contact(level, ground.add(0, 0.6, 0), 3f);
            com.noirm.vfx.FireVfx.groundDebris(level, ground, radius * 0.7f);
            Vfx.explosion(level, ground, Vfx.palette(Nature.LIGHTNING), radius);
            Vfx.shockwave(level, ground.add(0, 0.2, 0), Vfx.palette(Nature.LIGHTNING), radius * 1.6f);
            level.playSound(null, ground.x, ground.y, ground.z, com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(), SoundSource.WEATHER, 4f, 0.71f);
            level.playSound(null, ground.x, ground.y, ground.z, com.noirm.sound.NoirmSounds.BIG_IMPACT.get(), SoundSource.WEATHER, 3f, 0.77f);
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(ground, ground).inflate(radius),
                    e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && e.position().distanceTo(ground) <= radius + e.getBbWidth())) {
                float falloff = 1f - (float) Math.min(1, victim.position().distanceTo(ground) / (radius + 1));
                Vec3 push = victim.position().subtract(ground);
                JutsuEffects.hit(caster, victim, p.damage() * power * (0.4f + 0.6f * falloff), p.knockback(), p.posture() * power, 0, push);
                if (p.stun() > 0) {
                    CombatSystem.stun(victim, p.stun());
                }
            }
            com.noirm.world.ground.Craters.dig(level, ground, radius * 0.6f, power * 1.5f, com.noirm.world.ground.Craters.Kind.SHOCK);
            Destruction.scorch(level, ground, radius);
            return true;
        });
    }

    // ---------------------------------------------------------------- wave

    static void wave(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        JutsuDefinition.Params p = ctx.params();
        Nature nature = JutsuBehaviors.nature(ctx);
        Vec3 dir = ctx.flatLook();
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        float power = ctx.power() * (0.6f + 0.4f * ctx.charge());
        float halfWidth = p.radius() * (float) Math.sqrt(Math.max(0.5f, power));
        Vec3 origin = caster.position().add(dir.scale(1.5));
        double speed = Math.max(0.2, p.speed());
        Set<LivingEntity> hit = new HashSet<>();
        double[] travelled = {0};
        boolean fire = nature == Nature.FIRE;
        // Water towers over whoever stands before it: a small tsunami.
        double height = fire ? 1.5 + halfWidth * 0.5 : nature == Nature.WATER ? 2.2 + halfWidth * 0.75 : 1.2 + halfWidth * 0.55;
        int life = Math.round((float) (p.range() / speed / com.noirm.vfx.ink.InkPaths.ROLLS)), rolls = Math.round(life * com.noirm.vfx.ink.InkPaths.ROLLS);
        Vec3 from = ElementalBehaviors.ground(level, origin), goal = ElementalBehaviors.ground(level, origin.add(dir.scale(p.range())));
        if (!fire) {
            Arts.show(com.noirm.vfx.ink.InkKind.WAVE, nature == Nature.BOIL ? com.noirm.vfx.ink.InkLook.WATER : com.noirm.vfx.ink.InkLook.of(nature), from).to(goal).size(height).wide(halfWidth * 2.2).life(life).send(level);
            com.noirm.vfx.Vfx.quake(level, origin, 0.6f, halfWidth * 4);
        }
        int[] age = {0};
        later(now -> {
            travelled[0] = fire ? travelled[0] + speed : p.range() * com.noirm.vfx.ink.InkPaths.wave(++age[0], life);
            if ((fire ? travelled[0] > p.range() : age[0] > rolls) || !caster.isAlive()) {
                if (nature == Nature.WATER && caster.isAlive()) {
                    WaterArts.flood(caster, goal, halfWidth, 160);
                }
                return true;
            }
            Vec3 front = origin.add(dir.scale(travelled[0]));
            if (fire) { // a towering wall of flame, taller in the middle
                double step = Math.max(1.0, halfWidth / 8);
                for (double s = -halfWidth; s <= halfWidth; s += step) {
                    com.noirm.vfx.FireVfx.wallSlice(level, front.add(side.scale(s)), height * (1.0 - 0.35 * Math.abs(s) / Math.max(1, halfWidth)), dir, (float) step);
                }
            }
            if (nature == Nature.BOIL && age[0] % 2 == 0) { // it boils as it comes
                for (int i = -1; i <= 1; i++) {
                    Arts.show(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM, front.add(side.scale(i * halfWidth * 0.6 + level.random.nextGaussian())).add(0, height * (0.9 - 0.3 * Math.abs(i)), 0)).size(halfWidth * 0.4).life(20).send(level);
                }
            } else if (nature == Nature.LAVA && age[0] % 4 == 0) { // and leaves this behind
                Arts.show(com.noirm.vfx.ink.InkKind.POOL, com.noirm.vfx.ink.InkLook.LAVA, ElementalBehaviors.ground(level, front)).size(halfWidth * 0.7).life(60).send(level);
            }
            AABB band = new AABB(front.add(side.scale(-halfWidth)).add(0, -1, 0), front.add(side.scale(halfWidth)).add(0, height, 0)).inflate(0.8);
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, band, e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator())) {
                if (hit.add(victim)) {
                    JutsuEffects.hit(caster, victim, p.damage() * power, 0, p.posture() * power, p.fireSeconds(), dir);
                    JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
                }
                // Carried along by the wave.
                victim.setDeltaMovement(dir.scale(p.knockback() * 0.6).add(0, 0.12, 0));
                victim.hurtMarked = true;
            }
            if (now % 3 == 0) {
                switch (nature) {
                    case FIRE -> Destruction.scorch(level, front, halfWidth);
                    case WATER -> Destruction.douse(level, front, halfWidth);
                    default -> Destruction.shatterFragile(level, net.minecraft.core.BlockPos.containing(front.add(0, 1, 0)), (int) Math.ceil(halfWidth));
                }
                level.playSound(null, front.x, front.y, front.z, nature == Nature.WATER ? com.noirm.sound.NoirmSounds.WATER_SPLASH.get()
                        : nature == Nature.FIRE ? com.noirm.sound.NoirmSounds.FIRE_BURST.get() : com.noirm.sound.NoirmSounds.WIND_GUST.get(), SoundSource.PLAYERS, 1f, 0.84f);
            }
            return false;
        });
        JutsuBehaviors.sound(caster, nature == Nature.WATER ? com.noirm.sound.NoirmSounds.WATER_SPLASH.get() : com.noirm.sound.NoirmSounds.FIRE_ROAR.get(), 1.5f, 0.71f);
    }

    // ---------------------------------------------------------------- nova (Chidori Current)

    static void nova(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        JutsuDefinition.Params p = ctx.params();
        Nature nature = JutsuBehaviors.nature(ctx);
        float power = ctx.power();
        float radius = p.radius() * (float) Math.sqrt(Math.max(0.5f, power));
        Vec3 center = caster.position().add(0, caster.getBbHeight() * 0.5, 0);
        Vfx.Palette palette = Vfx.palette(nature);
        Vfx.flash(level, center, palette, radius * 0.8f);
        Vfx.shockwave(level, caster.position().add(0, 0.2, 0), palette, radius);
        if (nature == Nature.LIGHTNING) {
            Arts.show(InkKind.ARCS, InkLook.LIGHTNING, Vec3.ZERO).on(caster).size(caster.getBbWidth()).wide(7).power(caster.getBbHeight()).life(20).send(level);
            for (int i = 0; i < 3; i++) { // it runs out over the ground in three beats, thick and long
                int late = i * 4;
                float r = radius * (1.1f + 0.35f * i);
                Arts.goesOn(caster, t -> {
                    if (t > late) {
                        Arts.show(InkKind.FORKS, InkLook.LIGHTNING, caster.position()).size(r).wide(11).life(11).send(level);
                    }
                    return t > late;
                });
            }
            for (int i = 0; i < 7; i++) {
                double g = i * 0.9 + level.random.nextDouble();
                Vec3 out = new Vec3(Math.cos(g), 0.35 + level.random.nextDouble() * 0.6, Math.sin(g)).scale(radius * 0.9);
                Arts.show(InkKind.BOLT, InkLook.LIGHTNING, center).to(center.add(out)).size(0.12).wide(0.9).power(1).life(12).send(level);
            }
        }
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(radius),
                e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && e.distanceTo(caster) <= radius)) {
            if (nature == Nature.LIGHTNING) {
                Arts.show(InkKind.BOLT, InkLook.LIGHTNING, center).to(Arts.chest(victim)).size(0.17).wide(0.7).power(1).life(12).send(level);
            }
            JutsuEffects.hit(caster, victim, p.damage() * power, p.knockback(), p.posture() * power, p.fireSeconds(), victim.position().subtract(caster.position()));
            if (p.stun() > 0) {
                CombatSystem.stun(victim, p.stun());
            }
            JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
        }
        JutsuBehaviors.sound(caster, com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(), 1f, 1.34f);
    }

    // ---------------------------------------------------------------- ticking

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || PENDING.isEmpty()) {
            return;
        }
        long now = event.getServer().overworld().getGameTime();
        List<Pending> copy = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Iterator<Pending> it = copy.iterator(); it.hasNext(); ) {
            Pending pending = it.next();
            boolean done;
            try {
                done = pending.tick(now);
            } catch (RuntimeException e) {
                Noirm.LOGGER.error("A jutsu effect failed", e);
                done = true;
            }
            if (!done) {
                PENDING.add(pending);
            }
        }
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        PENDING.clear();
    }

    /** How many effects are still playing out (for tests). */
    public static int pending() {
        return PENDING.size();
    }
}
