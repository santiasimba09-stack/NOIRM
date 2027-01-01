package com.noirm.jutsu;

import com.noirm.Noirm;
import com.noirm.awakening.AwakeningData;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanTrait;
import com.noirm.clan.Nature;
import com.noirm.combat.CombatSystem;
import com.noirm.biju.BijuSystem;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.Sharingan;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Casting jutsu, for players (keys 1–4 → loadout slots) and NPCs. Server side only.
 *
 * <p>Costs: TAP pays when cast, CHARGE pays when charging starts, CHANNEL pays every tick.
 * Power and cost depend on nature affinity, mastery, clan traits and states (locked in, cloak).
 */
public final class JutsuCaster {
    /** What can stop a cast. Each has a message ({@code message.noirm.jutsu.<name>}). */
    public enum Result { OK, EMPTY_SLOT, UNKNOWN, COOLDOWN, NO_CHAKRA, NO_NATURE, NEEDS_DOJUTSU, NEEDS_CLOAK, BUSY, SEALED, NEEDS_GATE, TOO_HURT, TOO_DEMANDING, NOT_CLAN, NEEDS_HOUND, NEEDS_COLONY, DRAINED, NEEDS_ARM, NO_SEALS, PHASED, ARMS_HANG, NO_TARGET }

    /**
     * A jutsu in progress: hand seals before a TAP jutsu (or an NPC's cast) fires, or a CHARGE or
     * CHANNEL jutsu being held. The first {@code sealTicks} are the <b>seal phase</b>: the caster
     * moves at {@link #WEAVING_SPEED} and a hit can pause, slow or break the seals.
     */
    public static final class Casting {
        final ResourceLocation id;
        final JutsuDefinition def;
        final int slot;
        /** Chakra paid when it started: refunded if a charge is released too early, partly lost if the seals break. */
        final float paid;
        /** TAP jutsu and NPC casts: fire with {@link #charge} once the seals are done. */
        final boolean firesAfterSeals;
        final float charge;
        /** Length of the seal phase, for the HUD bar of a TAP jutsu. */
        final int sealTotal;
        int ticks;
        /** Ticks of hand seals left (0 = past the seal phase, or none). */
        int sealTicks;
        /** Ticks the seals are held up by a light hit, and how many have been added so far. */
        int pauseTicks;
        int pausedTotal;
        /** Held after its seals: ticks of chakra gone in on top, and how big it can get (1: not this one). */
        int pour, full;
        float limit = 1f;
        boolean drawn;

        /** How big it comes out now, 1-2. */
        public float grown() {
            return limit <= 1f ? 1f : 1f + Math.min(limit - 1f, pour / (float) Mastery.POUR_TICKS);
        }

        public boolean pouring() {
            return pour > 0;
        }

        private int pourMax() {
            return Math.max(1, Math.round((limit - 1f) * Mastery.POUR_TICKS));
        }

        /** What the HUD's bar shows. */
        public int barTicks() {
            return pour > 0 ? Math.min(pour, pourMax()) : ticks;
        }

        Casting(ResourceLocation id, JutsuDefinition def, int slot, float paid, boolean firesAfterSeals, float charge, int sealTicks) {
            this.id = id;
            this.def = def;
            this.slot = slot;
            this.paid = paid;
            this.firesAfterSeals = firesAfterSeals;
            this.charge = charge;
            this.sealTicks = sealTicks;
            this.sealTotal = sealTicks;
        }

        /** Still forming hand seals? */
        public boolean sealing() {
            return sealTicks > 0;
        }

        /** The full length of the HUD bar: the seals for a TAP jutsu, the charge or the channel otherwise. */
        public int barMax() {
            return pour > 0 ? pourMax() : firesAfterSeals ? sealTotal : def.cast() == CastType.CHARGE ? def.maxCharge() : def.maxDuration();
        }

        public ResourceLocation id() {
            return id;
        }

        public int slot() {
            return slot;
        }

        public int ticks() {
            return ticks;
        }

        public JutsuDefinition def() {
            return def;
        }
    }

    private static final Map<LivingEntity, Casting> CASTING = com.noirm.data.BodyMaps.weak();
    /** Cooldowns for NPCs (players keep theirs in their JutsuBook): jutsu → game time ready. */
    private static final Map<LivingEntity, Map<ResourceLocation, Long>> NPC_READY_AT = new WeakHashMap<>();

    // ------------------------------------------------------------ the seal phase (blueprint section 4)

    /** Ticks per hand seal before a TAP jutsu (the seal animation, sped up). */
    public static final int SEAL_PHASE_TICKS_PER_SEAL = 2;
    /** No jutsu spends longer than this on its seals before it fires. */
    public static final int SEAL_PHASE_MAX_TICKS = 12;
    /** Movement while weaving seals: 80% speed. */
    public static final float WEAVING_SPEED = 0.8f;
    /** A hit below this fraction of max health only pauses the seals... */
    public static final float LIGHT_HIT = 0.08f;
    /** ...below this one it slows you hard for a moment; at or above it (or a stagger) the seals break. */
    public static final float HEAVY_HIT = 0.20f;
    /** A light hit holds the seals up this long, at most {@link #MAX_PAUSE_TICKS} in all per cast. */
    public static final int LIGHT_PAUSE_TICKS = 4;
    public static final int MAX_PAUSE_TICKS = 12;
    /** A medium hit: Slowness IV for a second. */
    public static final int MEDIUM_SLOW_TICKS = 20;
    public static final int MEDIUM_SLOW_LEVEL = 3;
    /** Broken seals: this fraction of the jutsu's chakra cost is lost (the rest of what was paid comes back). */
    public static final float FIZZLE_BACKLASH = 0.5f;
    /** Broken seals start no cooldown for players; NPCs wait this long before they try again. */
    public static final int FIZZLE_NPC_COOLDOWN = 20;

    // ------------------------------------------------------------ spam fall-off

    /** Each quick recast of the same minor (E/D/C) projectile jutsu: -20% damage... */
    public static final float SPAM_STEP = 0.2f;
    /** ...down to 40%. */
    public static final float SPAM_FLOOR = 0.4f;
    /** "Quick" = within 3 s of it being ready again (its cooldown + this). */
    public static final int SPAM_WINDOW_TICKS = 60;

    private static final java.util.UUID WEAVING_ID = java.util.UUID.fromString("6f1c0a52-3b9e-4d77-9a1e-5e0c7a3f2b11");
    private static final net.minecraft.world.entity.ai.attributes.AttributeModifier WEAVING = new net.minecraft.world.entity.ai.attributes.AttributeModifier(
            WEAVING_ID, "noirm.weaving_seals", WEAVING_SPEED - 1f, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL);
    /** Per caster: jutsu -> {game time until which a recast counts as spam, streak}. Touched only when a jutsu fires. */
    private static final Map<LivingEntity, Map<ResourceLocation, long[]>> SPAM = new WeakHashMap<>();

    private JutsuCaster() {}

    public static Casting casting(LivingEntity entity) {
        return entity == null ? null : CASTING.get(entity);
    }

    /** What this one is casting or holding right now, or null. */
    public static ResourceLocation castingId(LivingEntity entity) {
        Casting casting = CASTING.get(entity);
        return casting == null ? null : casting.id;
    }

    /** How long this jutsu's seals take before it fires: 2 ticks a seal, at most 12; 0 if it has none or is quick. */
    public static int sealPhaseTicks(ResourceLocation id, JutsuDefinition def) {
        JutsuSeals.Sequence seals = def.quick() || def.isAburame() ? null : JutsuSeals.get(id); // insects need no seals
        return seals == null || seals.seals().isEmpty() ? 0
                : Math.min(SEAL_PHASE_MAX_TICKS, SEAL_PHASE_TICKS_PER_SEAL * seals.seals().size());
    }

