package com.noirm.traits;

import java.util.Locale;

/**
 * One thing a clan's blood or a personal talent changes. Clans ({@code data/noirm/clans/*.json},
 * {@code "perks"}), perk packages for generated clans ({@code data/noirm/clan_perks/}) and talents
 * ({@code data/noirm/traits/}) all name these by key with an amount; a player's amounts are summed
 * ({@link Perks}).
 *
 * <p>Kinds: {@link Kind#FLAT} adds the amount (points, blocks, HP per second); {@link Kind#PERCENT}
 * is a fraction added to 100% ({@code 0.35} = +35%, {@code -0.2} = −20%); {@link Kind#CHANCE} is a
 * chance 0–1; {@link Kind#FLAG} is on when above 0. Where each one is used is noted on it.
 */
public enum Perk {
    /** Max chakra, flat (TrainingSystem.applyReserves). */
    MAX_CHAKRA(Kind.FLAT, false),
    /**
     * The whole chakra pool, ×(1 + amount) (TrainingSystem.applyReserves): 99 = a hundred times a normal shinobi's.
     * Chakra regeneration grows with it, so every pool refills in the same time (ShinobiData.chakraRegenMultiplier).
     */
    CHAKRA_POOL(Kind.TIMES, false),
    /** With a tailed beast sealed inside, the pool grows by this much more (×(1 + pool + this)). */
    JINCHURIKI_POOL(Kind.TIMES_MORE, false),
    /** Chakra regeneration (ShinobiData.chakraRegenMultiplier). */
    CHAKRA_REGEN(Kind.PERCENT, false),
    /** Max stamina, flat (PerkEvents). */
    MAX_STAMINA(Kind.FLAT, false),
    /** Stamina regeneration (ShinobiData.staminaRegenMultiplier). */
    STAMINA_REGEN(Kind.PERCENT, false),
    /** Max health, flat (PerkEvents: an attribute modifier). */
    MAX_HEALTH(Kind.FLAT, false),
    /** Health regained every second while not starving, on top of vanilla's (PerkEvents). */
    HEALTH_REGEN(Kind.FLAT, false),
    /** Max posture, flat (PowerEvents). */
    POSTURE(Kind.FLAT, false),
    /** Perception (Perception.ocularMultiplier). */
    PERCEPTION(Kind.PERCENT, false),
    /** Senses chakra within this many blocks: a radar while crouching (client SensorRadar). */
    SENSOR(Kind.FLAT, false),
    /** Chakra cost of every jutsu (JutsuCaster.cost). */
    JUTSU_COST(Kind.PERCENT, true),
    /** Power of every jutsu (JutsuCaster.power). */
    JUTSU_POWER(Kind.PERCENT, false),
    /** Power of genjutsu (genjutsu, mirage, tree bind, Tsukuyomi). */
    GENJUTSU_POWER(Kind.PERCENT, false),
    /** Power of medical ninjutsu ({@code jutsu/medical/}, heals). */
    MEDICAL_POWER(Kind.PERCENT, false),
    /** Sealing jutsu power, sealing a beast into someone (bond), capturing hurt beasts (Perks.isSealing). */
    SEALING_POWER(Kind.PERCENT, false),
    /** Chakra cost of sealing jutsu. */
    SEALING_COST(Kind.PERCENT, true),
    /** Jutsu mastery XP per cast (JutsuCaster.afterCast). */
    MASTERY(Kind.PERCENT, false),
    /** XP for every trained stat (TrainingSystem.grant, Supplementary.grant). */
    STAT_XP(Kind.PERCENT, false),
    XP_TAIJUTSU(Kind.PERCENT, false),
    XP_SPEED(Kind.PERCENT, false),
    XP_VITALITY(Kind.PERCENT, false),
    XP_RESERVES(Kind.PERCENT, false),
    XP_DURABILITY(Kind.PERCENT, false),
    XP_CONTROL(Kind.PERCENT, false),
    XP_WILLPOWER(Kind.PERCENT, false),
    /** Starting stats, added once when the character is made (CharacterCreator.finalStats, ClanSystem.assign). */
    START_SPEED(Kind.FLAT, false),
    START_TAIJUTSU(Kind.FLAT, false),
    START_RESERVES(Kind.FLAT, false),
    START_CONTROL(Kind.FLAT, false),
    START_WILLPOWER(Kind.FLAT, false),
    START_VITALITY(Kind.FLAT, false),
    START_DURABILITY(Kind.FLAT, false),
    /** Melee damage dealt (PerkEvents). */
    MELEE_DAMAGE(Kind.PERCENT, false),
    /** Every kind of damage taken (PerkEvents). */
    DAMAGE_TAKEN(Kind.PERCENT, true),
    /** Less damage from poison, wither, burning and bleeding (PerkEvents). */
    DOT_RESIST(Kind.PERCENT, false),
    /** More damage from fire (insect hosts). */
    FIRE_WEAKNESS(Kind.PERCENT, true),
    /** Poison and wither don't take hold (PerkEvents). */
    POISON_IMMUNITY(Kind.FLAG, false),
    /** In or near water or rain, a physical hit can wash through a liquid body (PerkEvents). */
    WATER_DODGE(Kind.CHANCE, false),
    /** Anywhere, a physical hit can pass through a smoke body (PerkEvents). */
    PHASE_DODGE(Kind.CHANCE, false),
    /** Each melee hit on a chakra user drains this much of their chakra; you get half (PerkEvents). */
    CHAKRA_LEECH(Kind.FLAT, false),
    /** Less chance to be caught in a genjutsu (SpiritTechniques.genjutsuChance). */
    GENJUTSU_RESIST(Kind.PERCENT, false),
    /** Mangekyō strain gained (Mangekyo.addStrain). */
    STRAIN(Kind.PERCENT, true),
    /** Toxicity a pill adds (PillEffects.take). */
    PILL_TOXICITY(Kind.PERCENT, true),
    /** Strength of pills (PillEffects.take). */
    PILL_POWER(Kind.PERCENT, false),
    /** Strength of foods (PillEffects.eat). */
    FOOD_POWER(Kind.PERCENT, false),
    /** Pharmacology XP (Pharmacology.grant). */
    PHARMACOLOGY_XP(Kind.PERCENT, false),
    /** Bond gained with a sealed tailed beast (BeastBond.changeBond). */
    BEAST_BOND(Kind.PERCENT, false),
    /** Gentle Fist: chakra drained and points closed per hit (Byakugan.gentleFist). */
    GENTLE_FIST(Kind.PERCENT, false),
    /** A longer parry window (+0.5 = 50% longer). Read in {@code CombatSystem.parryWindow}. Wave "Hyūga". */
    PARRY_WINDOW(Kind.PERCENT, false),
    /** A sturdier guard: less damage and posture get through a guard (+0.3 = 30% less). Read in {@code CombatSystem}. */
    GUARD(Kind.PERCENT, false),
    /** Affinity added to a combined nature when it's unlocked (NatureSystem.grant). */
    COMBO_AFFINITY(Kind.FLAT, false),
    /** Resolve built in fights (AwakeningSystem.addResolve). */
    RESOLVE(Kind.PERCENT, false),
    /** Respect crew mates give you (AllyMind.respect). */
    CREW_RESPECT(Kind.PERCENT, false),
    /** Born with a ninja hound at your side (PerkEvents). */
    HOUND(Kind.FLAG, false),
    /** The body is a hive: an Aburame insect colony (aburame.ColonyEvents, docs/ABURAME.md). */
    COLONY(Kind.FLAG, false),
    /** Slow below 30 in a stat (−25% XP), fast from 30 on (+60%) (TrainingSystem.grant). */
    LATE_BLOOMER(Kind.FLAG, false),
    /**
     * Raw, hard-to-control chakra: at chakra control (CTL) {@code Perks.ROUGH_FULL_BELOW} and under,
     * jutsu cost this much more and genjutsu lose twice this much power; the penalty fades to nothing
     * by CTL {@code Perks.ROUGH_GONE_AT} (Perks.roughControl).
     */
    ROUGH_CONTROL(Kind.PERCENT, true),
    /** A chakra so loud it draws attention: wild ninjas find you this much more often, mobs and beasts notice you from further away. */
    CHAKRA_BEACON(Kind.PERCENT, true),
    /** The Eight Gates: health they burn and the health line they slam shut at, ×(1 − amount) (ModeSystem). */
    GATE_MASTERY(Kind.PERCENT, false),
    /** Meditation progress on a nature drill (NatureDrills.study): the Senju's "thousand skills". */
    NATURE_XP(Kind.PERCENT, false),
    /** Sharingan growth XP (Sharingan.addXp): the Uchiha's eyes grow faster. */
    SHARINGAN_XP(Kind.PERCENT, false),
    // ---- clan revision (docs/CLANS.md "Clan revision"): canon weaknesses and risks, all read in PerkEvents
    /** More damage from lightning, and a lightning hit breaks a liquid body for a while (the Hōzuki: hydrification fails). */
    LIGHTNING_WEAKNESS(Kind.PERCENT, true),
    /** More damage from wind, and a wind hit scatters a smoke body for a while (the Iburi). */
    WIND_WEAKNESS(Kind.PERCENT, true),
    /** Out of the sky's sight (caves, underground) the body heals this much HP per second (the Iburi live underground). */
    DARK_HOME(Kind.FLAT, false),
    /** Chance each minute of an illness flare: weak, slow and hungry for a while (the Kaguya; Kimimaro's illness). */
    ILLNESS(Kind.CHANCE, true),
    /** Badly hurt, the body may soak up nature energy on its own: a surge of strength it doesn't control (Jūgo's kin). */
    NATURE_SURGE(Kind.CHANCE, false),
    /**
     * Nature energy soaked up every second without meditating, always (Jūgo's kin, Meditation.absorb): outdoors ×1 to ×2
     * with the nature around, indoors or underground ×0.3. These bodies hold it without turning to stone (Sage.tick); a body
     * full to the brim breaks out in a rage instead (Meditation.overflow), unless it is meditating or in Sage Mode.
     */
    NATURE_ABSORB(Kind.FLAT, false),
    /** Badly hurt, a second self may take over: illusions burst onto everyone near, the user reels (the Kurama). */
    SECOND_SELF(Kind.CHANCE, false),
    /** The Caged Bird seal of the Hyūga branch house: the eyes are shielded (no blindness or darkness takes hold). */
    CAGED_BIRD(Kind.FLAG, false),

