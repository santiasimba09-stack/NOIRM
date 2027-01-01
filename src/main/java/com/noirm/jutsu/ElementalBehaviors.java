package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * More building blocks for nature jutsu, shared by the basic natures and their combinations.
 * Each reads its numbers from the jutsu's {@code params}; {@code block} gives it a look (oak logs
 * for Wood, packed ice for Ice, black sand for Magnet).
 * <ul>
 *   <li><b>bind</b>: catch the enemy you look at: damage, a {@code stun}, held in place.</li>
 *   <li><b>pillar</b>: spikes erupt under where you aim: everyone within {@code radius} is hurt
 *       and thrown up by {@code knockback}.</li>
 *   <li><b>cloud</b>: a lingering area ({@code radius}, {@code duration}) that hurts every 10
 *       ticks and applies {@code effect}.</li>
 *   <li><b>rain</b>: {@code count} strikes fall at random over an area during {@code duration}.</li>
 *   <li><b>beam</b>: {@code count} instant lines up to {@code range}, piercing; a {@code radius}
 *       blows up where they end.</li>
 *   <li><b>buff</b>: {@code effect} on yourself for {@code duration}, with an aura.</li>
 * </ul>
 */
public final class ElementalBehaviors {
    /** How high a thunder cloud hangs over what it strikes. */
    static final double CLOUD_HANGS = 9;

    private ElementalBehaviors() {}

