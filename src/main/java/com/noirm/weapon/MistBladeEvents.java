package com.noirm.weapon;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.living.LivingData;
import com.noirm.player.ShinobiCapability;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What the Seven Swordsmen's blades do (server side; docs/WAVE_UNIQUE.md). Numbers: {@code blades.*} in
 * {@code data/noirm/living/tuning.json} (defaults here).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MistBladeEvents {
    public static final String STORED = "NoirmStored";
    public static final String BLAST_AT = "NoirmBlastAt";
    /** Set while a blade's own extra hit lands, so it doesn't trigger the blade again. */
    private static boolean inside;

    private MistBladeEvents() {}

    @SubscribeEvent
    public static void mistBladeHurt(LivingHurtEvent event) {
        if (inside || !(event.getSource().getEntity() instanceof LivingEntity attacker) || event.getSource().getDirectEntity() != attacker
                || attacker.level().isClientSide()) {
            return;
        }
        ItemStack weapon = attacker.getMainHandItem();
        if (weapon.getItem() instanceof MistBladeItem blade) {
            onHit(attacker, event.getEntity(), weapon, blade.power(), event.getAmount());
        }
    }

    /** One hit's power ({@code amount}: the damage before armour). */
    public static void onHit(LivingEntity attacker, LivingEntity target, ItemStack weapon, MistBladeItem.Power power, float amount) {
        ServerLevel level = (ServerLevel) attacker.level();
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
        switch (power) {
            case BLOOD_MEND -> {
                attacker.heal(Math.min(LivingData.num("blades.kubikiri_heal_max", 4f), amount * LivingData.num("blades.kubikiri_heal_share", 0.25f)));
                weapon.setDamageValue(Math.max(0, weapon.getDamageValue() - LivingData.integer("blades.kubikiri_mend", 12)));
                level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, chest.x, chest.y, chest.z, 6, 0.25, 0.25, 0.25, 0.05);
            }
            case DEVOUR -> {
                float bite = LivingData.num("blades.samehada_chakra", 14f);
                float eaten;
                if (target instanceof Player p) {
                    eaten = ShinobiCapability.get(p).map(d -> {
                        float taken = Math.min(d.getChakra(), bite);
                        d.setChakra(d.getChakra() - taken);
                        return taken;
                    }).orElse(0f);
                } else {
                    CombatSystem.addPostureDamage(target, LivingData.num("blades.samehada_posture", 15f));
                    eaten = bite;
                }
                if (attacker instanceof Player player) {
                    ShinobiCapability.get(player).ifPresent(d -> d.setChakra(Math.min(d.getMaxChakra(), d.getChakra() + eaten)));
                } else {
                    attacker.heal(LivingData.num("blades.samehada_npc_heal", 2f));
                }
                FamousMoves.ate(attacker, weapon);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, chest.x, chest.y, chest.z, 16, 0.35, 0.35, 0.35, 0.04);
            }
            case TWIN_THUNDER -> {
                CombatSystem.stun(target, LivingData.integer("blades.kiba_stun", 8));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, chest.x, chest.y, chest.z, 18, 0.3, 0.4, 0.3, 0.2);
                level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.3f, 1.8f);
                double range = LivingData.num("blades.kiba_arc_range", 5f);
                LivingEntity second = level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(range),
                                e -> e != target && e != attacker && e.isAlive() && !e.isAlliedTo(attacker))
                        .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(target))).orElse(null);
                if (second != null) {
                    extraHit(attacker, second, LivingData.num("blades.kiba_arc_damage", 3f), level.damageSources().lightningBolt());
                    CombatSystem.stun(second, LivingData.integer("blades.kiba_stun", 8) / 2);
                    Vec3 a = chest, b = second.position().add(0, second.getBbHeight() * 0.6, 0);
                    for (int i = 0; i <= 8; i++) {
                        Vec3 p = a.lerp(b, i / 8.0);
                        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0.02);
                    }
                }
            }
            case NEEDLE -> {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, LivingData.integer("blades.nuibari_stitch_ticks", 30), 3));
                Vec3 toward = attacker.position().subtract(target.position());
                if (toward.horizontalDistance() > 3) {
                    Vec3 dir = new Vec3(toward.x, 0, toward.z).normalize();
                    double pull = LivingData.num("blades.nuibari_pull", 0.5f);
                    target.push(dir.x * pull, 0.1, dir.z * pull);
                    target.hurtMarked = true;
                }
                level.sendParticles(ParticleTypes.CRIT, chest.x, chest.y, chest.z, 8, 0.1, 0.4, 0.1, 0.02);
                level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.6f, 1.6f);
            }
            case SPLIT -> {
                CombatSystem.addPostureDamage(target, LivingData.num("blades.kabutowari_posture", 30f));
                level.sendParticles(ParticleTypes.CRIT, chest.x, chest.y, chest.z, 12, 0.3, 0.3, 0.3, 0.2);
                level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 0.7f);
            }
            case BLAST -> {
                long now = level.getGameTime();
                if (weapon.getOrCreateTag().contains(BLAST_AT)
                        && now - weapon.getOrCreateTag().getLong(BLAST_AT) < LivingData.integer("blades.shibuki_cooldown_ticks", 60)) {
                    return;
                }
                weapon.getOrCreateTag().putLong(BLAST_AT, now);
                float radius = LivingData.num("blades.shibuki_radius", 3f);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(chest, chest).inflate(radius),
                        e -> e != attacker && e.isAlive() && !e.isAlliedTo(attacker))) {
                    extraHit(attacker, e, LivingData.num("blades.shibuki_damage", 6f), level.damageSources().explosion(attacker, attacker));
                    Vec3 away = e.position().subtract(chest);
                    Vec3 flat = new Vec3(away.x, 0, away.z);
                    if (flat.lengthSqr() > 1.0e-4) {
                        flat = flat.normalize();
                        e.push(flat.x * 0.6, 0.3, flat.z * 0.6);
                        e.hurtMarked = true;
                    }
                }
                level.sendParticles(ParticleTypes.EXPLOSION, chest.x, chest.y, chest.z, 2, 0.4, 0.3, 0.4, 0);
                level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            case STORE -> {
                int max = LivingData.integer("blades.hiramekarei_max", 3);
                weapon.getOrCreateTag().putInt(STORED, Math.min(max, stored(weapon) + 1));
                level.sendParticles(ParticleTypes.GLOW, chest.x, chest.y, chest.z, 5, 0.2, 0.2, 0.2, 0.02);
            }
            case RAIJIN, TOTSUKA, SEVEN_STAR, BANANA_FAN, GOLDEN_ROPE, GOURD -> FamousMoves.touch(attacker, target, power, chest);
        }
    }

    static void extraHit(LivingEntity attacker, LivingEntity target, float damage, net.minecraft.world.damagesource.DamageSource source) {
        inside = true;
        try {
            com.noirm.combat.CombatSystem.techniqueHurt(target, source, damage);
        } finally {
            inside = false;
        }
    }

    /** Chakra charges a Hiramekarei holds. */
    public static int stored(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getInt(STORED) : 0;
    }

    /**
     * Hiramekarei: lets its stored chakra out as a blade wave in front of {@code player} (6 blocks). Returns how many
     * it hit (0 if nothing was stored).
     */
    public static int release(LivingEntity user, ItemStack stack) {
        int charges = stored(stack);
        if (charges <= 0 || !(user.level() instanceof ServerLevel level)) {
            return 0;
        }
        stack.getOrCreateTag().putInt(STORED, 0);
        float damage = LivingData.num("blades.hiramekarei_wave_base", 4f) + LivingData.num("blades.hiramekarei_wave_per_charge", 4f) * charges;
        Vec3 eye = user.getEyePosition();
        Vec3 look = user.getLookAngle();
        int hits = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(7),
                e -> e != user && e.isAlive() && !e.isAlliedTo(user))) {
            Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
            if (to.length() <= 7 && to.normalize().dot(look) > 0.7) {
                // technique: extraHit hurts through CombatSystem.techniqueHurt
                extraHit(user, e, damage, user instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().mobAttack(user));
                hits++;
            }
        }
        for (int i = 1; i <= 12; i++) {
            Vec3 p = eye.add(look.scale(i * 0.55));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y - 0.3, p.z, 1, 0, 0, 0, 0);
            level.sendParticles(ParticleTypes.GLOW, p.x, p.y - 0.3, p.z, 3, 0.2, 0.2, 0.2, 0.02);
        }
        level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 0.6f);
        return hits;
    }

    /** Kubikiribōchō is whole again after a kill (it rebuilds from the blood). */
    @SubscribeEvent
    public static void mistBladeKill(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity killer && !killer.level().isClientSide()
                && killer.getMainHandItem().getItem() instanceof MistBladeItem blade && blade.power() == MistBladeItem.Power.BLOOD_MEND) {
            killer.getMainHandItem().setDamageValue(0);
        }
    }
}