    // Genetics (docs/WAVE_GENETICS.md G1): talents and births that change how a body takes foreign blood.
    /** DNA implant rejection chance, ×(1 + amount) (Genome.rejectionChance): −0.9 = Shin's body that rejects nothing. */
    GENE_REJECTION(Kind.PERCENT, true),
    /** How fast an implant's expression grows, ×(1 + amount) (Genome.tick). */
    GENE_EXPRESSION(Kind.PERCENT, false),
    /** Genetic load the body takes before it glitches, flat (Genome.threshold). */
    GENE_LOAD(Kind.FLAT, false),
    /** Load glitch chance, ×(1 + amount) (Genome.checkLoad). */
    GENE_GLITCH(Kind.PERCENT, true),
    /** Hashirama cell survival chance, added (HashiramaCells.survivalChance). */
    CELL_SURVIVAL(Kind.CHANCE, false),
    /** How fast Hashirama cells take over, ×(1 + amount) (HashiramaCells.perMinute). */
    CELL_TAKEOVER(Kind.PERCENT, true),
    /** Added to the chance a crisis wakes the dormant kekkei genkai (Bloodlines.onCrisis). */
    DORMANT_WAKE(Kind.CHANCE, false),
    /**
     * Weaves no hand seals: every jutsu fires as if sealless (JutsuCaster), and in a no-hand-seals world this caster
     * still casts them (RunRules.blocksSeals, docs/WAVE_UNIQUE_RUNS.md). The rare gift "Sealless" (weight 0 since
     * wave 3, by the owner's answer: kept for old saves).
     */
    SEALLESS(Kind.FLAG, false),
    // ---- rule gifts (docs/WAVE_UNIQUE_RUNS.md, wave 3); all read in com.noirm.gifts.GiftRules
    /** Fire Rod: a fire hit may be caught and thrown back at its caster; the rest lands harder. */
    ROD_FIRE(Kind.FLAG, false),
    /** Wind Rod (the same for wind). */
    ROD_WIND(Kind.FLAG, false),
    /** Lightning Rod (the same for lightning). */
    ROD_LIGHTNING(Kind.FLAG, false),
    /** Earth Rod (the same for earth). */
    ROD_EARTH(Kind.FLAG, false),
    /** Water Rod (the same for water). */
    ROD_WATER(Kind.FLAG, false),
    /** Beast Tongue: sneak-use an animal to hear what it says (its health, the nearest danger). */
    BEAST_TONGUE(Kind.FLAG, false),
    /** Night-born: stronger at night (damage, chakra regen), weaker by day. */
    NIGHT_BORN(Kind.FLAG, false),
    /** Sun-born: stronger by day, weaker at night. */
    SUN_BORN(Kind.FLAG, false),
    /** Photographic Memory: watching the same ordinary jutsu cast 3 times teaches it. */
    PHOTOGRAPHIC_MEMORY(Kind.FLAG, false),
    /** Blind: eye genjutsu (the Sharingan's, Tsukuyomi) can't catch you. */
    BLIND(Kind.FLAG, false),
    /** Afraid of Water: weak and slow while in water. */
    WATER_FEAR(Kind.FLAG, true),
    /** Can't Swim: you sink, and run out of air twice as fast underwater. */
    CANT_SWIM(Kind.FLAG, true),
    /** Hemophobia: a heavy physical hit may freeze you for a moment. */
    HEMOPHOBIA(Kind.FLAG, true);

