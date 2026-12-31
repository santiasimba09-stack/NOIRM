package com.noirm.jutsu;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.clan.Nature;

import java.util.Optional;

/**
 * A jutsu, loaded from {@code data/<ns>/jutsu/<path>.json}. What it actually does comes from its
 * {@code behavior} (Java, see {@link JutsuBehaviors}); everything tunable lives here.
 *
 * @param nature     the chakra nature needed (none = anyone can use it)
 * @param chakraCost for CHANNEL jutsu, per second
 * @param cooldown   ticks before it can be used again
 * @param minCharge  CHARGE: ticks of charging needed before it can be released
 * @param maxCharge  CHARGE: ticks to reach full power
 * @param maxDuration CHANNEL: longest it can be held, in ticks
 * @param requires   a dōjutsu requirement, e.g. the Sharingan at 2 tomoe
 * @param starter    given to everyone with its nature (or to everyone, if it has no nature)
 * @param rank       E–S, for display
 * @param unlock     learned automatically once another jutsu reaches a mastery level
 * @param quick      a reflex jutsu (Substitution, Body Flicker): it fires at once, skipping its hand seals
 * @param extra      {@code chakra_free} and {@code max_mastery} (wave "Hyūga"), see {@link Extra}
 */
public record JutsuDefinition(Optional<Nature> nature, CastType cast, String behavior, float chakraCost, int cooldown,
                              int minCharge, int maxCharge, int maxDuration, Optional<Requirement> requires,
                              boolean starter, String rank, Params params, Optional<Unlock> unlock, Optional<Mode> mode,
                              boolean quick, Optional<Hiden> hiden, Extra extra) {

    /** The sixteen-field form (a codec group holds at most sixteen): no extras. */
    public JutsuDefinition(Optional<Nature> nature, CastType cast, String behavior, float chakraCost, int cooldown,
                           int minCharge, int maxCharge, int maxDuration, Optional<Requirement> requires,
                           boolean starter, String rank, Params params, Optional<Unlock> unlock, Optional<Mode> mode,
                           boolean quick, Optional<Hiden> hiden) {
        this(nature, cast, behavior, chakraCost, cooldown, minCharge, maxCharge, maxDuration, requires, starter, rank, params,
                unlock, mode, quick, hiden, Extra.DEFAULT);
    }

    /** Lowest and highest {@code max_mastery} a jutsu can have; {@link JutsuBook#DEFAULT_MAX_MASTERY} when unset. */
    public static final int MIN_MAX_MASTERY = 1;

    /**
     * Wave "Hyūga" (docs/WAVE_HYUGA.md).
     *
     * @param chakraFree a body art (the Hyūga's Gentle Fist techniques): it costs <b>no chakra</b>, needs <b>no
     *                   Reserves</b> to unlock, its power follows the <b>Taijutsu</b> stat instead of Reserves, and the
     *                   clan's {@code jutsu_power} perk (weak ninjutsu) doesn't apply to it
     * @param maxMastery its mastery ceiling (default {@link JutsuBook#DEFAULT_MAX_MASTERY}, at most
     *                   {@link JutsuBook#ABSOLUTE_MAX_MASTERY}); levels past 5 need far more casts
     */
    public record Extra(boolean chakraFree, int maxMastery) {
        public static final Extra DEFAULT = new Extra(false, JutsuBook.DEFAULT_MAX_MASTERY);
        public static final com.mojang.serialization.MapCodec<Extra> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.BOOL.optionalFieldOf("chakra_free", false).forGetter(Extra::chakraFree),
                Codec.intRange(MIN_MAX_MASTERY, JutsuBook.ABSOLUTE_MAX_MASTERY).optionalFieldOf("max_mastery", JutsuBook.DEFAULT_MAX_MASTERY)
                        .forGetter(Extra::maxMastery)
        ).apply(i, Extra::new));
    }

    public boolean chakraFree() {
        return extra.chakraFree();
    }

    public int maxMastery() {
        return extra.maxMastery();
    }

    private static final com.mojang.serialization.MapCodec<JutsuDefinition> BASE = RecordCodecBuilder.mapCodec(i -> i.group(
            Nature.CODEC.optionalFieldOf("nature").forGetter(JutsuDefinition::nature),
            CastType.CODEC.optionalFieldOf("cast", CastType.TAP).forGetter(JutsuDefinition::cast),
            Codec.STRING.fieldOf("behavior").forGetter(JutsuDefinition::behavior),
            Codec.floatRange(0, 1000).fieldOf("chakra_cost").forGetter(JutsuDefinition::chakraCost),
            Codec.intRange(0, 72000).optionalFieldOf("cooldown", 40).forGetter(JutsuDefinition::cooldown),
            Codec.intRange(0, 400).optionalFieldOf("min_charge", 0).forGetter(JutsuDefinition::minCharge),
            Codec.intRange(1, 400).optionalFieldOf("max_charge", 20).forGetter(JutsuDefinition::maxCharge),
            Codec.intRange(1, 2400).optionalFieldOf("max_duration", 60).forGetter(JutsuDefinition::maxDuration),
            Requirement.CODEC.optionalFieldOf("requires").forGetter(JutsuDefinition::requires),
            Codec.BOOL.optionalFieldOf("starter", false).forGetter(JutsuDefinition::starter),
            Codec.STRING.optionalFieldOf("rank", "C").forGetter(JutsuDefinition::rank),
            Params.CODEC.optionalFieldOf("params", Params.DEFAULT).forGetter(JutsuDefinition::params),
            Unlock.CODEC.optionalFieldOf("unlock").forGetter(JutsuDefinition::unlock),
            Mode.CODEC.optionalFieldOf("mode").forGetter(JutsuDefinition::mode),
            Codec.BOOL.optionalFieldOf("quick", false).forGetter(JutsuDefinition::quick),
            Hiden.CODEC.optionalFieldOf("hiden").forGetter(JutsuDefinition::hiden)
    ).apply(i, JutsuDefinition::new));

    public static final Codec<JutsuDefinition> CODEC = Codec.mapPair(BASE, Extra.MAP_CODEC)
            .xmap(pair -> pair.getFirst().withExtra(pair.getSecond()), def -> com.mojang.datafixers.util.Pair.of(def, def.extra()))
            .codec();

    public JutsuDefinition withExtra(Extra newExtra) {
        return new JutsuDefinition(nature, cast, behavior, chakraCost, cooldown, minCharge, maxCharge, maxDuration, requires,
                starter, rank, params, unlock, mode, quick, hiden, newExtra);
    }

    /** Whether this is an Aburame insect technique: no hand seals, castable while bound, never copied. */
    public boolean isAburame() {
        return hiden.isPresent() && "aburame".equals(hiden.get().clan());
    }

    /**
     * A clan secret technique that works its own way ({@code "hiden": {...}}). For the Aburame
     * (docs/ABURAME.md, 2.4): it has <b>no hand seals</b> (it fires the tick you press), it can be
     * cast while bound or stunned, a Sharingan can't copy it, and it costs <b>insects</b>.
     *
     * @param clan    whose art it is ({@code "aburame"})
     * @param rank    the hive rank it needs (1 Nestling … 6 Living Hive)
     * @param insects insects it commits (they leave as a swarm and come back unless killed)
     * @param share   or this share of the body colony, if that's more (Parasitic Swarm: 10%)
     * @param species which species it sends ({@code kikaichu}, {@code kidaichu}, {@code rinkaichu}…)
     * @param mode    the swarm's shape ({@code cling}, {@code sphere}, {@code wall}…)
     * @param drain   drain multiplier while it clings
     */
    public record Hiden(String clan, int rank, int insects, float share, String species, String mode, float drain) {
        public static final Codec<Hiden> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("clan", "aburame").forGetter(Hiden::clan),
                Codec.intRange(1, 6).optionalFieldOf("rank", 1).forGetter(Hiden::rank),
                Codec.intRange(0, 1_000_000).optionalFieldOf("insects", 0).forGetter(Hiden::insects),
                Codec.floatRange(0, 1).optionalFieldOf("share", 0f).forGetter(Hiden::share),
                Codec.STRING.optionalFieldOf("species", "kikaichu").forGetter(Hiden::species),
                Codec.STRING.optionalFieldOf("mode", "cling").forGetter(Hiden::mode),
                Codec.FLOAT.optionalFieldOf("drain", 1f).forGetter(Hiden::drain)
        ).apply(i, Hiden::new));
    }

    /**
     * A state you switch on (behavior {@code "mode"}), like Lightning Armor: it lasts until you
     * switch it off or run out of chakra, draining {@code drain} chakra per second.
     *
     * @param speed       extra movement speed (+0.6 = 60% faster)
     * @param perception  perception multiplier (opponents' wind-ups look slower)
     * @param damage      taijutsu damage multiplier
     * @param defense     damage taken multiplier (0.75 = 25% less)
     * @param actionSpeed how fast your own moves play (1.35 = 35% faster wind-ups and recoveries)
     * @param drain       chakra per second while it's on
     * @param healthDrain health per second while it's on (the Eight Gates burn the body, not chakra)
     * @param endHealth   the mode ends (and can't start) at or below this fraction of max health
     * @param gate        which tier of the Eight Gates this is (0 = not a gate); jutsu can require one
     * @param aura        the aura's colours, {@code ["#core", "#mid", "#edge", "#accent"]}; empty = the nature's
     * @param crash       the body's bill when the mode ends, like {@code "weakness:1,slowness:0"} (vanilla effect ids
     *                    and levels, 0 = level I), for {@code crashTicks} (the Akimichi pills, clan revision)
     * @param crashTicks  how long the crash lasts
     * @param crashHealth share of max health the crash takes at once (0–0.9; never below one heart)
     * @param moment      the power moment it plays when switched on ({@code impact/PowerMoments.Form} id; "" = none, gates always)
     */
    public record Mode(float speed, float perception, float damage, float defense, float actionSpeed, float drain,
                       float healthDrain, float endHealth, int gate, java.util.List<String> aura, String crash, int crashTicks,
                       float crashHealth, String group, String moment) {
        /** A mode with no effects (for a {@code "mode"} jutsu without a {@code mode} block). */
        public static final Mode NONE = new Mode(0, 1, 1, 1, 1, 1, 0, 0, 0, java.util.List.of(), "", 0, 0f, "", "");

        public static final Codec<Mode> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("speed", 0f).forGetter(Mode::speed),
                Codec.FLOAT.optionalFieldOf("perception", 1f).forGetter(Mode::perception),
                Codec.FLOAT.optionalFieldOf("damage", 1f).forGetter(Mode::damage),
                Codec.FLOAT.optionalFieldOf("defense", 1f).forGetter(Mode::defense),
                Codec.FLOAT.optionalFieldOf("action_speed", 1f).forGetter(Mode::actionSpeed),
                Codec.FLOAT.optionalFieldOf("drain", 1f).forGetter(Mode::drain),
                Codec.FLOAT.optionalFieldOf("health_drain", 0f).forGetter(Mode::healthDrain),
                Codec.floatRange(0, 1).optionalFieldOf("end_health", 0f).forGetter(Mode::endHealth),
                Codec.intRange(0, 8).optionalFieldOf("gate", 0).forGetter(Mode::gate),
                Codec.STRING.listOf().optionalFieldOf("aura", java.util.List.of()).forGetter(Mode::aura),
                Codec.STRING.optionalFieldOf("crash", "").forGetter(Mode::crash),
                Codec.intRange(0, 72000).optionalFieldOf("crash_ticks", 0).forGetter(Mode::crashTicks),
                Codec.floatRange(0, 0.9f).optionalFieldOf("crash_health", 0f).forGetter(Mode::crashHealth),
                Codec.STRING.optionalFieldOf("group", "").forGetter(Mode::group),
                // The power moment it plays when switched on (impact/PowerMoments.Form, e.g. "jugo", "kama"); gates always do.
                Codec.STRING.optionalFieldOf("moment", "").forGetter(Mode::moment)
        ).apply(i, Mode::new));

        /** The aura's palette, or null to use the nature's. */
        public com.noirm.vfx.Vfx.Palette auraPalette() {
            if (aura.isEmpty()) {
                return null;
            }
            int[] c = new int[4];
            for (int k = 0; k < 4; k++) {
                String hex = aura.get(Math.min(k, aura.size() - 1));
                try {
                    c[k] = Integer.parseInt(hex.startsWith("#") ? hex.substring(1) : hex, 16);
                } catch (NumberFormatException e) {
                    c[k] = 0xFFFFFF;
                }
            }
            return new com.noirm.vfx.Vfx.Palette(c[0], c[1], c[2], c[3]);
        }
    }

    /**
     * How a jutsu is learned without a clan: {@code {"after": "noirm:katon/great_fireball",
     * "mastery": 2}} (when that jutsu reaches ★2), or {@code {"stat": "reserves", "value": 20}}
     * (when a trained stat gets there, e.g. chakra control for the Rasengan).
     */
    public record Unlock(Optional<net.minecraft.resources.ResourceLocation> afterJutsu, int mastery, Optional<String> stat, float value) {
        public static final Codec<Unlock> CODEC = RecordCodecBuilder.create(i -> i.group(
                net.minecraft.resources.ResourceLocation.CODEC.optionalFieldOf("after").forGetter(Unlock::afterJutsu),
                Codec.intRange(1, JutsuBook.ABSOLUTE_MAX_MASTERY).optionalFieldOf("mastery", 2).forGetter(Unlock::mastery),
                Codec.STRING.optionalFieldOf("stat").forGetter(Unlock::stat),
                Codec.FLOAT.optionalFieldOf("value", 0f).forGetter(Unlock::value)
        ).apply(i, Unlock::new));

        /** The jutsu whose mastery unlocks this one, or null. */
        public net.minecraft.resources.ResourceLocation after() {
            return afterJutsu.orElse(null);
        }
    }

    /**
     * A state needed to cast: a dōjutsu, e.g. {@code {"dojutsu": "sharingan", "stage": 2}} (must be
     * active), the beast's {@code "cloak"}, or an open {@code "gate"} of at least that tier.
     */
    public record Requirement(String dojutsu, int stage) {
        public static final Codec<Requirement> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("dojutsu").forGetter(Requirement::dojutsu),
                Codec.intRange(1, 10).optionalFieldOf("stage", 1).forGetter(Requirement::stage)
        ).apply(i, Requirement::new));
    }

    /**
     * Numbers the behaviors read. Each behavior uses the ones that make sense for it.
     *
     * @param count       how many projectiles/beams/strikes
     * @param spread      fan angle in degrees for several projectiles or beams
     * @param block       a block id whose look the jutsu takes (wood, ice, iron sand…)
     * @param effect      effects on whoever is hit (or on the caster, for buffs): {@code "slowness:1,weakness:0"}
     * @param effectTicks how long those effects last
     * @param homing      how hard projectiles steer toward their target each tick (0 = straight)
     * @param look        how a projectile is drawn: {@code fireball}, {@code bullet}, {@code dragon},
     *                    {@code oil} (also leaves burning oil for {@code duration} ticks), {@code needle};
     *                    empty = its nature's orb
     */
    public record Params(float damage, float chargeDamage, float speed, float radius, float range, float knockback,
                         float posture, int duration, int stun, int fireSeconds,
                         int count, float spread, String block, String effect, int effectTicks, float homing, String look) {
        public static final Params DEFAULT = new Params(0, 0, 1, 1, 6, 0.5f, 0, 20, 0, 0, 1, 0, "", "", 60, 0, "");
        /** The first sixteen fields (a codec group holds at most sixteen); {@code look} is paired on below. */
        private static final com.mojang.serialization.MapCodec<Params> BASE = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.FLOAT.optionalFieldOf("damage", 0f).forGetter(Params::damage),
                Codec.FLOAT.optionalFieldOf("charge_damage", 0f).forGetter(Params::chargeDamage),
                Codec.FLOAT.optionalFieldOf("speed", 1f).forGetter(Params::speed),
                Codec.FLOAT.optionalFieldOf("radius", 1f).forGetter(Params::radius),
                Codec.FLOAT.optionalFieldOf("range", 6f).forGetter(Params::range),
                Codec.FLOAT.optionalFieldOf("knockback", 0.5f).forGetter(Params::knockback),
                Codec.FLOAT.optionalFieldOf("posture", 0f).forGetter(Params::posture),
                Codec.INT.optionalFieldOf("duration", 20).forGetter(Params::duration),
                Codec.INT.optionalFieldOf("stun", 0).forGetter(Params::stun),
                Codec.INT.optionalFieldOf("fire_seconds", 0).forGetter(Params::fireSeconds),
                Codec.intRange(1, 32).optionalFieldOf("count", 1).forGetter(Params::count),
                Codec.FLOAT.optionalFieldOf("spread", 0f).forGetter(Params::spread),
                Codec.STRING.optionalFieldOf("block", "").forGetter(Params::block),
                Codec.STRING.optionalFieldOf("effect", "").forGetter(Params::effect),
                Codec.INT.optionalFieldOf("effect_ticks", 60).forGetter(Params::effectTicks),
                Codec.FLOAT.optionalFieldOf("homing", 0f).forGetter(Params::homing)
        ).apply(i, (d, cd, sp, ra, rn, kb, po, du, st, fs, co, spr, bl, ef, et, ho) ->
                new Params(d, cd, sp, ra, rn, kb, po, du, st, fs, co, spr, bl, ef, et, ho, "")));

        public static final Codec<Params> CODEC = Codec.mapPair(BASE, Codec.STRING.optionalFieldOf("look", ""))
                .xmap(pair -> pair.getFirst().withLook(pair.getSecond()), params -> com.mojang.datafixers.util.Pair.of(params, params.look()))
                .codec();

        /** With {@code g} times the chakra in it: that much bigger, and it reaches farther, hits harder and lasts longer. */
        public Params grown(float g) {
            return new Params(damage * (1 + (g - 1) * 0.6f), chargeDamage * (1 + (g - 1) * 0.6f), speed, radius * g, range * (1 + (g - 1) * 0.5f), knockback * (1 + (g - 1) * 0.5f),
                    posture * g, Math.round(duration * (1 + (g - 1) * 0.35f)), stun, fireSeconds, count, spread, block, effect, effectTicks, homing, look);
        }

        public Params withLook(String newLook) {
            return new Params(damage, chargeDamage, speed, radius, range, knockback, posture, duration, stun, fireSeconds,
                    count, spread, block, effect, effectTicks, homing, newLook);
        }
    }
}