    /** Is the 80%-speed weaving modifier on this entity? */
    public static boolean isWeaving(LivingEntity entity) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance speed = entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        return speed != null && speed.getModifier(WEAVING_ID) != null;
    }

    private static void startWeaving(LivingEntity entity) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance speed = entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(WEAVING_ID) == null) {
            speed.addTransientModifier(WEAVING); // transient: never saved, so it can't survive a relog
            sendSealState(entity, true);
        }
    }

    private static void stopWeaving(LivingEntity entity) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance speed = entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(WEAVING_ID) != null) {
            speed.removeModifier(WEAVING_ID);
            sendSealState(entity, false);
        }
    }

    /** The weaving slow is on exactly while the seals are formed: tell the player's client (no melee meanwhile, see {@link com.noirm.combat.SealLock}). */
    private static void sendSealState(LivingEntity entity, boolean forming) {
        if (entity instanceof net.minecraft.server.level.ServerPlayer player) {
            com.noirm.network.NoirmNetwork.sendToPlayer(player, new com.noirm.network.MovementPackets.SealState(forming));
        }
    }

    /** Ends whatever is in progress, with no effects (death, logout): the weaving slow always goes with it. */
    public static void cancel(LivingEntity entity) {
        end(entity);
    }

    /** What {@code casting} would be if {@code caster} let it go this moment ({@link JutsuMeeting}: it is needed now). */
    static JutsuContext now(LivingEntity caster, Casting casting) {
        float charge = casting.def.cast() == CastType.CHARGE ? net.minecraft.util.Mth.clamp(casting.ticks / (float) Math.max(1, casting.def.maxCharge()), 0.3f, 1f) : casting.charge;
        return new JutsuContext(caster, casting.id, casting.def, power(caster, casting.id, casting.def), charge, Math.min(2f, casting.grown()));
    }

    /** What {@code entity} is casting is out, in another way than by itself: it counts as cast. */
    static void spend(LivingEntity entity) {
        Casting casting = CASTING.get(entity);
        if (casting != null) {
            stop(entity, casting, true);
        }
    }

    /** Forgets a casting and drops the weaving slow. Every way a cast ends goes through here. */
    private static void end(LivingEntity entity) {
        Casting casting = CASTING.remove(entity);
        stopWeaving(entity);
        if (casting != null && !casting.firesAfterSeals) {
            JutsuSounds.stopHeld(entity); // a charge or channel ends: its held hum stops with it
        }
    }

    /** Starts the hand seals: the sequence's animation fitted to {@code animationTicks}, and the weaving slow. */
    private static void startSeals(LivingEntity caster, ResourceLocation id, Casting casting, int animationTicks) {
        JutsuSeals.Sequence seals = JutsuSeals.get(id);
        com.noirm.dojutsu.Insight.seals(caster, id, casting.sealTicks);
        if (seals != null) {
            castAnimation(caster, FreeHands.oneHanded(caster, casting.def) ? FreeHands.ONE_HAND : seals.animation(id), animationTicks);
        }
        if (casting.sealTicks > 0) {
            startWeaving(caster);
        }
    }

    /**
     * The caster took {@code amount} damage. In the seal phase: a light hit pauses the seals, a
     * medium one slows you hard, a heavy one breaks them (see {@link #fizzle}).
     */
    public static void onHurt(LivingEntity entity, float amount) {
        Casting casting = CASTING.get(entity);
        if (casting == null || casting.sealTicks <= 0 && casting.pour == 0 || amount <= 0) {
            return;
        }
        float scale = amount / Math.max(1f, entity.getMaxHealth());
        if (scale < LIGHT_HIT && Mastery.level(entity, casting.id) >= Mastery.STEADY) {
            return; // hands that know it don't stop for a scratch
        }
        if (scale >= HEAVY_HIT) {
            fizzle(entity, casting);
        } else if (scale >= LIGHT_HIT) {
            entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,
                    MEDIUM_SLOW_TICKS, MEDIUM_SLOW_LEVEL, false, false, true));
            if (entity instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.noirm.jutsu.seals_shaken"), true);
            }
        } else {
            int pause = Math.min(LIGHT_PAUSE_TICKS, MAX_PAUSE_TICKS - casting.pausedTotal);
            if (pause > 0) {
                casting.pauseTicks += pause;
                casting.pausedTotal += pause;
                // The hands hold still for the pause (the animation's hit-stop).
                com.noirm.network.NoirmNetwork.sendToTrackingAndSelf(entity, new com.noirm.network.CombatClientPackets.PlayAnimation(
                        entity.getId(), com.noirm.network.CombatClientPackets.HITSTOP, pause));
            }
        }
    }

    /**
     * The seals broke: the jutsu fizzles in a puff of black smoke, {@link #FIZZLE_BACKLASH} of its
     * cost is lost (the rest of what was paid comes back) and no cooldown starts.
     */
    public static void fizzle(LivingEntity entity, Casting casting) {
        end(entity);
        if (entity instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(data -> {
                if (!player.getAbilities().instabuild) {
                    float net = casting.paid - FIZZLE_BACKLASH * cost(player, casting.id, casting.def);
                    data.setChakra(Math.max(0f, data.getChakra() + net));
                }
                data.markPowersDirty();
            });
            player.displayClientMessage(Component.translatable("message.noirm.jutsu.fizzled"), true);
        } else {
            if (entity instanceof com.noirm.entity.SparringNinja ninja && !(ninja instanceof com.noirm.entity.ShadowClone)) {
                // The fight goal paid the full cost up front: give back all but the backlash.
                ninja.setChakra(ninja.chakra() + (1f - FIZZLE_BACKLASH) * cost(ninja, casting.id, casting.def));
            }
            NPC_READY_AT.computeIfAbsent(entity, e -> new HashMap<>()).put(casting.id, entity.level().getGameTime() + FIZZLE_NPC_COOLDOWN);
        }
        net.minecraft.world.phys.Vec3 hands = entity.getEyePosition().add(entity.getViewVector(1f).scale(0.6)).add(0, -0.45, 0);
        com.noirm.vfx.Vfx.burst(entity.level(), com.noirm.vfx.Vfx.smoke(0x151515, 0.45f, 34), hands, 14, 0.3, 0.03);
        com.noirm.vfx.Vfx.burst(entity.level(), com.noirm.vfx.Vfx.smoke(0x050505, 0.7f, 50), hands.add(0, 0.2, 0), 6, 0.4, 0.02);
        com.noirm.vfx.Vfx.radial(entity.level(), com.noirm.vfx.Vfx.spark(0x6A5A8A, 0.1f, 6), hands, 5, 0.25);
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, 0.8f);
    }

    /**
     * Spam fall-off: recasting the same minor (E/D/C) projectile jutsu within
     * {@link #SPAM_WINDOW_TICKS} of it being ready again weakens it by {@link #SPAM_STEP} a time,
     * down to {@link #SPAM_FLOOR}; a pause resets it. Records this cast and returns its multiplier.
     */
    public static float spamFactor(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        if (!"projectile".equals(def.behavior()) || !isMinorRank(def.rank())) {
            return 1f;
        }
        long now = caster.level().getGameTime();
        long[] track = SPAM.computeIfAbsent(caster, e -> new HashMap<>()).computeIfAbsent(id, k -> new long[] {Long.MIN_VALUE, 0});
        track[1] = now <= track[0] ? track[1] + 1 : 0;
        track[0] = now + cooldown(caster, id, def) + SPAM_WINDOW_TICKS;
        return Math.max(SPAM_FLOOR, 1f - SPAM_STEP * track[1]);
    }

    private static boolean isMinorRank(String rank) {
        return "E".equals(rank) || "D".equals(rank) || "C".equals(rank);
    }

    // ------------------------------------------------------------ players

    /** The jutsu whose key a player is holding down right now (a tap jutsu that stays while held: the Rotation). */
    private static final Map<LivingEntity, ResourceLocation> HELD = com.noirm.data.BodyMaps.weak();

    /** Is {@code player} holding the key of {@code id}? */
    static boolean keyHeld(Player player, ResourceLocation id) {
        return id.equals(HELD.get(player));
    }

    /** As the caster would cast {@code id} right now. */
    static JutsuContext context(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        return new JutsuContext(caster, id, def, power(caster, id, def), 1f);
    }

    public static Result onKey(Player player, int slot, boolean pressed) {
        if (!pressed) {
            HELD.remove(player);
            Casting casting = CASTING.get(player);
            if (casting != null && casting.slot == slot && !casting.firesAfterSeals) {
                release(player, casting);
            }
            return Result.OK;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return Result.UNKNOWN;
        }
        ResourceLocation id = data.jutsu().slot(slot);
        if (id != null) {
            HELD.put(player, id);
        }
        Result result = tryStart(player, data, id, slot);
        if (result != Result.OK && !(result == Result.NO_CHAKRA && com.noirm.chakra.Depletion.warned(player))) {
            player.displayClientMessage(Component.translatable("message.noirm.jutsu." + result.name().toLowerCase(java.util.Locale.ROOT)), true);
        }
        return result;
    }

    /** The "slot" of a jutsu started from the Mangekyō's wheel ({@code dojutsu/EyeWheel}): nobody holds its key, so it lets go by itself. */
    public static final int WHEEL_SLOT = 40;

    /** Starts {@code id} without a loadout slot (the Mangekyō's wheel). A charge fires when full, or at {@link #letGo}. */
    public static Result fromWheel(Player player, ShinobiData data, ResourceLocation id) {
        return tryStart(player, data, id, WHEEL_SLOT);
    }

    /** Lets go of what the wheel started. False if nothing of it is running. */
    public static boolean letGo(Player player) {
        Casting casting = CASTING.get(player);
        if (casting == null || casting.slot != WHEEL_SLOT || casting.firesAfterSeals) {
            return false;
        }
        release(player, casting);
        return true;
    }

    private static Result tryStart(Player player, ShinobiData data, ResourceLocation id, int slot) {
        if (id == null) {
            return Result.EMPTY_SLOT;
        }
        JutsuDefinition def = JutsuData.get(id);
        if (def == null || !data.jutsu().knows(id)) {
            return Result.UNKNOWN;
        }
        if (def.behavior().equals("mode") && ModeSystem.isActive(player, id)) {
            ModeSystem.end(player, id); // switching a mode off is free and ignores its cooldown
            return Result.OK;
        }
        if (def.behavior().equals("sage_mode") && com.noirm.senjutsu.SageMode.isActive(player)) {
            com.noirm.senjutsu.SageMode.end(player, false); // so is leaving Sage Mode
            return Result.OK;
        }
        // Kai works while stunned; insects act on their own, so an Aburame sends them even bound or stunned.
        if (CASTING.containsKey(player) || !CombatSystem.canAct(player) && !"genjutsu_release".equals(def.behavior()) && !def.isAburame()) {
            return Result.BUSY;
        }
        Result check = checkRequirements(player, id, def);
        if (check != Result.OK) {
            return check;
        }
        if (data.jutsu().cooldown(id) > 0) {
            return Result.COOLDOWN;
        }
        float cost = cost(player, id, def) * (def.cast() == CastType.CHANNEL ? 1f / 20f : 1f);
        if (!player.getAbilities().instabuild && !data.tryConsumeChakra(cost)
                && (def.cast() == CastType.CHANNEL || !com.noirm.chakra.Depletion.overdraw(player, data, id, cost))) {
            return Result.NO_CHAKRA;
        }
        JutsuSeals.Sequence named = JutsuSeals.get(id);
        if (named != null) {
            player.displayClientMessage(named.describe(), true); // the seals, above the hotbar
        }
        float paid = player.getAbilities().instabuild ? 0f : cost;
        com.noirm.rinnegan.Rinnegan.makeWay(player, data, id); // a Mangekyō's art needs its eye back from the rings
        if (def.cast() == CastType.TAP) {
            int seals = com.noirm.run.RunRules.sealless(player) || com.noirm.dojutsu.EyeFight.sameSeals(player, id) ? 0 // the Sealless gift: no seals at all
                    : Mastery.seals(player, id, FreeHands.ticks(player, def, com.noirm.master.MasterPerks.sealTicks(player, sealPhaseTicks(id, def)))); // Swift Seals: faster hands
            if (seals == 0) {
                execute(player, id, def, 1f); // no seals, or a reflex jutsu: at once
            } else {
                Casting casting = new Casting(id, def, slot, paid, true, 1f, seals);
                casting.limit = Mastery.pours(def) ? Mastery.limit(player, data.jutsu().masteryLevel(id)) : 1f;
                CASTING.put(player, casting);
                startSeals(player, id, casting, seals); // the seals, sped up; it fires when they're done
                data.markPowersDirty();
            }
        } else {
            JutsuSeals.Sequence seals = def.quick() || def.isAburame() ? null : JutsuSeals.get(id);
            // Charged and channelled jutsu keep their flow: the seals they form while charging are the seal phase.
            int sealTicks = seals == null ? 0 : Mastery.seals(player, id, FreeHands.ticks(player, def, com.noirm.master.MasterPerks.sealTicks(player, seals.ticks())));
            Casting casting = new Casting(id, def, slot, paid, false, 1f, sealTicks);
            CASTING.put(player, casting);
            com.noirm.dojutsu.Izanagi.warn(player, def.behavior());
            if (seals != null) {
                startSeals(player, id, casting, sealTicks); // this jutsu's own seals
            } else {
                castAnimation(player, "cast_seals", def.cast() == CastType.CHARGE ? Math.max(8, def.minCharge()) : 14);
            }
            if (def.cast() == CastType.CHANNEL) {
                runBehavior(player, id, def, 1f, true, 0);
            }
            data.markPowersDirty();
        }
        return Result.OK;
    }

    /** Called every server tick for every living entity: advances charging and channeling. */
    public static void tick(LivingEntity entity) {
        Casting casting = CASTING.get(entity);
        if (casting == null) {
            if ((entity.tickCount & 15) == 0) {
                stopWeaving(entity); // a safety net: the weaving slow never outlives its cast
            }
            return;
        }
        if (!entity.isAlive()) {
            stop(entity, casting, false);
            return;
        }
        if (CombatSystem.isStaggered(entity) && !casting.def.isAburame()) { // a stagger doesn't stop insects
            if (casting.sealTicks > 0 || casting.pour > 0) {
                fizzle(entity, casting); // staggered or knocked down mid-seal: the seals break
            } else {
                stop(entity, casting, false);
            }
            return;
        }
        if (casting.pauseTicks > 0) {
            casting.pauseTicks--; // a light hit holds the seals up
            return;
        }
        if (casting.sealTicks > 0) {
            if ((casting.sealTotal - casting.sealTicks) % SEAL_PHASE_TICKS_PER_SEAL == 0) {
                JutsuSounds.sealClap(entity); // one soft clap per seal
            }
            if (--casting.sealTicks == 0) {
                if (!casting.firesAfterSeals || casting.limit <= 1f) {
                    stopWeaving(entity);
                }
                JutsuSounds.sealsComplete(entity);
            }
        }
        if (!casting.drawn && casting.sealTicks <= CastPoses.DRAW && casting.def.cast() != CastType.CHANNEL) {
            casting.drawn = true;
            CastPoses.draw(entity, casting.def);
        }
        if (casting.firesAfterSeals) {
            casting.ticks++;
            if (casting.sealTicks == 0) {
                if (pour(entity, casting)) {
                    return; // the key is still down: more goes in
                }
                end(entity);
                GROWN.put(entity, casting.grown());
                execute(entity, casting.id, casting.def, casting.charge);
                GROWN.remove(entity);
                if (entity instanceof Player player) {
                    ShinobiCapability.get(player).ifPresent(ShinobiData::markPowersDirty);
                } else {
                    afterNpcCast(entity, casting.id, casting.def);
                }
            }
            return;
        }
        if (casting.def.cast() == CastType.CHARGE && casting.ticks < casting.def.maxCharge()
                && entity instanceof Player player && !player.getAbilities().instabuild) {
            // Charging pours more chakra in; with none left, the charge stops growing.
            float extra = cost(player, casting.id, casting.def) * CHARGE_EXTRA_COST / Math.max(1, casting.def.maxCharge());
            boolean paid = ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(extra)).orElse(false);
            if (!paid) {
                if (casting.slot == WHEEL_SLOT) {
                    release(entity, casting);
                }
                return;
            }
        }
        casting.ticks++;
        if (casting.slot == WHEEL_SLOT && casting.def.cast() == CastType.CHARGE && casting.ticks > casting.def.maxCharge()) {
            release(entity, casting); // full, and no key to let go of
            return;
        }
        JutsuSounds.held(entity, casting.def, casting.ticks);
        if (casting.def.cast() == CastType.CHARGE) {
            if (casting.def.behavior().equals("kamui")) {
                // The left eye's vortex grows on its target, every tick while held (it comes from the eye, not the hand).
                com.noirm.dojutsu.kamui.Kamui.charging(entity, casting.def, casting.ticks);
            } else if (casting.def.behavior().equals("rasengan")) {
                CanonTechniques.rasenganOrb(entity, Math.min(1f, casting.ticks / (float) Math.max(1, casting.def.maxCharge())),
                        casting.def.nature().orElse(null)); // a creation's ball takes its nature's colours
            } else if (com.noirm.dojutsu.Mangekyo.isMangekyoJutsu(casting.id)) {
                if (casting.ticks % 6 == 0) {
                    com.noirm.dojutsu.MangekyoAbilities.glint(entity); // it gathers in the eye, not in the hands
                }
            } else if (casting.ticks <= casting.def.maxCharge() && casting.ticks % 2 == 0) {
                // Anticipation: energy gathers in front of the caster, tighter and brighter as it fills.
                float progress = Math.min(1f, casting.ticks / (float) Math.max(1, casting.def.maxCharge()));
                net.minecraft.world.phys.Vec3 hand = entity.getEyePosition().add(entity.getViewVector(1f).scale(0.8)).add(0, -0.35, 0);
                com.noirm.vfx.Vfx.Palette palette = com.noirm.vfx.Vfx.tint(entity, com.noirm.vfx.Vfx.palette(casting.def.nature().orElse(null))); // the opening in the caster's colour (wave 5)
                com.noirm.vfx.Vfx.gather(entity.level(), hand, palette, 1.2f - 0.6f * progress, 3 + Math.round(progress * 4));
                KekkeiTechniquesA.charging(entity, casting.def, progress); // Storm, Lava and Explosion gather their own way
                if (casting.def.behavior().equals("dash_strike")) {
                    // Chidori: "a thousand birds" chirping in the hand.
                    com.noirm.vfx.Vfx.ink(com.noirm.vfx.ink.InkKind.ARCS, com.noirm.vfx.Vfx.palette(com.noirm.clan.Nature.LIGHTNING)).at(hand).size(0.45 + 0.5 * progress).wide(5).power(0.6).life(4).key(entity, 6).send(entity.level());
                    // Arcs leap from the hand to the ground, longer as it fills.
                    for (int i = 0; i < 1 + Math.round(progress * 2); i++) {
                        net.minecraft.world.phys.Vec3 ground = hand.add((entity.getRandom().nextDouble() - 0.5) * 2.5 * (0.5 + progress),
                                -1.2 - entity.getRandom().nextDouble(), (entity.getRandom().nextDouble() - 0.5) * 2.5 * (0.5 + progress));
                        com.noirm.vfx.LightningVfx.bolt(entity.level(), hand, ground, com.noirm.vfx.LightningVfx.BLUE_WHITE, 0.07f + 0.06f * progress, 4, 2,
                                com.noirm.vfx.LightningVfx.FORKY | (progress > 0.6f ? com.noirm.vfx.LightningVfx.IMPACT : 0));
                    }
                }
            }
            return;
        }
        // CHANNEL: pay, act, stop when out of chakra or time
        if (entity instanceof Player player && !player.getAbilities().instabuild) {
            boolean paid = ShinobiCapability.get(player)
                    .map(d -> d.tryConsumeChakra(cost(player, casting.id, casting.def) / 20f)).orElse(false);
            if (!paid) {
                stop(entity, casting, true);
                return;
            }
        }
        runBehavior(entity, casting.id, casting.def, 1f, false, casting.ticks);
        if (casting.ticks >= casting.def.maxDuration()) {
            stop(entity, casting, true);
        }
    }

    /** How big the jutsu going off right now is (1-2). */
    private static final Map<LivingEntity, Float> GROWN = com.noirm.data.BodyMaps.weak();

    /** A great jutsu, its seals done and its key still held: one more tick of chakra into it. False: let it go. */
    private static boolean pour(LivingEntity entity, Casting casting) {
        if (casting.limit <= 1f || !(entity instanceof Player player) || !keyHeld(player, casting.id)) {
            return false;
        }
        if (casting.pour < casting.pourMax()) {
            float more = cost(player, casting.id, casting.def) * Mastery.POUR_COST / Mastery.POUR_TICKS;
            if (!player.getAbilities().instabuild && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(more)).orElse(false)) {
                return false;
            }
            if (++casting.pour == casting.pourMax()) {
                JutsuSounds.sealsComplete(entity); // full: that is all it takes from you
            }
        } else if (++casting.full > Mastery.HOLD_TICKS) {
            return false;
        }
        JutsuSounds.held(entity, casting.def, casting.pour);
        if (entity.tickCount % 3 == 0) {
            com.noirm.vfx.Vfx.ink(com.noirm.vfx.ink.InkKind.GATHER, com.noirm.vfx.Vfx.palette(casting.def.nature().orElse(null)))
                    .at(entity.getEyePosition().add(entity.getViewVector(1f).scale(0.7)).add(0, -0.4, 0)).size(0.4 + 0.7 * (casting.grown() - 1)).wide(8).life(6).key(entity, 5).send(entity.level());
        }
        com.noirm.chakra.Aura.stir(entity, 0.03f);
        return true;
    }

    private static void release(LivingEntity entity, Casting casting) {
        if (casting.def.cast() == CastType.CHARGE) {
            if (casting.ticks < casting.def.minCharge()) {
                if (entity instanceof Player player) {
                    player.displayClientMessage(Component.translatable("message.noirm.jutsu.not_charged"), true);
                    ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() + casting.paid));
                }
                stop(entity, casting, false);
                return;
            }
            int range = Math.max(1, casting.def.maxCharge() - casting.def.minCharge());
            float charge = Math.min(1f, (casting.ticks - casting.def.minCharge()) / (float) range);
            end(entity);
            GROWN.put(entity, 1f + (Mastery.limit(entity, Mastery.level(entity, casting.id)) - 1f) * charge * (Mastery.great(casting.def) ? 0.8f : 0.4f));
            execute(entity, casting.id, casting.def, charge);
            GROWN.remove(entity);
        } else {
            stop(entity, casting, true);
        }
    }

    /** Ends a charge/channel. {@code completed} channels go on cooldown and earn mastery. */
    private static void stop(LivingEntity entity, Casting casting, boolean completed) {
        end(entity);
        if (completed) {
            afterCast(entity, casting.id, casting.def);
        }
        if (entity instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(ShinobiData::markPowersDirty);
        }
    }

    // ------------------------------------------------------------ NPCs

    /**
     * An NPC casts a jutsu directly (no chakra; its own cooldowns). Returns true if cast, or if
     * its hand seals started: like a player's, it fires when they're done, and can be broken.
     */
    public static boolean npcCast(LivingEntity caster, ResourceLocation id, float charge) {
        JutsuDefinition def = JutsuData.get(id);
        if (def == null || CASTING.containsKey(caster) || !CombatSystem.canAct(caster) && !def.isAburame()
                || checkRequirements(caster, id, def) != Result.OK) {
            return false;
        }
        long now = caster.level().getGameTime();
        Map<ResourceLocation, Long> ready = NPC_READY_AT.computeIfAbsent(caster, e -> new HashMap<>());
        if (ready.getOrDefault(id, 0L) > now) {
            return false;
        }
        if (def.cast() == CastType.CHANNEL) {
            return false; // NPCs only use instant jutsu for now
        }
        int seals = com.noirm.run.RunRules.sealless(caster) ? 0 : sealPhaseTicks(id, def);
        if (seals > 0) {
            Casting casting = new Casting(id, def, -1, 0f, true, charge, seals);
            casting.limit = 1f;
            CASTING.put(caster, casting);
            startSeals(caster, id, casting, seals);
            return true;
        }
        execute(caster, id, def, charge);
        afterNpcCast(caster, id, def);
        return true;
    }

    /**
     * Fires {@code id} from a stored source, a Kote scroll (docs/WAVE_GENETICS.md G2 part 2): no chakra, no hand seals,
     * none of the caster's own cooldown, mastery or lessons; its power is the scroll's ({@code power}), not the caster's.
     * A charge jutsu goes off fully charged; channelled ones can't be stored. False if it can't go off now.
     */
    public static boolean fireStored(LivingEntity caster, ResourceLocation id, float power) {
        JutsuDefinition def = JutsuData.get(id);
        JutsuBehavior behavior = def == null ? null : JutsuBehaviors.get(def.behavior());
        if (behavior == null || def.cast() == CastType.CHANNEL || CASTING.containsKey(caster) || !CombatSystem.canAct(caster)) {
            return false;
        }
        castAnimation(caster, "cast_release", 10);
        JutsuContext context = new JutsuContext(caster, id, def, power, 1f);
        FriendlyZones.mark(caster);
        com.noirm.traits.HitNature.push(def.nature().orElse(null));
        try {
            flourish(caster, id, def);
            GiveWay.before(context); // ninjas near where it goes spring aside
            if (!JutsuMeeting.met(context)) {
                JutsuMeeting.let(caster, () -> behavior.cast(context));
            }
            com.noirm.aburame.Swarms.onJutsuCast(caster, def, power);
            com.noirm.rinnegan.RinneBell.jutsu(caster, def.chakraCost());
            com.noirm.summon.ToadOil.onJutsuCast(caster, id, def);
        } finally {
            com.noirm.traits.HitNature.pop();
        }
        return true;
    }

    /** Lets {@code caster} hold a channelled jutsu for {@code ticks}, whatever it costs (for the recorder of the J screen's little stage). */
    public static void show(LivingEntity caster, ResourceLocation id, int ticks) {
        JutsuDefinition def = JutsuData.get(id);
        JutsuBehavior behavior = JutsuBehaviors.get(def.behavior());
        JutsuContext context = new JutsuContext(caster, id, def, 1f, 1f);
        castAnimation(caster, "cast_seals", ticks);
        flourish(caster, id, def);
        behavior.cast(context);
        int[] tick = {0};
        GreatTechniques.later(now -> {
            behavior.channel(context, ++tick[0]);
            return tick[0] >= ticks || caster.isRemoved();
        });
    }

    /** An NPC's jutsu went off: its cooldown, training and mastery. */
    static void afterNpcCast(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        NPC_READY_AT.computeIfAbsent(caster, e -> new HashMap<>()).put(id, caster.level().getGameTime() + cooldown(caster, id, def));
        if (caster instanceof com.noirm.entity.SparringNinja ninja) {
            com.noirm.ally.AllyTraining.onJutsuCast(ninja, def.chakraCost());
            ninja.addJutsuXp(id, 1);
            ninja.onJutsuCast(id);
        }
    }

    /**
     * Could {@code caster} cast {@code id} as an evasion now (a reflex: no seals): known, allowed, off cooldown, with
     * the chakra for it. Players and ninjas alike; nothing is spent.
     */
    public static boolean readyAsEvasion(LivingEntity caster, ResourceLocation id) {
        JutsuDefinition def = JutsuData.get(id);
        if (def == null || CASTING.containsKey(caster) || checkRequirements(caster, id, def) != Result.OK) {
            return false;
        }
        float cost = cost(caster, id, def);
        if (caster instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            return data != null && data.jutsu().knows(id) && data.jutsu().cooldown(id) <= 0
                    && (player.getAbilities().instabuild || data.getUsableChakra() >= cost);
        }
        if (caster instanceof com.noirm.entity.SparringNinja ninja) {
            return ninja.knownJutsu().contains(id) && npcReady(caster, id) && ninja.chakra() >= cost;
        }
        return false;
    }

    /**
     * Casts {@code id} as an evasion (the evasion system, {@code combat.Evasions}): pays its chakra and starts its
     * cooldown, trains it like a cast, and (if {@code run}) runs its behaviour at once. False if it isn't ready.
     */
    public static boolean castAsEvasion(LivingEntity caster, ResourceLocation id, boolean run) {
        if (!readyAsEvasion(caster, id)) {
            return false;
        }
        JutsuDefinition def = JutsuData.get(id);
        float cost = cost(caster, id, def);
        if (caster instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data == null || !player.getAbilities().instabuild && !data.tryConsumeChakra(cost)) {
                return false;
            }
        } else if (caster instanceof com.noirm.entity.SparringNinja ninja && !ninja.tryUseChakra(cost)) {
            return false;
        }
        if (run) {
            runBehavior(caster, id, def, 1f, true, 0);
        }
        if (caster instanceof Player) {
            afterCast(caster, id, def);
        } else {
            afterNpcCast(caster, id, def);
        }
        return true;
    }

    /** Is this NPC's own cooldown for {@code id} over? */
    public static boolean npcReady(LivingEntity caster, ResourceLocation id) {
        Map<ResourceLocation, Long> ready = NPC_READY_AT.get(caster);
        return ready == null || ready.getOrDefault(id, 0L) <= caster.level().getGameTime();
    }

    // ------------------------------------------------------------ shared

    /** The caster's hands: seals while charging or channelling, a push on release (players and ninjas alike). */
    public static void castAnimation(LivingEntity caster, String name, int ticks) {
        castAnimation(caster, com.noirm.Noirm.id(name), ticks);
    }

    static void castAnimation(LivingEntity caster, ResourceLocation animation, int ticks) {
        if (caster instanceof Player) {
            com.noirm.network.NoirmNetwork.sendToTrackingAndSelf(caster,
                    new com.noirm.network.CombatClientPackets.PlayAnimation(caster.getId(), animation, ticks));
        } else if (caster instanceof com.noirm.combat.CombatAnimated animated) {
            animated.playCombatAnimation(animation, ticks);
        }
    }

    /** Runs {@code id} at full charge at once, its seals and cost already settled; {@code counts}: it earns mastery and a cooldown. */
    public static void executeNow(LivingEntity caster, ResourceLocation id, JutsuDefinition def, boolean counts) {
        if (counts) {
            execute(caster, id, def, 1f);
        } else {
            runBehavior(caster, id, def, 1f, true, 0);
        }
    }

    private static void execute(LivingEntity caster, ResourceLocation id, JutsuDefinition def, float charge) {
        if (!CastPoses.letGo(caster, def)) {
            castAnimation(caster, "cast_release", 10);
        }
        if (com.noirm.workshop.Workshop.misfires(caster, id)) {
            // A creation not yet mastered: the chakra is spent, nothing comes out, but it's practice.
            com.noirm.workshop.Workshop.misfire(caster, id, def);
            afterCast(caster, id, def);
            if (caster instanceof Player player) {
                ShinobiCapability.get(player).ifPresent(data -> data.jutsu().setCooldown(id,
                        Math.round(cooldown(caster, id, def) * com.noirm.workshop.Workshop.MISFIRE_COOLDOWN)));
            }
            return;
        }
        runBehavior(caster, id, def, charge, true, 0);
        com.noirm.dojutsu.EyeFight.eyeJutsuUsed(caster, id);
        afterCast(caster, id, def);
        if (com.noirm.workshop.JutsuDesign.isCreation(id)) {
            com.noirm.workshop.Workshop.backlash(caster, id); // a strong creation tears at its user
        }
    }

    /** What shows as a jutsu leaves its caster: chakra at the hands, or for a Mangekyō's art only its eyes. */
    private static void flourish(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        if (com.noirm.dojutsu.Mangekyo.isMangekyoJutsu(id)) {
            com.noirm.dojutsu.MangekyoAbilities.glint(caster);
        } else {
            com.noirm.vfx.Vfx.castFlourish(caster.level(), caster, com.noirm.vfx.Vfx.palette(def.nature().orElse(null)), def.rank());
        }
    }

    private static void runBehavior(LivingEntity caster, ResourceLocation id, JutsuDefinition def, float charge, boolean start, int tick) {
        JutsuBehavior behavior = JutsuBehaviors.get(def.behavior());
        if (behavior == null) {
            Noirm.LOGGER.error("Jutsu {} uses unknown behavior '{}'", id, def.behavior());
            return;
        }
        // A fresh cast of a minor projectile spammed again and again comes out weaker.
        float power = start ? power(caster, id, def) * spamFactor(caster, id, def) : power(caster, id, def);
        float grown = GROWN.getOrDefault(caster, 1f);
        if (start && !(caster instanceof Player) && Mastery.great(def)) {
            grown = Math.max(grown, 1f + (Mastery.limit(caster, Mastery.level(caster, id)) - 1f - Mastery.LEAST) * 1.2f); // the strong put more in without thinking
        }
        JutsuContext context = new JutsuContext(caster, id, def, power, charge, Math.min(2f, grown));
        FriendlyZones.mark(caster);
        com.noirm.traits.HitNature.push(def.nature().orElse(null)); // the hit's element (clan weaknesses)
        try {
            runBehavior(caster, def, behavior, context, start, tick, power);
        } finally {
            com.noirm.traits.HitNature.pop();
        }
    }

    private static void runBehavior(LivingEntity caster, JutsuDefinition def, JutsuBehavior behavior, JutsuContext context,
                                    boolean start, int tick, float power) {
        ResourceLocation id = context.id();
        if (start) {
            if (!"mode".equals(def.behavior()) || !ModeSystem.isActive(caster, id)) {
                flourish(caster, id, def);
            }
            if (def.nature().orElse(null) == com.noirm.clan.Nature.FIRE && def.chakraCost() >= 45 && caster.level() instanceof net.minecraft.server.level.ServerLevel level) {
                LightningArts.heat(level, caster.position()); // the hot air piles up clouds: a sky for Kirin
            }
            if (def.chakraCost() > 0) {
                Mastery.cast(caster, id);
                com.noirm.chakra.Aura.stir(caster, Mastery.great(def) ? 0.25f * context.grown() : 0.08f);
            }
            com.noirm.weapon.WeaponCare.cast(caster, def.nature().orElse(null));
            Cover.cast(caster, id);
            if (!JutsuMeeting.met(context)) { // something comes the other way: then they push against each other first
                JutsuMeeting.let(caster, () -> behavior.cast(context));
            }
            com.noirm.aburame.Swarms.onJutsuCast(caster, def, power); // fire burns swarms, wind scatters them
            com.noirm.rinnegan.RinneBell.jutsu(caster, def.chakraCost() * context.charge());
            Sharingan.onJutsuCast(caster, id);
            com.noirm.gifts.GiftRules.onJutsuCast(caster, id); // Photographic Memory (wave 3)
            com.noirm.master.ApprenticeEvents.onJutsuCast(caster, id); // lesson steps, homework, the master's eye
            com.noirm.summon.ToadOil.onJutsuCast(caster, id, def); // fire lights toad oil (the Toad Oil Flame Bullet)
        } else {
            behavior.channel(context, tick);
        }
    }

    private static void afterCast(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        com.noirm.world.GreatPower.cast(caster, id, def); // seen from kilometres away (Senrigan)
        if (caster instanceof Player player) {
            com.noirm.combat.PatternMemory.onJutsu(player, id); // ninjas fighting you notice a spammed jutsu
            com.noirm.training.TrainingSystem.onJutsuCast(player, def.behavior()); // Body Flicker trains speed; kill XP
            FreeHands.trained(player, id, def);
            com.noirm.progress.JutsuTrigger.cast(player, def.rank()); // "Path of the Shinobi"
            com.noirm.prosthetic.Prosthetics.onJutsuCast(player, id); // a prosthetic's module wears the arm
            ShinobiCapability.get(player).ifPresent(data -> {
                data.jutsu().setCooldown(id, cooldown(caster, id, def));
                com.noirm.arts.ArtsEvents.onJutsuCast(player, data, id, def); // fusion proof, shape Power stage, mind practice
                int before = data.jutsu().masteryLevel(id);
                float xp = (data.identity().has(ClanTrait.JUTSU_PRODIGY) ? 2 : 1) * com.noirm.traits.Perks.mult(data, com.noirm.traits.Perk.MASTERY);
                int whole = (int) xp;
                data.jutsu().addXp(id, whole + (player.getRandom().nextFloat() < xp - whole ? 1 : 0)); // talents (Prodigy), clan
                Mastery.grown(player, data, id, before);
                data.markPowersDirty();
            });
        }
    }

    /** Nature and dōjutsu requirements (not chakra or cooldown). */
    public static Result checkRequirements(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        if (com.noirm.dojutsu.kamui.Kamui.isKamuiPhased(caster) && !com.noirm.dojutsu.MangekyoAbility.KAMUI_PHASE.equals(id)) {
            return Result.PHASED; // half in the other dimension: only the phase itself answers (docs/WAVE_EYES.md)
        }
        if (Byakugan.armsHang(caster) && !def.quick() && !com.noirm.run.RunRules.sealless(caster)) {
            return Result.ARMS_HANG; // the arms' chakra points are closed: no hand seals
        }
        if (Byakugan.isSealed(caster) || com.noirm.traits.PerkEffects.chakraSealed(caster) || com.noirm.rinnegan.RinneRods.silent(caster)) {
            return Result.SEALED;
        }
        if (!com.noirm.traits.ClanJutsu.allowed(caster, id)) {
            return Result.NOT_CLAN; // a clan's secret technique answers only to its blood
        }
        if (com.noirm.prosthetic.Prosthetics.moduleBlocked(caster, id)) {
            return Result.NEEDS_ARM; // a prosthetic's module: only while a whole arm carries it
        }
        if (com.noirm.aburame.Drain.isDrained(caster)) {
            return Result.DRAINED; // eaten down to nothing: no chakra to mould (docs/ABURAME.md, 2.5)
        }
        if (com.noirm.run.RunRules.blocksSeals(caster, id, def)) {
            return Result.NO_SEALS; // a world without hand seals (docs/WAVE_UNIQUE_RUNS.md)
        }
        if (def.isAburame() && !com.noirm.aburame.Colony.canCast(caster, def)) {
            return Result.NEEDS_COLONY; // insect techniques need a colony, a hive rank and the insects to send
        }
        if (def.nature().isPresent() && affinity(caster, id, def) <= 0) {
            return Result.NO_NATURE;
        }
        if (def.requires().isPresent()) {
            JutsuDefinition.Requirement requirement = def.requires().get();
            if ("sharingan".equals(requirement.dojutsu()) && Sharingan.activeStage(caster) < requirement.stage()) {
                return Result.NEEDS_DOJUTSU;
            }
            if ("mangekyo".equals(requirement.dojutsu()) && !com.noirm.dojutsu.Mangekyo.canUseJutsu(caster, id)) {
                return Result.NEEDS_DOJUTSU;
            }
            if ("byakugan".equals(requirement.dojutsu()) && !Byakugan.isActive(caster)) {
                return Result.NEEDS_DOJUTSU;
            }
            if ("cloak".equals(requirement.dojutsu()) && !BijuSystem.hasBeastChakra(caster)) {
                return Result.NEEDS_CLOAK;
            }
            if ("gate".equals(requirement.dojutsu()) && ModeSystem.gateTier(caster) < requirement.stage()) {
                return Result.NEEDS_GATE;
            }
            if ("hound".equals(requirement.dojutsu()) && !com.noirm.hound.Hounds.houndReady(caster, requirement.stage())) {
                return Result.NEEDS_HOUND; // a hound technique: your hound, grown enough (stage 1 = puppy)
            }
        }
        if ("mode".equals(def.behavior()) && !ModeSystem.isActive(caster, id) && ModeSystem.tooHurtFor(caster, def)) {
            return Result.TOO_HURT; // a gate won't reopen while the body is worn out from the last one (EightGates)
        }
        if (com.noirm.workshop.Workshop.castBlocker(caster, id) != null) {
            return Result.TOO_DEMANDING; // a creation heavier than your Reserves, CTL and mastery can carry
        }
        if (caster instanceof Player && !HyugaTechniques.hasTarget(caster, def)) {
            return Result.NO_TARGET; // nobody for the palms: nothing is spent
        }
        return Result.OK;
    }

    /**
     * How well the caster channels this jutsu's nature: the clan's affinity, or the imitation
     * affinity for jutsu copied with the Sharingan from a nature they lack. 1 for jutsu with no nature.
     */
    public static float affinity(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        if (def.nature().isEmpty()) {
            return Clan.SECONDARY_AFFINITY;
        }
        Nature nature = def.nature().get();
        if (caster instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data == null) {
                return 0f;
            }
            float affinity = data.identity().affinity(nature);
            if (affinity <= 0 && data.jutsu().isCopied(id) && data.eyes().sharinganStage() > 0) {
                return Clan.IMITATION_AFFINITY;
            }
            return affinity * com.noirm.chakra.ChakraIdentity.strengthScale(caster, nature); // weak, normal, strong (wave 5)
        }
        return caster instanceof JutsuUser user ? user.jutsuAffinity(nature) * com.noirm.chakra.ChakraIdentity.strengthScale(caster, nature) : 0f;
    }

    /** Damage/size multiplier. */
    /**
     * How strong a jutsu comes out: nature affinity × <b>chakra</b> (reserves, +2% per point above
     * 10) × <b>mastery</b> (+15% per level) × states (locked in, nature surge, the cloak).
     * NPCs use their own strength in place of reserves.
     */
    public static float power(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        float power = 0.5f + 0.5f * affinity(caster, id, def);
        if (def.nature().isPresent() && usesWater(def.nature().get()) && nearWater(caster)) {
            power *= WATER_SOURCE_BONUS; // water jutsu are far stronger with water to draw from
        }
        boolean taijutsu = isTaijutsu(id) || def.chakraFree(); // body arts (the Hyūga's) follow the body, not chakra
        if (!(caster instanceof Player) && caster instanceof com.noirm.combat.CombatStats stats) {
            power *= chakraPower(taijutsu ? stats.combatTaijutsu() : stats.combatReserves());
            if (caster instanceof com.noirm.entity.SparringNinja ninja) {
                power *= masteryPower(ninja.jutsuMastery(id));
            }
        }
        if (caster instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                // Taijutsu techniques hit as hard as your body is trained, not your chakra.
                power *= chakraPower(taijutsu ? data.getTaijutsu() : data.getReserves());
                power *= masteryPower(data.jutsu().masteryLevel(id));
                if (!taijutsu) {
                    power *= com.noirm.training.Skills.jutsuPower(caster, com.noirm.traits.Perks.GENJUTSU_BEHAVIORS.contains(def.behavior()));
                }
                if (!com.noirm.workshop.JutsuDesign.isCreation(id)) {
                    power *= com.noirm.arts.ShapeTraining.canonPower(data, def); // a shape you've trained
                }
                AwakeningData awakening = data.awakening();
                if (awakening.isLockedIn()) {
                    power *= 1.3f;
                }
                if (awakening.natureSurge() && isClanNature(data, def)) {
                    power *= 1.5f;
                }
                int cloak = data.biju().cloakStage();
                power *= cloak == 2 ? 1.6f : cloak == 1 ? 1.2f : 1f;
                if (id.equals(com.noirm.biju.BijuSystem.BEAST_BALL)) {
                    power *= beastBallScale(data.biju().tails());
                }
            }
        } else if (id.equals(com.noirm.biju.BijuSystem.BEAST_BALL) && caster instanceof com.noirm.entity.SparringNinja ninja) {
            power *= beastBallScale(ninja.tails());
        }
        power *= com.noirm.chakra.Charging.power(caster); // chakra gathered just before
        power *= com.noirm.senjutsu.SageMode.jutsuPowerMultiplier(caster); // nature energy behind every jutsu
        power *= com.noirm.rinnegan.RinneHunger.strength(caster); // somebody else's chakra, past the brim
        power *= com.noirm.entity.ShadowClone.comboPower(caster, id); // a clone helping shape the Rasengan
        power *= com.noirm.traits.Perks.jutsuPowerMultiplier(caster, id, def); // clan blood, talents (genjutsu, medical, sealing)
        return power;
    }

    /** Chakra cost (per second for CHANNEL jutsu). */
    /** Water jutsu with a water source nearby (a river, the sea): +40%. */
    public static final float WATER_SOURCE_BONUS = 1.4f;

    private static boolean usesWater(com.noirm.clan.Nature nature) {
        return nature == com.noirm.clan.Nature.WATER || nature == com.noirm.clan.Nature.ICE
                || nature == com.noirm.clan.Nature.STORM || nature == com.noirm.clan.Nature.BOIL || nature == com.noirm.clan.Nature.WOOD;
    }

    /** At least 8 water source blocks within 5 blocks. */
    public static boolean nearWater(LivingEntity entity) {
        int found = 0;
        net.minecraft.core.BlockPos center = entity.blockPosition();
        for (net.minecraft.core.BlockPos pos : net.minecraft.core.BlockPos.betweenClosed(center.offset(-5, -3, -5), center.offset(5, 2, 5))) {
            net.minecraft.world.level.material.FluidState fluid = entity.level().getFluidState(pos);
            if (fluid.is(net.minecraft.world.level.material.Fluids.WATER) && fluid.isSource() && ++found >= 8) {
                return true;
            }
        }
        return false;
    }

    /** Jutsu in {@code jutsu/taijutsu/} (the Gates, Lotus…): their power follows the taijutsu stat. */
    public static boolean isTaijutsu(ResourceLocation id) {
        return id.getPath().startsWith("taijutsu/");
    }

    /** +15% power per mastery level up to ★5... */
    public static final float MASTERY_POWER = 0.15f;
    /** ...and +10% per level past it (levels 6–10: only jutsu with {@code max_mastery} above 5). Lv 10 = +125%. */
    public static final float HIGH_MASTERY_POWER = 0.10f;
    /** Cost and cooldown: −8% per level up to ★5 (−40%)... */
    public static final float MASTERY_SAVING = 0.08f;
    /** ...and −4% per level past it: Lv 10 = −60%. */
    public static final float HIGH_MASTERY_SAVING = 0.04f;

    /** The power multiplier at a mastery level: 1.75 at ★5 (as before), 2.25 at Lv 10. */
    public static float masteryPower(int level) {
        int low = Math.min(level, JutsuBook.DEFAULT_MAX_MASTERY);
        int high = Math.max(0, level - JutsuBook.DEFAULT_MAX_MASTERY);
        return 1f + MASTERY_POWER * Math.max(0, low) + HIGH_MASTERY_POWER * high;
    }

    /** The cost and cooldown multiplier at a mastery level: 0.6 at ★5 (as before), 0.4 at Lv 10. */
    public static float masterySaving(int level) {
        int low = Math.min(level, JutsuBook.DEFAULT_MAX_MASTERY);
        int high = Math.max(0, level - JutsuBook.DEFAULT_MAX_MASTERY);
        return Math.max(0.1f, 1f - MASTERY_SAVING * Math.max(0, low) - HIGH_MASTERY_SAVING * high);
    }
    /** Extra chakra poured in while charging, as a fraction of the cost, spread over the full charge. */
    public static final float CHARGE_EXTRA_COST = 0.75f;

    /**
     * The Tailed Beast Bomb is the beast's own chakra, not yours: a jinchūriki's is multiplied by
     * the beast's strength (a beast casting it already has that strength).
     */
    public static float beastBallScale(int tails) {
        return tails <= 0 ? 1f : com.noirm.entity.TailedBeast.statFor(tails) / ShinobiData.DEFAULT_STAT;
    }

    /** The chakra behind a jutsu: proportional to reserves (1× at 10, 3× at 30, 10× at 100). */
    public static float chakraPower(float reserves) {
        return Math.max(0.6f, com.noirm.combat.Perception.statPower(reserves));
    }

    public static float cost(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        if (def.chakraFree()) {
            return 0f; // a body art (the Hyūga's Gentle Fist techniques): no chakra at all (docs/WAVE_HYUGA.md)
        }
        if (com.noirm.dojutsu.MangekyoAbility.KAMUI_PHASE.equals(id) && com.noirm.dojutsu.kamui.Kamui.isKamuiPhased(caster)) {
            return 0f; // turning solid again is free: only going intangible costs (docs/WAVE_EYES.md)
        }
        float gaze = Sharingan.GENJUTSU.equals(id) && com.noirm.dojutsu.TomoeTree.has(caster, com.noirm.dojutsu.EyeSkill.DEEP_GAZE)
                ? com.noirm.dojutsu.TomoeTree.GENJUTSU_COST : 1f;
        gaze *= com.noirm.dojutsu.EyeFight.twinCost(caster, id) * com.noirm.rinnegan.RinneRods.cost(caster);
        float cost = gaze * def.chakraCost() * (1.5f - 0.5f * affinity(caster, id, def)) * com.noirm.training.Supplementary.costMultiplier(caster);
        if (caster instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                cost *= masterySaving(data.jutsu().masteryLevel(id));
                if (data.jutsu().isCopied(id) && com.noirm.dojutsu.TomoeTree.has(player, com.noirm.dojutsu.EyeSkill.STEADY_HANDS)) {
                    cost *= com.noirm.dojutsu.TomoeTree.COPIED_COST;
                }
                if (com.noirm.dojutsu.Mangekyo.isMangekyoJutsu(id) && com.noirm.dojutsu.TomoeTree.has(player, com.noirm.dojutsu.EyeSkill.DRY_EYES)) {
                    cost *= com.noirm.dojutsu.TomoeTree.DRY_COST;
                }
                if (!com.noirm.workshop.JutsuDesign.isCreation(id)) {
                    cost *= com.noirm.arts.ShapeTraining.canonCost(data, def); // a shape you've trained
                }
                if (data.identity().has(ClanTrait.CHAKRA_FLOW)) {
                    cost *= 0.85f;
                }
                cost *= com.noirm.master.MasterPerks.costMultiplier(data); // Chakra Efficiency (a master's lesson)
                cost *= com.noirm.traits.Perks.jutsuCostMultiplier(player, id); // clan blood, talents (sealing for the Uzumaki)
                if (data.awakening().natureSurge() && isClanNature(data, def)) {
                    cost = 0f;
                }
            }
        }
        if ("hiraishin".equals(def.behavior())) {
            cost *= com.noirm.hiraishin.HiraishinJump.costFactor(caster); // cheaper in the flow of a chain
        }
        if (caster instanceof Player) {
            cost *= com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.CHAKRA_COST); // config: difficulty.chakraCost
        }
        return Math.max(0f, cost);
    }

    public static int cooldown(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        if ("hiraishin".equals(def.behavior())) {
            return com.noirm.hiraishin.HiraishinJump.cooldownTicks(caster, def); // −15% per ★, the chain's reset
        }
        int mastery = caster instanceof Player player
                ? ShinobiCapability.get(player).map(d -> d.jutsu().masteryLevel(id)).orElse(0) : 0;
        float rest = com.noirm.dojutsu.Mangekyo.isMangekyoJutsu(id) && com.noirm.dojutsu.TomoeTree.has(caster, com.noirm.dojutsu.EyeSkill.SECOND_LIGHT)
                ? com.noirm.dojutsu.TomoeTree.SECOND_LIGHT : 1f;
        return Math.round(def.cooldown() * masterySaving(mastery) * rest);
    }

    private static boolean isClanNature(ShinobiData data, JutsuDefinition def) {
        return def.nature().map(n -> data.identity().affinity(n) >= Clan.SECONDARY_AFFINITY).orElse(false);
    }
}