    static void bind(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        LivingEntity target = JutsuBehaviors.lookTarget(caster, p.range(), 15);
        if (target == null) {
            JutsuBehaviors.message(caster, Component.translatable("message.noirm.jutsu.no_target"));
            return;
        }
        ParticleOptions look = look(ctx);
        if (JutsuBehaviors.nature(ctx) == com.noirm.clan.Nature.LIGHTNING) {
            lightningBind(ctx, target);
            return;
        }
        com.noirm.vfx.Vfx.gather(ctx.level(), target.position().add(0, target.getBbHeight() / 2, 0), com.noirm.vfx.Vfx.palette(JutsuBehaviors.nature(ctx)), 2f, 24);
        com.noirm.vfx.Vfx.spiral(ctx.level(), target.position(), com.noirm.vfx.Vfx.palette(JutsuBehaviors.nature(ctx)),
                target.getBbWidth() * 0.8f + 0.2f, target.getBbHeight() + 0.3f, 2.5f);
        JutsuEffects.hit(caster, target, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), p.fireSeconds(), Vec3.ZERO);
        int hold = Math.round(p.stun() * Math.min(1.5f, ctx.power()));
        CombatSystem.stun(target, hold);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, hold, 9, false, false));
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        JutsuEffects.applyEffects(target, p.effect(), p.effectTicks());
        // It grows up around them, then holds them for as long as they're stuck.
        for (double y = 0; y < target.getBbHeight() + 0.4; y += 0.25) {
            JutsuEffects.particlesAt(ctx.level(), target.position().add(0, y, 0), look, 10, target.getBbWidth() * 0.6, 0.02);
        }
        JutsuAreas.add(new JutsuAreas.Area(ctx.level(), target.position(), target, caster, JutsuAreas.Mode.AURA,
                target.getBbWidth(), ctx.level().getGameTime() + hold, 0, 0, "", 0, 0, look));
        JutsuBehaviors.sound(target, JutsuBehaviors.castSound(JutsuBehaviors.nature(ctx)), 1f, 0.7f);
    }

    /**
     * A lightning bind (Thunder Snare): a forking bolt leaps from the caster's hand to the target,
     * rings of arcs snap shut around them, and while they're held the arcs keep crawling over them.
     * Same rules as any bind (damage, posture, stun, slowness), its own look.
     */
    private static void lightningBind(JutsuContext ctx, LivingEntity target) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        Vec3 hand = caster.getEyePosition().add(caster.getViewVector(1f).scale(0.6)).add(0, -0.4, 0);
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.55, 0);
        for (int i = -1; i <= 1; i++) { // three cords of it from the hand
            Arts.show(InkKind.BOLT, InkLook.LIGHTNING, hand).to(chest.add(0, i * target.getBbHeight() * 0.28, 0)).size(i == 0 ? 0.16 : 0.09).wide(0.7).power(0.7).life(12).send(ctx.level());
        }
        Arts.show(InkKind.FLASH, InkLook.LIGHTNING, chest).size(1.6).life(6).send(ctx.level());
        Arts.show(InkKind.FORKS, InkLook.LIGHTNING, target.position()).size(3).wide(6).life(12).send(ctx.level());
        JutsuEffects.hit(caster, target, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), p.fireSeconds(), Vec3.ZERO);
        int hold = Math.round(p.stun() * Math.min(1.5f, ctx.power()));
        CombatSystem.stun(target, hold);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, hold, 9, false, false));
        target.setDeltaMovement(Vec3.ZERO);
        target.hurtMarked = true;
        JutsuEffects.applyEffects(target, p.effect(), p.effectTicks());
        Arts.show(InkKind.ARCS, InkLook.LIGHTNING, Vec3.ZERO).on(target).size(target.getBbWidth() * 1.1).wide(7).power(target.getBbHeight()).life(hold).send(ctx.level());
        Arts.goesOn(caster, t -> { // rings of it stay shut round arms and legs
            if (t % 6 == 1) {
                for (int i = 0; i < 3; i++) {
                    Arts.show(InkKind.HOOP, InkLook.LIGHTNING, new Vec3(0, target.getBbHeight() * (0.2 + 0.28 * i), 0)).on(target).size(target.getBbWidth() * 0.85).wide(0.07).life(9).key(target, 27 + i).send(ctx.level());
                }
            }
            return t >= hold || !target.isAlive();
        });
        JutsuBehaviors.sound(target, JutsuBehaviors.castSound(JutsuBehaviors.nature(ctx)), 1f, 0.7f);
        ctx.level().playSound(null, target.getX(), target.getY(), target.getZ(), com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 0.4f, 1.8f);
    }

    static void pillar(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        Vec3 at = ground(ctx.level(), aim(caster, p.range()));
        float radius = Math.max(0.8f, p.radius()) * Arts.grow(ctx);
        com.noirm.vfx.Vfx.Palette palette = com.noirm.vfx.Vfx.palette(JutsuBehaviors.nature(ctx));
        InkLook what = InkLook.of(JutsuBehaviors.nature(ctx));
        float tall = 1.6f + radius * 1.15f;
        Arts.show(InkKind.SPIKES, what, at).size(tall * 1.25).wide(radius * 1.05).power(1).life(44).send(ctx.level());
        Arts.show(InkKind.SPIKE_RING, what, at).size(tall * 0.55).wide(radius * 1.35).life(40).send(ctx.level());
        Arts.show(InkKind.STONES, InkLook.EARTH, at).size(radius).life(26).send(ctx.level());
        com.noirm.vfx.Vfx.quake(ctx.level(), at, 0.5f, 14);
        if (JutsuBehaviors.nature(ctx) == com.noirm.clan.Nature.EXPLOSION || JutsuBehaviors.nature(ctx) == com.noirm.clan.Nature.DUST) {
            com.noirm.world.Destruction.natureImpact(ctx.level(), at, JutsuBehaviors.nature(ctx), radius, ctx.power());
            com.noirm.vfx.Vfx.explosion(ctx.level(), at.add(0, 0.5, 0), palette, radius);
            ctx.level().sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 3, radius * 0.4, 0.3, radius * 0.4, 0);
        }
        AABB box = new AABB(at, at).inflate(radius, 2.5, radius);
        for (LivingEntity victim : ctx.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && horizontal(e.position(), at) <= radius + e.getBbWidth() / 2)) {
            JutsuEffects.hit(caster, victim, p.damage() * ctx.power(), 0, p.posture() * ctx.power(), p.fireSeconds(), Vec3.ZERO);
            Vec3 motion = victim.getDeltaMovement();
            victim.setDeltaMovement(motion.x, Math.max(motion.y, p.knockback()), motion.z);
            victim.hurtMarked = true;
            JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
            if (p.stun() > 0) {
                CombatSystem.stun(victim, p.stun());
            }
        }
        JutsuBehaviors.sound(caster, JutsuBehaviors.castSound(JutsuBehaviors.nature(ctx)), 1.2f, 0.6f);
    }

    static void cloud(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        Vec3 at = p.range() <= 0 ? caster.position() : ground(ctx.level(), aim(caster, p.range()));
        if (p.block().contains("mud")) {
            com.noirm.world.Destruction.swamp(ctx.level(), at, p.radius());
        }
        com.noirm.clan.Nature nature = JutsuBehaviors.nature(ctx);
        InkLook what = p.effect().contains("poison") ? InkLook.POISON : nature == com.noirm.clan.Nature.BOIL ? InkLook.ACID
                : p.block().contains("black_concrete") ? InkLook.BUGS : p.block().contains("gray_concrete") ? InkLook.SMOKE : InkLook.of(nature);
        if (what == InkLook.BUGS) { // the hive closes over them
            Arts.show(InkKind.MASS, what, at.add(0, 1, 0)).size(p.radius() * 0.72).wide(1.05).life(p.duration()).send(ctx.level());
        } else {
            boolean smoke = what == InkLook.SMOKE;
            Arts.show(InkKind.MIST, what, at).size(p.radius() * 1.1).wide(smoke ? 2.4 : 1.5).power(smoke ? 2.2 : 1.5).life(p.duration()).send(ctx.level());
        }
        Arts.show(InkKind.JET, what, Arts.mouth(caster)).to(at.add(0, 0.8, 0)).size(p.radius() * 0.6).life(14).send(ctx.level());
        JutsuAreas.add(new JutsuAreas.Area(ctx.level(), at, null, caster, JutsuAreas.Mode.CLOUD, p.radius(),
                ctx.level().getGameTime() + p.duration(), 10, p.damage() * ctx.power(), p.effect(), Math.max(20, p.effectTicks()), 0, look(ctx)));
        JutsuBehaviors.sound(caster, SoundEvents.FIRE_EXTINGUISH, 1f, 0.6f);
    }

    static void rain(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        Vec3 at = ground(ctx.level(), aim(caster, p.range()));
        int interval = Math.max(1, p.duration() / Math.max(1, p.count()));
        com.noirm.vfx.KekkeiVfxA.cloud(ctx.level(), at.add(0, CLOUD_HANGS, 0), p.radius() * 1.25f, p.duration() + 14);
        JutsuAreas.add(new JutsuAreas.Area(ctx.level(), at, null, caster, JutsuAreas.Mode.RAIN, p.radius(),
                ctx.level().getGameTime() + p.duration(), interval, p.damage() * ctx.power(), p.effect(), p.effectTicks(), p.stun(), look(ctx)));
        JutsuBehaviors.sound(caster, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.6f, 1.4f);
    }

    static void beam(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        ParticleOptions look = look(ctx);
        Set<LivingEntity> hit = new HashSet<>();
        int count = Math.max(1, p.count());
        float power = ctx.power() * (0.6f + 0.4f * ctx.charge());
        for (int i = 0; i < count; i++) {
            float offset = count == 1 ? 0f : p.spread() * (i / (float) (count - 1) - 0.5f);
            Vec3 dir = ctx.look().yRot(-offset * net.minecraft.util.Mth.DEG_TO_RAD);
            Vec3 start = caster.getEyePosition().add(0, -0.2, 0);
            Vec3 end = start.add(dir.scale(p.range()));
            BlockHitResult block = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            if (block.getType() != HitResult.Type.MISS) {
                end = block.getLocation();
            }
            double length = start.distanceTo(end);
            com.noirm.vfx.Vfx.line(level, start.add(dir.scale(0.6)), end, com.noirm.vfx.Vfx.palette(JutsuBehaviors.nature(ctx)), 0.22f);
            if (JutsuBehaviors.nature(ctx) == com.noirm.clan.Nature.LIGHTNING || JutsuBehaviors.nature(ctx) == com.noirm.clan.Nature.STORM) {
                com.noirm.vfx.LightningVfx.forked(level, start.add(dir.scale(0.6)), end, 0.15f, 10);
                com.noirm.vfx.LightningVfx.groundForks(level, end, 3f, 4);
            }
            com.noirm.vfx.Vfx.hit(level, end, com.noirm.vfx.Vfx.palette(JutsuBehaviors.nature(ctx)), false);
            for (double d = 0.5; d <= length; d += 0.4) {
                Vec3 point = start.add(dir.scale(d));
                JutsuEffects.particlesAt(level, point, look, 1, 0.05, 0);
                for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(0.5),
                        e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && !hit.contains(e))) {
                    hit.add(victim);
                    JutsuEffects.hit(caster, victim, p.damage() * power, p.knockback(), p.posture() * power, p.fireSeconds(), dir);
                    JutsuEffects.applyEffects(victim, p.effect(), p.effectTicks());
                    if (p.stun() > 0) {
                        CombatSystem.stun(victim, p.stun());
                    }
                }
            }
            if (p.radius() > 0) {
                // Where the beam ends, everything inside the radius is torn apart (Dust).
                Vec3 center = end;
                level.sendParticles(look, center.x, center.y, center.z, 60, p.radius() * 0.5, p.radius() * 0.5, p.radius() * 0.5, 0.02);
                com.noirm.vfx.Vfx.explosion(level, center, com.noirm.vfx.Vfx.palette(JutsuBehaviors.nature(ctx)), p.radius());
                com.noirm.world.Destruction.natureImpact(level, center, JutsuBehaviors.nature(ctx), p.radius(), power);
                for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(p.radius()),
                        e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !hit.contains(e) && e.position().distanceTo(center) <= p.radius() + 1)) {
                    hit.add(victim);
                    JutsuEffects.hit(caster, victim, p.damage() * power, p.knockback(), p.posture() * power, p.fireSeconds(), dir);
                }
            }
        }
        JutsuBehaviors.sound(caster, JutsuBehaviors.castSound(JutsuBehaviors.nature(ctx)), 1f, 1.4f);
    }

    static void buff(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        JutsuEffects.applyEffects(caster, p.effect(), p.duration());
        com.noirm.vfx.Vfx.Palette palette = com.noirm.vfx.Vfx.palette(JutsuBehaviors.nature(ctx));
        com.noirm.vfx.Vfx.spiral(ctx.level(), caster.position(), palette, 0.8f, caster.getBbHeight() + 0.6f, 2f);
        com.noirm.vfx.Vfx.shockwave(ctx.level(), caster.position(), palette, 2.5f);
        JutsuAreas.add(new JutsuAreas.Area(ctx.level(), caster.position(), caster, caster, JutsuAreas.Mode.AURA, 0.6f,
                ctx.level().getGameTime() + p.duration(), 0, 0, "", 0, 0, look(ctx)));
        JutsuBehaviors.sound(caster, JutsuBehaviors.castSound(JutsuBehaviors.nature(ctx)), 0.8f, 1.6f);
    }

    // ---------------------------------------------------------------- helpers

    /** The block spikes are made of: the jutsu's {@code block}, else one that fits its nature. */
    private static net.minecraft.world.level.block.state.BlockState spikeBlock(String id, com.noirm.clan.Nature nature) {
        net.minecraft.resources.ResourceLocation key = id == null || id.isBlank() ? null : net.minecraft.resources.ResourceLocation.tryParse(id);
        net.minecraft.world.level.block.Block block = key == null ? null : net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(key);
        if (block != null && block != net.minecraft.world.level.block.Blocks.AIR) {
            return block.defaultBlockState();
        }
        return (nature == com.noirm.clan.Nature.ICE ? net.minecraft.world.level.block.Blocks.PACKED_ICE
                : nature == com.noirm.clan.Nature.WOOD ? net.minecraft.world.level.block.Blocks.OAK_LOG
                : net.minecraft.world.level.block.Blocks.PACKED_MUD).defaultBlockState();
    }

    /** The jutsu's look: its {@code block}, else its nature's particle. */
    private static ParticleOptions look(JutsuContext ctx) {
        return JutsuEffects.blockParticle(ctx.params().block(), JutsuProjectile.particle(JutsuBehaviors.nature(ctx)));
    }

    /** Where the caster aims: the enemy they look at, else the block, else {@code range} ahead. */
    static Vec3 aim(LivingEntity caster, double range) {
        LivingEntity target = JutsuBehaviors.lookTarget(caster, range, 12);
        if (target != null) {
            return target.position();
        }
        Vec3 start = caster.getEyePosition();
        Vec3 end = start.add(caster.getViewVector(1f).scale(range));
        BlockHitResult hit = caster.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
    }

    /** Drops a point onto the ground below it (up to 6 blocks). */
    static Vec3 ground(ServerLevel level, Vec3 at) {
        BlockHitResult hit = level.clip(new ClipContext(at.add(0, 0.5, 0), at.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