    public enum Kind { FLAT, PERCENT, CHANCE, FLAG, TIMES, TIMES_MORE }

    private final Kind kind;
    private final boolean lowerIsBetter;
    private final String key;

    Perk(Kind kind, boolean lowerIsBetter) {
        this.kind = kind;
        this.lowerIsBetter = lowerIsBetter;
        this.key = name().toLowerCase(Locale.ROOT);
    }

    public Kind kind() {
        return kind;
    }

    /** The JSON key, e.g. {@code "max_chakra"}. */
    public String key() {
        return key;
    }

    public String translationKey() {
        return "perk.noirm." + key;
    }

    /** Whether this amount helps (green) or hurts (red). */
    public boolean good(float amount) {
        return lowerIsBetter ? amount < 0 : amount > 0;
    }

    /** A perk by JSON key, or null. */
    public static Perk byKey(String key) {
        for (Perk perk : values()) {
            if (perk.key.equals(key)) {
                return perk;
            }
        }
        return null;
    }

    /** The amount as players read it: "+60", "+35%", "60%", "" (flags). */
    public String format(float amount) {
        return switch (kind) {
            case FLAT -> (amount >= 0 ? "+" : "") + trim(amount);
            case PERCENT -> (amount >= 0 ? "+" : "") + Math.round(amount * 100) + "%";
            case CHANCE -> Math.round(amount * 100) + "%";
            case FLAG -> "";
            case TIMES -> "×" + trim(1f + amount >= 10f ? Math.round(1f + amount) : Math.round((1f + amount) * 10f) / 10f);
            case TIMES_MORE -> "+×" + trim(Math.round(amount * 10f) / 10f);
        };
    }

    private static String trim(float amount) {
        return Math.abs(amount - Math.round(amount)) < 0.001f ? Integer.toString(Math.round(amount))
                : String.format(Locale.ROOT, "%.2f", amount).replaceAll("0+$", "");
    }
}
