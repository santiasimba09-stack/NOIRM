package com.noirm.traits;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.WorldClans;
import com.noirm.creator.CreatorData;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Puts clan perks and talents to work every tick and on every hit: health and stamina maximums,
 * health regeneration, the Inuzuka hound, damage dealt and taken, damage over time, poison
 * immunity, liquid and smoke bodies, the Aburame's chakra-eating insects; and the one-time roll
 * for characters made before talents existed ({@link #migrate}). Players and NPC ninjas alike,
 * where it makes sense.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class PerkEvents {
    private static final UUID HEALTH_ID = UUID.fromString("6a8e1f3c-2b4d-4e5f-9a1b-7c3d5e7f9b21");
    /** Health regeneration only runs while the food bar is above this (a starving body doesn't heal). */
    public static final int REGEN_MIN_FOOD = 1;
    /** Damage types that count as damage over time. */
    private static final List<net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType>> DOT =
            List.of(DamageTypes.MAGIC, DamageTypes.WITHER, DamageTypes.ON_FIRE, DamageTypes.IN_FIRE, DamageTypes.HOT_FLOOR);

    private PerkEvents() {}

    // ---------------------------------------------------------------- starting stats, rolls

    /** Adds the START_* perks of a clan and some talents to the stats (once, at creation). */
    public static void addStartStats(ShinobiData data, Map<String, Float> clanPerks, List<String> talents) {
        Map<Perk, Float> t = Perks.resolve(clanPerks, talents);
        data.setSpeed(data.getSpeed() + t.getOrDefault(Perk.START_SPEED, 0f));
        data.setTaijutsu(data.getTaijutsu() + t.getOrDefault(Perk.START_TAIJUTSU, 0f));
        data.setReserves(data.getReserves() + t.getOrDefault(Perk.START_RESERVES, 0f));
        data.setControl(data.getControl() + t.getOrDefault(Perk.START_CONTROL, 0f));
        data.setWillpower(data.getWillpower() + t.getOrDefault(Perk.START_WILLPOWER, 0f));
        data.setVitality(data.getVitality() + t.getOrDefault(Perk.START_VITALITY, 0f));
        data.setDurability(data.getDurability() + t.getOrDefault(Perk.START_DURABILITY, 0f));
        data.skills().seed(data); // good blood shows in the arts beside it too
    }

    /** A brand-new character without the creator (gamerule off): roll talents now. */
    public static void rollFresh(Player player, ShinobiData data) {
        Map<String, Float> bias = clanOf(player, data).map(Clan::talentBias).orElse(Map.of());
        List<String> rolled = Talents.rollBorn(player.getRandom(), bias);
        data.talents().set(rolled);
        addStartStats(data, Map.of(), rolled);
        data.talents().setVersion(TalentData.CURRENT);
        data.markDirty();
        data.markPowersDirty();
        player.sendSystemMessage(Component.translatable("message.noirm.talents.yours", Perks.talentNames(rolled)));
    }

    /**
     * A character made before talents existed: their clan's perks (and clan jutsu) arrive, they roll
     * talents once (biased by the clan), and the starting stats of both are added. Returns whether
     * anything happened.
     */
    public static boolean migrate(Player player, ShinobiData data) {
        if (data.talents().version() >= TalentData.CURRENT || !data.identity().isAssigned()) {
            return false;
        }
        Clan clan = clanOf(player, data).orElse(null);
        if (clan != null) {
            data.identity().refreshPerks(clan);
            for (net.minecraft.resources.ResourceLocation id : clan.clanJutsu()) {
                if (data.jutsu().learn(id, false)) {
                    data.jutsu().equipIfRoom(id);
                }
            }
        }
        if (data.talents().talents().isEmpty()) {
            data.talents().set(Talents.rollBorn(player.getRandom(), clan == null ? Map.of() : clan.talentBias()));
        }
        addStartStats(data, data.identity().perks(), data.talents().talents());
        data.talents().setVersion(TalentData.CURRENT);
        data.markDirty();
        data.markPowersDirty();
        player.sendSystemMessage(Component.translatable("message.noirm.talents.migrated").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("message.noirm.talents.yours", Perks.talentNames(data.talents())));
        player.sendSystemMessage(Component.translatable("message.noirm.clan.perks_hint").withStyle(ChatFormatting.GRAY));
        return true;
    }

    private static java.util.Optional<Clan> clanOf(Player player, ShinobiData data) {
        if (player.getServer() == null || !data.identity().isAssigned()) {
            return java.util.Optional.empty();
        }
        return WorldClans.get(player.getServer()).find(data.identity().clanId());
    }

    /** After PowerEvents has made sure everyone has a clan: old saves migrate; canon perks follow their file. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            if (data.creator().mode() != CreatorData.Mode.NONE) {
                return; // still making the character: the creator rolls talents
            }
            if (data.identity().isAssigned() && data.identity().chakraColor() == 0) {
                // characters made before bloodlines get a chakra colour of their own (they stay pure: docs/WAVE_UNIQUE.md)
                data.identity().setChakraColor(com.noirm.clan.Bloodlines.rollChakraColor(player.getRandom()));
                data.markDirty();
                data.markPowersDirty();
            }
            if (data.identity().isAssigned() && !data.chakraIdentity().rolled()) {
                // characters made before chakra identity (wave 5) get theirs now
                com.noirm.chakra.ChakraIdentity.roll(player, data);
                com.noirm.chakra.ChakraEvents.tellIdentity(player, data);
            }
            if (!migrate(player, data) && data.identity().isPure()) {
                refreshCanon(player, data);
            }
            com.noirm.clan.ClanHouses.canonClan(data).ifPresent(c -> com.noirm.clan.ClanHouses.ensure(player, data, c));
        });
    }

    /**
     * A canon clan's file was tuned since (the clan revision lightened the family-level names): take the new perks
     * (no stats are re-added) and learn any clan jutsu the file added (the Akimichi pills). The clan itself never
     * changes, so old saves keep their clan. Returns whether anything changed. Public for tests.
     */
    public static boolean refreshCanon(Player player, ShinobiData data) {
        if (!data.identity().isCanon() || !data.identity().isPure()) { // a mixed blood keeps its picked perks (Bloodlines)
            return false;
        }
        Clan clan = clanOf(player, data).filter(c -> !c.perks().equals(data.identity().perks())
                || !c.clanJutsu().equals(data.identity().clanJutsu())).orElse(null);
        if (clan == null) {
            return false;
        }
        data.identity().refreshPerks(clan);
        for (net.minecraft.resources.ResourceLocation id : clan.clanJutsu()) {
            if (data.jutsu().learn(id, false)) {
                data.jutsu().equipIfRoom(id);
            }
        }
        data.markPowersDirty();
        return true;
    }

    // ---------------------------------------------------------------- every tick

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> tick(player, data));
    }

    /** Health and stamina maximums, regeneration and the hound. Public for tests. */
    public static void tick(Player player, ShinobiData data) {
        Map<Perk, Float> t = Perks.totals(data);
        applyHealth(player, t.getOrDefault(Perk.MAX_HEALTH, 0f));
        float stamina = t.getOrDefault(Perk.MAX_STAMINA, 0f);
        float applied = data.talents().appliedStamina();
        if (Math.abs(stamina - applied) > 1e-4) {
            data.setMaxStamina(data.getMaxStamina() - applied + stamina);
            data.talents().setAppliedStamina(stamina);
        }
        if (player.tickCount % 20 == 0) {
            regen(player, t.getOrDefault(Perk.HEALTH_REGEN, 0f), player.getFoodData().getFoodLevel() >= REGEN_MIN_FOOD);
            ClanCanonEvents.tick(player, data, t); // the Kaguya illness, the Iburi underground
            if (player.tickCount > 0 && player.tickCount % 100 == 0 && !(player instanceof FakePlayer) && data.creator().mode() == CreatorData.Mode.NONE) {
                // a new character's house and heirlooms (the Hyūga houses; family heirlooms)
                com.noirm.clan.ClanHouses.canonClan(data).ifPresent(c -> com.noirm.clan.ClanHouses.ensure(player, data, c));
            }
            if (t.getOrDefault(Perk.HOUND, 0f) > 0f && !data.talents().houndGiven() && !(player instanceof FakePlayer)
                    && !data.creator().held()) {
                giveHound(player, data);
            }
        }
    }

    /** NPC ninjas: their blood's health and regeneration. */
    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof SparringNinja ninja) || ninja.level().isClientSide() || ninja.tickCount % 20 != 7) {
            return;
        }
        Map<Perk, Float> t = Perks.totals(ninja);
        applyHealth(ninja, t.getOrDefault(Perk.MAX_HEALTH, 0f));
        regen(ninja, t.getOrDefault(Perk.HEALTH_REGEN, 0f), true);
    }

    private static void applyHealth(LivingEntity entity, float amount) {
        AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        AttributeModifier current = health.getModifier(HEALTH_ID);
        if (current != null && Math.abs(current.getAmount() - amount) < 1e-6 || current == null && amount == 0f) {
            return;
        }
        double before = current == null ? 0 : current.getAmount();
        health.removeModifier(HEALTH_ID);
        if (amount != 0f) {
            health.addTransientModifier(new AttributeModifier(HEALTH_ID, "noirm_blood", amount, AttributeModifier.Operation.ADDITION));
        }
        if (amount > before && entity.isAlive()) {
            entity.setHealth(entity.getHealth() + (float) (amount - before)); // more health from the blood comes filled, not as a wound
        }
        if (entity.getHealth() > entity.getMaxHealth()) {
            entity.setHealth(entity.getMaxHealth());
        }
    }

    private static void regen(LivingEntity entity, float perSecond, boolean fed) {
        if (perSecond > 0f && fed && entity.isAlive() && entity.getHealth() < entity.getMaxHealth()) {
            entity.heal(perSecond);
        } else if (perSecond < 0f && entity.isAlive()) {
            ILL.merge(entity, -perSecond, (was, more) -> Math.min(MAX_ILLNESS, was + more));
        }
    }

    /** What a sickly body owes: taken out of its next healing (taken as health it would jolt the screen like a blow, every second). */
    private static final Map<LivingEntity, Float> ILL = com.noirm.data.BodyMaps.weak();
    private static final float MAX_ILLNESS = 3f;

    @SubscribeEvent
    public static void illHeals(net.minecraftforge.event.entity.living.LivingHealEvent event) {
        Float owed = ILL.get(event.getEntity());
        if (owed != null && owed > 0f && !event.getEntity().level().isClientSide()) {
            float taken = Math.min(owed, event.getAmount() * 0.5f); // it always heals a little
            ILL.put(event.getEntity(), owed - taken);
            event.setAmount(event.getAmount() - taken);
        }
    }

    /**
     * The clan's hound (docs/INUZUKA.md): Inuzuka blood starts with a ninja hound puppy at its side;
     * a Hatake inherits a ninken summoning contract instead ({@code "hound": 2} in the clan file).
     * Returns the puppy (null for a contract, or if it couldn't be placed).
     */
    public static com.noirm.hound.NinjaHound giveHound(Player player, ShinobiData data) {
        data.talents().setHoundGiven(true);
        if (!(player.level() instanceof ServerLevel)) {
            return null;
        }
        if (com.noirm.hound.Hounds.bloodHound(data) == 2) {
            player.getInventory().add(new net.minecraft.world.item.ItemStack(com.noirm.hound.HoundRegistry.NINKEN_CONTRACT.get()));
            player.sendSystemMessage(Component.translatable("message.noirm.clan.hound_contract").withStyle(ChatFormatting.GOLD));
            return null;
        }
        if (data.hound().has()) {
            return com.noirm.hound.Hounds.find(player);
        }
        return com.noirm.hound.Hounds.grantPuppy(player, null, false);
    }

    // ---------------------------------------------------------------- hits

    /** A body of water or smoke: a physical hit can pass straight through. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attacked(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !physical(event.getSource())) {
            return;
        }
        Map<Perk, Float> t = Perks.totals(victim);
        if (t.isEmpty()) {
            return;
        }
        float phase = t.getOrDefault(Perk.PHASE_DODGE, 0f);
        if (phase > 0f && ClanCanonEvents.smokeBlocked(victim, event.getSource())) {
            phase = 0f; // wind scatters a smoke body (the Iburi)
        }
        float perk = t.getOrDefault(Perk.WATER_DODGE, 0f);
        if (perk > 0f && ClanCanonEvents.liquidBlocked(victim, event.getSource())) {
            perk = 0f; // lightning breaks hydrification (the Hōzuki)
        }
        Player hozuki = victim instanceof Player p ? p : null; // players spend body water (BodyWater); NPCs, chakra
        float hydrify = hozuki != null ? BodyWater.chance(hozuki, perk) : hydrifyChance(victim, perk);
        float chance = Math.min(Perks.MAX_DODGE, phase + hydrify);
        if (chance <= 0f || victim.getRandom().nextFloat() >= chance) {
            return;
        }
        // Which body let the blow through: water (hydrification, costs chakra) or smoke (free).
        boolean water = hydrify > 0f && victim.getRandom().nextFloat() * (phase + hydrify) < hydrify;
        if (water && !(hozuki != null ? BodyWater.pay(hozuki) : com.noirm.combat.ChakraReinforcement.pay(victim, hydrifyCost()))) {
            if (phase <= 0f) {
                return; // no chakra left to liquefy: the blow lands
            }
            water = false;
        }
        {
            event.setCanceled(true);
            if (victim.level() instanceof ServerLevel level) {
                level.sendParticles(water ? ParticleTypes.SPLASH : ParticleTypes.LARGE_SMOKE, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                        victim.getZ(), water ? 30 : 14, victim.getBbWidth() * 0.5, victim.getBbHeight() * 0.3, victim.getBbWidth() * 0.5, 0.05);
                level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), water ? SoundEvents.PLAYER_SPLASH : SoundEvents.FIRE_EXTINGUISH,
                        SoundSource.PLAYERS, 0.6f, 1.4f);
            }
        }
    }

    /** Damage dealt and taken, damage over time, fire weakness, and the chakra-eating insects. */
    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        DamageSource source = event.getSource();
        float amount = event.getAmount();
        Map<Perk, Float> mine = Perks.totals(victim);
        if (!mine.isEmpty()) {
            amount *= Math.max(Perks.MIN_MULTIPLIER, 1f + mine.getOrDefault(Perk.DAMAGE_TAKEN, 0f));
            if (dot(source)) {
                amount *= Math.max(0f, 1f - Math.min(0.9f, mine.getOrDefault(Perk.DOT_RESIST, 0f)));
            }
            if (source.is(DamageTypeTags.IS_FIRE)) {
                amount *= 1f + mine.getOrDefault(Perk.FIRE_WEAKNESS, 0f);
            }
        }
        if (melee(source) && source.getEntity() instanceof LivingEntity attacker) {
            Map<Perk, Float> theirs = Perks.totals(attacker);
            if (!theirs.isEmpty()) {
                amount *= Math.max(Perks.MIN_MULTIPLIER, 1f + theirs.getOrDefault(Perk.MELEE_DAMAGE, 0f));
                float leech = theirs.getOrDefault(Perk.CHAKRA_LEECH, 0f);
                if (leech > 0f) {
                    leech(attacker, victim, leech);
                }
            }
        }
        if (amount != event.getAmount()) {
            event.setAmount(amount);
        }
    }

    /** The insects feed on a chakra user's chakra; half comes back to their host. */
    private static void leech(LivingEntity attacker, LivingEntity victim, float amount) {
        if (!(victim instanceof Player target)) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(target).orElse(null);
        if (data == null || data.getChakra() <= 0f) {
            return;
        }
        float taken = Math.min(amount, data.getChakra());
        data.setChakra(data.getChakra() - taken);
        if (attacker instanceof Player host) {
            ShinobiCapability.get(host).ifPresent(d -> d.setChakra(d.getChakra() + taken * 0.5f));
        }
    }

    /** A loud chakra (the Uzumaki, the Senju, the Hoshigaki): mobs and beasts notice you from further away. */
    @SubscribeEvent
    public static void visibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide()) {
            float loud = Perks.beaconMultiplier(player);
            if (loud > 1f) {
                event.modifyVisibility(loud);
            }
        }
    }

    /** Insects (or a hardy body) eat poison: poison and wither don't take hold. */
    @SubscribeEvent
    public static void effectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        var effect = event.getEffectInstance().getEffect();
        if ((effect == MobEffects.POISON || effect == MobEffects.WITHER) && Perks.has(event.getEntity(), Perk.POISON_IMMUNITY)) {
            event.setResult(Event.Result.DENY);
        }
    }

    // ---------------------------------------------------------------- rules (public for tests)

    /** A blow or a projectile from someone, not a jutsu, fire or explosion. */
    public static boolean physical(DamageSource source) {
        return source.getEntity() != null && !source.is(DamageTypes.INDIRECT_MAGIC) && !source.is(DamageTypes.MAGIC)
                && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_EXPLOSION)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && (source.getDirectEntity() instanceof LivingEntity || source.getDirectEntity() instanceof Projectile);
    }

    /** A hand-to-hand blow (the attacker's own body or weapon). */
    public static boolean melee(DamageSource source) {
        return physical(source) && source.getDirectEntity() == source.getEntity();
    }

    public static boolean dot(DamageSource source) {
        if (source.getEntity() != null) {
            return false;
        }
        for (var key : DOT) {
            if (source.is(key)) {
                return true;
            }
        }
        return false;
    }

    /** In water, in the rain, or with water close by (a river, the sea). */
    /**
     * Hōzuki hydrification for NPCs (v0.35.1, owner; players use {@link BodyWater}): the body liquefies anywhere, kept hydrated from the water
     * bottle. Away from water a blow washes through at {@code clans.hydrifyDryShare} of the perk's value
     * (0.75 × 0.6 ≈ 45%); wet (in water, rain or next to it) at the full value (75%). Each dodge costs
     * {@link #hydrifyCost()} chakra. {@code perk} is already scaled for DNA implants by {@code Perks.totals}.
     */
    public static float hydrifyChance(LivingEntity entity, float perk) {
        if (perk <= 0f) {
            return 0f;
        }
        return wet(entity) ? perk : perk * (float) com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.HYDRIFY_DRY_SHARE);
    }

    /** Chakra one liquefied dodge costs (scaled by the difficulty's chakra cost). */
    public static float hydrifyCost() {
        return (float) (com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.HYDRIFY_CHAKRA_COST)
                * com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.CHAKRA_COST));
    }

    public static boolean wet(LivingEntity entity) {
        return entity.isInWaterRainOrBubble() || com.noirm.jutsu.JutsuCaster.nearWater(entity);
    }
}
