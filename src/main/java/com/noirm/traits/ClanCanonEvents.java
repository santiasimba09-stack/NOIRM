package com.noirm.traits;

import com.noirm.Noirm;
import com.noirm.clan.ClanRelations;
import com.noirm.clan.Nature;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * The clan revision's canon mechanics (docs/CLANS.md "Clan revision"), next to {@link PerkEvents}:
 * <ul>
 * <li>lightning breaks a liquid body ({@link Perk#LIGHTNING_WEAKNESS}, the Hōzuki), wind scatters a smoke body
 * ({@link Perk#WIND_WEAKNESS}, the Iburi): more damage, and no dodging through the body for {@link #BODY_BROKEN_TICKS};</li>
 * <li>rivals and grudges hit harder, partners fight better side by side ({@link ClanRelations});</li>
 * <li>badly hurt, Jūgo's kin may surge with nature energy and a Kurama's second self may break loose;</li>
 * <li>the Kaguya illness flares now and then; the Caged Bird seal shields Hyūga branch eyes;
 * the Iburi heal underground.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ClanCanonEvents {
    /** How long a lightning or wind hit keeps a liquid or smoke body from forming again (ticks). */
    public static final int BODY_BROKEN_TICKS = 100;
    /** Below this share of max health, Nature Surge and Second Self can trigger. */
    public static final float EPISODE_HEALTH = 0.35f;
    /** An episode can't come back for this long (ticks). */
    public static final int EPISODE_COOLDOWN = 1200;
    /** Nature Surge: how long the surge lasts (ticks). */
    public static final int SURGE_TICKS = 200;
    /** Second Self: how far the illusions reach (blocks) and how long they hold (ticks); the share of chakra it costs. */
    public static final double SECOND_SELF_RANGE = 10;
    public static final int SECOND_SELF_TICKS = 100;
    public static final float SECOND_SELF_CHAKRA = 0.3f;
    /** The illness is rolled this often (ticks: once a minute); a flare lasts {@link #ILLNESS_TICKS}. */
    public static final int ILLNESS_CHECK = 1200;
    public static final int ILLNESS_TICKS = 600;

    private static final String LIQUID_TAG = "noirm_liquid_broken_until";
    private static final String SMOKE_TAG = "noirm_smoke_broken_until";
    private static final String EPISODE_TAG = "noirm_clan_episode_until";

    private ClanCanonEvents() {}

    // ---------------------------------------------------------------- bodies

    /** Is this hit, or a recent one, keeping the liquid body from forming? (PerkEvents.attacked) */
    public static boolean liquidBlocked(LivingEntity victim, DamageSource source) {
        return HitNature.isLightning(HitNature.of(source)) || broken(victim, LIQUID_TAG);
    }

    /** Is this hit, or a recent one, keeping the smoke body from forming? (PerkEvents.attacked) */
    public static boolean smokeBlocked(LivingEntity victim, DamageSource source) {
        return HitNature.isWind(HitNature.of(source)) || broken(victim, SMOKE_TAG);
    }

    public static boolean liquidBroken(LivingEntity entity) {
        return broken(entity, LIQUID_TAG);
    }

    public static boolean smokeBroken(LivingEntity entity) {
        return broken(entity, SMOKE_TAG);
    }

    private static boolean broken(LivingEntity entity, String tag) {
        return entity.level().getGameTime() < entity.getPersistentData().getLong(tag);
    }

    private static void breakBody(LivingEntity entity, String tag) {
        entity.getPersistentData().putLong(tag, entity.level().getGameTime() + BODY_BROKEN_TICKS);
    }

    /**
     * The weaknesses on one hit: returns the multiplier and breaks the body. Public for tests (the hit's element is
     * given, so a test needn't cast a jutsu).
     */
    public static float weakness(LivingEntity victim, Nature element) {
        Map<Perk, Float> t = Perks.totals(victim);
        float mult = 1f;
        if (HitNature.isLightning(element) && (t.containsKey(Perk.LIGHTNING_WEAKNESS) || t.containsKey(Perk.WATER_DODGE))) {
            mult += t.getOrDefault(Perk.LIGHTNING_WEAKNESS, 0f);
            if (t.getOrDefault(Perk.WATER_DODGE, 0f) > 0f) {
                breakBody(victim, LIQUID_TAG);
                puff(victim, true);
            }
        }
        if (HitNature.isWind(element) && (t.containsKey(Perk.WIND_WEAKNESS) || t.containsKey(Perk.PHASE_DODGE))) {
            mult += t.getOrDefault(Perk.WIND_WEAKNESS, 0f);
            if (t.getOrDefault(Perk.PHASE_DODGE, 0f) > 0f) {
                breakBody(victim, SMOKE_TAG);
                puff(victim, false);
            }
        }
        return Math.max(Perks.MIN_MULTIPLIER, mult);
    }

    private static void puff(LivingEntity victim, boolean liquid) {
        if (victim.level() instanceof ServerLevel level) {
            level.sendParticles(liquid ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CLOUD, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                    victim.getZ(), 24, victim.getBbWidth() * 0.5, victim.getBbHeight() * 0.3, victim.getBbWidth() * 0.5, 0.1);
            level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), liquid ? SoundEvents.GENERIC_EXTINGUISH_FIRE : SoundEvents.PHANTOM_FLAP,
                    SoundSource.PLAYERS, 0.6f, 0.8f);
        }
    }

    // ---------------------------------------------------------------- hits

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        DamageSource source = event.getSource();
        float amount = event.getAmount();
        Nature element = HitNature.of(source);
        if (element != null) {
            amount *= weakness(victim, element);
        }
        if (source.getEntity() instanceof LivingEntity attacker && attacker != victim) {
            amount *= relationMultiplier(attacker, victim);
        }
        if (amount != event.getAmount()) {
            event.setAmount(amount);
        }
        if (victim.getHealth() - amount < victim.getMaxHealth() * EPISODE_HEALTH && victim.getHealth() - amount > 0f) {
            episode(victim, victim.getRandom().nextFloat());
        }
    }

    /** Rivals, grudges and partnerships on one hit: the multiplier on the damage. Public for tests. */
    public static float relationMultiplier(LivingEntity attacker, LivingEntity victim) {
        float mult = 1f + ClanRelations.damageBonus(ClanRelations.clanOf(attacker), ClanRelations.clanOf(victim));
        mult *= 1f + ClanRelations.formation(attacker).damage();
        mult *= Math.max(Perks.MIN_MULTIPLIER, 1f - ClanRelations.formation(victim).guard());
        return mult;
    }

    // ---------------------------------------------------------------- episodes

    /**
     * A badly hurt member of Jūgo's kin or the Kurama: {@code roll} (0–1) under the perk's chance starts the episode.
     * Returns which perk fired (null: none). Public for tests.
     */
    public static Perk episode(LivingEntity victim, float roll) {
        if (victim.level().getGameTime() < victim.getPersistentData().getLong(EPISODE_TAG)) {
            return null;
        }
        Map<Perk, Float> t = Perks.totals(victim);
        float surge = t.getOrDefault(Perk.NATURE_SURGE, 0f);
        float second = t.getOrDefault(Perk.SECOND_SELF, 0f);
        Perk fired = null;
        if (surge > 0f && roll < surge) {
            surge(victim);
            message(victim, "message.noirm.clan.nature_surge");
            fired = Perk.NATURE_SURGE;
        } else if (second > 0f && roll < second) {
            // The second self: the illusions spill onto everyone close, friend or foe; the user reels and loses chakra.
            for (LivingEntity e : victim.level().getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(SECOND_SELF_RANGE),
                    e -> e != victim && e.isAlive())) {
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, SECOND_SELF_TICKS, 0));
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SECOND_SELF_TICKS, 1));
            }
            victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, SECOND_SELF_TICKS, 0));
            if (victim instanceof Player player) {
                ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() * (1f - SECOND_SELF_CHAKRA)));
            }
            message(victim, "message.noirm.clan.second_self");
            fired = Perk.SECOND_SELF;
        }
        if (fired != null) {
            victim.getPersistentData().putLong(EPISODE_TAG, victim.level().getGameTime() + EPISODE_COOLDOWN);
            if (victim.level() instanceof ServerLevel level) {
                level.sendParticles(fired == Perk.NATURE_SURGE ? ParticleTypes.ANGRY_VILLAGER : ParticleTypes.WITCH, victim.getX(),
                        victim.getY() + victim.getBbHeight() * 0.7, victim.getZ(), 16, 0.5, 0.5, 0.5, 0.05);
            }
        }
        return fired;
    }

    /** Nature energy floods in on its own: strong, fast and tough, but out of control (the world spins). Also a vessel's overflow. */
    public static void surge(LivingEntity victim) {
        victim.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, SURGE_TICKS, 1));
        victim.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, SURGE_TICKS, 0));
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SURGE_TICKS, 0));
        victim.addEffect(new MobEffectInstance(MobEffects.CONFUSION, SURGE_TICKS, 0));
        com.noirm.impact.PowerMoments.play(victim, com.noirm.impact.PowerMoments.Form.SURGE, 1,
                new com.noirm.vfx.Vfx.Palette(0xFFF0D0, 0xE07A20, 0x3A1A08, 0x60E0C0));
    }

    private static void message(LivingEntity entity, String key) {
        if (entity instanceof Player player) {
            player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.DARK_PURPLE));
        }
    }

    // ---------------------------------------------------------------- every second (PerkEvents.tick)

    /** The illness roll and the underground home, once a second for players. */
    public static void tick(Player player, ShinobiData data, Map<Perk, Float> t) {
        float dark = t.getOrDefault(Perk.DARK_HOME, 0f);
        if (dark > 0f && !player.level().canSeeSky(player.blockPosition()) && player.getHealth() < player.getMaxHealth()) {
            player.heal(dark);
        }
        float illness = t.getOrDefault(Perk.ILLNESS, 0f);
        if (illness > 0f && player.tickCount % ILLNESS_CHECK == 0) {
            illness(player, player.getRandom().nextFloat() < illness);
        }
    }

    /** An illness flare (when {@code flare}): weak, slow and hungry for a while. Public for tests. */
    public static boolean illness(Player player, boolean flare) {
        if (!flare || player.hasEffect(MobEffects.WEAKNESS)) {
            return false;
        }
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ILLNESS_TICKS, 0));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ILLNESS_TICKS, 0));
        player.addEffect(new MobEffectInstance(MobEffects.HUNGER, ILLNESS_TICKS / 2, 0));
        player.sendSystemMessage(Component.translatable("message.noirm.clan.illness").withStyle(ChatFormatting.DARK_RED));
        return true;
    }

    /** The Caged Bird seal shields the eyes: blindness and darkness don't take hold. */
    @SubscribeEvent
    public static void effectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        var effect = event.getEffectInstance().getEffect();
        if ((effect == MobEffects.BLINDNESS || effect == MobEffects.DARKNESS) && Perks.has(event.getEntity(), Perk.CAGED_BIRD)) {
            event.setResult(Event.Result.DENY);
        }
    }

    /** For tests: clears the timers on an entity. */
    public static void reset(LivingEntity entity) {
        CompoundTag tag = entity.getPersistentData();
        tag.remove(LIQUID_TAG);
        tag.remove(SMOKE_TAG);
        tag.remove(EPISODE_TAG);
    }
}
