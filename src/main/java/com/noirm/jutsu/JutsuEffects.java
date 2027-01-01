package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Shared pieces of jutsu effects: how a jutsu hits something, and particle helpers. */
public final class JutsuEffects {
    private JutsuEffects() {}

    /**
     * Damages {@code target} with a jutsu. {@code source} is the projectile (or the caster for
     * direct jutsu); the owner counts as the attacker, so guard, parry, dodge and substitution
     * all work against jutsu too.
     */
    public static void hit(Entity source, Entity target, float damage, float knockback, float posture, int fireSeconds, Vec3 direction) {
        if (!(target instanceof LivingEntity living) || damage <= 0 && knockback <= 0) {
            return;
        }
        Entity owner = source instanceof net.minecraft.world.entity.projectile.Projectile p && p.getOwner() != null ? p.getOwner() : source;
        if (owner != target && isFriendly(owner, target)) {
            return; // no friendly fire between you, your clones and your crew
        }
        DamageSource damageSource = source.damageSources().indirectMagic(source, owner);
        if (damage >= 3 && owner != living) {
            guarded(damageSource, owner, living, damage, direction);
        }
        if (damage > 0) {
            living.invulnerableTime = 0;
            com.noirm.combat.ChakraReinforcement.Kind kind = fireSeconds > 0
                    ? com.noirm.combat.ChakraReinforcement.Kind.FIRE : com.noirm.combat.ChakraReinforcement.Kind.JUTSU;
            if (!com.noirm.combat.ChakraReinforcement.hurt(living, damageSource, damage, kind)) {
                return;
            }
        }
        if (posture > 0) {
            CombatSystem.addPostureDamage(living, posture);
        }
        if (fireSeconds > 0) {
            com.noirm.combat.NinjaFire.ignite(owner, living, fireSeconds); // ninja fire: shorter from NPCs, a ceiling per second
        }
        Vec3 flat = new Vec3(direction.x, 0, direction.z);
        if (knockback > 0 && flat.lengthSqr() > 1e-6) {
            flat = flat.normalize();
            living.knockback(knockback, -flat.x, -flat.z);
            living.hurtMarked = true;
        }
    }

    private static final java.util.Map<LivingEntity, Long> SPLIT = com.noirm.data.BodyMaps.weak();

    /** A guard stands in its way: it opens round whoever holds it, and their feet slide back through the dirt. */
    private static void guarded(DamageSource source, Entity owner, LivingEntity living, float damage, Vec3 direction) {
        com.noirm.combat.CombatState state = com.noirm.combat.CombatStates.getIfPresent(living);
        if (state == null || !(living.level() instanceof ServerLevel level)) {
            return;
        }
        CombatSystem.Outcome outcome = CombatSystem.classify(living, state, owner);
        long now = level.getGameTime();
        if (outcome != CombatSystem.Outcome.GUARDED && outcome != CombatSystem.Outcome.PARRIED || SPLIT.getOrDefault(living, -100L) > now - 7) {
            return;
        }
        SPLIT.put(living, now);
        com.noirm.clan.Nature nature = com.noirm.traits.HitNature.of(source);
        Vec3 way = owner == null ? direction : living.position().subtract(owner.position());
        way = way.multiply(1, 0, 1).lengthSqr() < 1e-4 ? living.getViewVector(1f).scale(-1) : way.multiply(1, 0, 1).normalize();
        float much = Math.min(1f, damage / 20f);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SPLIT, com.noirm.vfx.ink.InkLook.of(nature)).at(living.position().add(0, living.getBbHeight() * 0.5, 0).subtract(way.scale(0.7)))
                .along(way).size(living.getBbHeight() * 0.55 + 0.25).wide(0.28 + 0.4 * much).life(16).send(level);
        living.setDeltaMovement(living.getDeltaMovement().add(way.scale(0.35 + 0.5 * much)));
        living.hurtMarked = true;
        if (living.onGround()) {
            com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.CRACK, com.noirm.vfx.ink.InkLook.EARTH).at(living.position()).to(living.position().add(way.scale(0.9 + 2 * much))).wide(0.3).size(0.3).life(26).send(level);
        }
    }

    /**
     * Are {@code a} and {@code b} on the same side: the same person, a shadow clone and its
     * owner (or two clones of one owner), or crew mates? Friendly jutsu don't hurt each other.
     */
    /** Can {@code caster}'s jutsu affect {@code e}? Not themselves, and not their own side. */
    public static boolean isTarget(LivingEntity caster, Entity e) {
        return e != caster && !isFriendly(caster, e);
    }

    public static boolean isFriendly(Entity a, Entity b) {
        if (a == b) {
            return true;
        }
        if (!(a instanceof LivingEntity la) || !(b instanceof LivingEntity lb)) {
            return false;
        }
        return com.noirm.ally.Crew.sameSide(la, lb);
    }

    /**
     * Applies effects like {@code "slowness:1,weakness:0"} (vanilla effect ids and levels, 0 =
     * level I) for {@code ticks}. Unknown ids are ignored.
     */
    public static void applyEffects(LivingEntity target, String spec, int ticks) {
        if (spec == null || spec.isBlank() || ticks <= 0) {
            return;
        }
        for (String part : spec.split(",")) {
            String[] bits = part.trim().split(":");
            if (bits.length == 0 || bits[0].isBlank()) {
                continue;
            }
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(bits[0]);
            net.minecraft.world.effect.MobEffect effect = id == null ? null : net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getValue(id);
            if (effect == null) {
                continue;
            }
            int level = 0;
            if (bits.length > 1) {
                try {
                    level = Integer.parseInt(bits[1].trim());
                } catch (NumberFormatException ignored) {
                    // keep level I
                }
            }
            target.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, ticks, level));
        }
    }

    /** The particle of a block given by id ({@code "minecraft:oak_log"}), or {@code fallback}. */
    public static ParticleOptions blockParticle(String blockId, ParticleOptions fallback) {
        if (blockId == null || blockId.isBlank()) {
            return fallback;
        }
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(blockId);
        net.minecraft.world.level.block.Block block = id == null ? null : net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(id);
        if (block == null || block == net.minecraft.world.level.block.Blocks.AIR) {
            return fallback;
        }
        return new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, block.defaultBlockState());
    }

    public static void particles(Entity at, ParticleOptions particle, int count, double spread, double speed) {
        if (at.level() instanceof ServerLevel level) {
            level.sendParticles(particle, at.getX(), at.getY() + at.getBbHeight() * 0.6, at.getZ(), count, spread, spread, spread, speed);
        }
    }

    public static void particlesAt(ServerLevel level, Vec3 pos, ParticleOptions particle, int count, double spread, double speed) {
        level.sendParticles(particle, pos.x, pos.y, pos.z, count, spread, spread, spread, speed);
    }
}
