package com.noirm.player;

import com.noirm.awakening.AwakeningData;
import com.noirm.biju.BijuData;
import com.noirm.clan.ClanIdentity;
import com.noirm.clan.ClanTrait;
import com.noirm.dojutsu.EyeData;
import com.noirm.jutsu.JutsuBook;
import com.noirm.training.TrainingData;
import com.noirm.training.TrainingSystem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/**
 * Everything NOIRM saves about a player: resources (chakra for jutsu, stamina for defensive
 * actions), trained stats (speed, taijutsu, vitality, reserves, plus control and willpower), and their powers: clan identity, jutsu, eyes,
 * awakening and tailed beast.
 *
 * <p>The server owns this data; the client only receives copies for the HUD. All values are
 * floats so regeneration can add fractions per tick (20 ticks = 1 second).
 */
public final class ShinobiData {
    public static final float DEFAULT_MAX_CHAKRA = 100f;
    public static final float DEFAULT_MAX_STAMINA = 100f;
    /** Chakra recovered per tick: 1 point per second. */
    public static final float CHAKRA_REGEN_PER_TICK = 0.05f;
    /** Stamina recovered per tick once recovery has started: 20 points per second. */
    public static final float STAMINA_REGEN_PER_TICK = 1f;
    /** After spending stamina, it waits this many ticks (1 second) before recovering. */
    public static final int STAMINA_REGEN_DELAY_TICKS = 20;
    /** Starting value of the combat stats. Clans and (later) training raise them. */
    public static final float DEFAULT_STAT = 10f;
    /**
     * Not a design cap: stats grow without limit (each point costs more XP). This only keeps
     * numbers sane; legends sit in the hundreds or thousands.
     */
    public static final float MAX_STAT = 10000f;

    /** Set on every save from v0.35.1 on: the save was checked for the downed-execution bug. */
    public static final String STATS_REPAIRED_TAG = "StatsRepaired";

    private float maxChakra = DEFAULT_MAX_CHAKRA;
    private float chakra = DEFAULT_MAX_CHAKRA;
    private float maxStamina = DEFAULT_MAX_STAMINA;
    private float stamina = DEFAULT_MAX_STAMINA;
    private int staminaRegenDelay;
    /** How fast you are: feeds perception (how slow opponents' attacks look to you). */
    private float speed = DEFAULT_STAT;
    /** Hand-to-hand skill: feeds perception and unarmed damage. */
    private float taijutsu = DEFAULT_STAT;
    /** The fighting style in use ({@code data/noirm/combat/styles/}); empty = the basic one. */
    private String combatStyle = "";
    /** Toughness: raises max health. */
    private float vitality = DEFAULT_STAT;
    /** Chakra reserves: raise max chakra and its regen. */
    private float reserves = DEFAULT_STAT;
    /** CTL, chakra control: cheaper jutsu and water walking ({@code training.Supplementary}). */
    private float control = DEFAULT_STAT;
    /** WIL, willpower: less Mangekyō strain, a steadier hold on a tailed beast. */
    private float willpower = DEFAULT_STAT;
    /** DUR, durability: negates a share of incoming damage ({@code training.Durability}). */
    private float durability = DEFAULT_STAT;
    /** True when the client's copy is out of date and needs a sync packet. */
    private boolean dirty = true;
    /** Same, for the powers (clan, jutsu, eyes, awakening, biju) — synced separately, less often. */
    private boolean powersDirty = true;

    private final ClanIdentity identity = new ClanIdentity();
    private final JutsuBook jutsu = new JutsuBook();
    private final EyeData eyes = new EyeData();
    private final AwakeningData awakening = new AwakeningData();
    private final BijuData biju = new BijuData();
    private final TrainingData training = new TrainingData();
    private final com.noirm.master.MasterProgress masters = new com.noirm.master.MasterProgress();
    /** Meditation and nature energy (senjutsu). */
    private final com.noirm.senjutsu.MeditationData senjutsu = new com.noirm.senjutsu.MeditationData();
    /** Character creation: your look, the creation screen and its clan rolls. */
    /** What is worn beside the armour ({@code wear}); sent by its own packet. */
    private final com.noirm.wear.WardrobeData wear = new com.noirm.wear.WardrobeData();
    private final com.noirm.creator.CreatorData creator = new com.noirm.creator.CreatorData();
    /** Hidden natures, the chakra paper and nature drills ({@code nature.NatureDrills}). */
    private final com.noirm.nature.NatureTraining natureTraining = new com.noirm.nature.NatureTraining();
    /** Solo transformations: chakra shapes, shape + nature fusions, the fusion trial ({@code arts.*}). */
    private final com.noirm.arts.ArtsData arts = new com.noirm.arts.ArtsData();
    /** Jutsu you made in the workshop or learned from a creation scroll ({@code workshop.*}). */
    private final com.noirm.workshop.CreationBook creations = new com.noirm.workshop.CreationBook();
    /** Foods and pills: pharmacology, toxicity, cooldowns and the effects running now ({@code pills.*}). */
    private final com.noirm.pills.PillData pills = new com.noirm.pills.PillData();
    /** Foreign blood: implanted clans, rejection, Hashirama cells (docs/WAVE_DNA.md). */
    private final com.noirm.dna.DnaData dna = new com.noirm.dna.DnaData();
    /** What people remember of you, the plan they gave you, how your last fights went ({@code talk.*}; the server's only). */
    private final com.noirm.talk.TalkData talk = new com.noirm.talk.TalkData();
    /** Your crew mates (ninjas who joined you), by UUID. */
    private final java.util.List<java.util.UUID> crew = new java.util.ArrayList<>();
    /** Personal talents (rolled per character) and perk bookkeeping (docs/TRAITS.md). */
    private final com.noirm.traits.TalentData talents = new com.noirm.traits.TalentData();

    public com.noirm.talk.TalkData talk() {
        return talk;
    }

    public com.noirm.traits.TalentData talents() {
        return talents;
    }

    /** Chakra identity: texture, quality, shade, nature strengths, ninjas met (docs/WAVE_UNIQUE_RUNS.md, wave 5). */
    private final com.noirm.chakra.ChakraIdentity chakraIdentity = new com.noirm.chakra.ChakraIdentity();

    public com.noirm.chakra.ChakraIdentity chakraIdentity() {
        return chakraIdentity;
    }

    /** Your ninja hound (docs/INUZUKA.md): kept with you, so it follows you anywhere. */
    private final com.noirm.hound.HoundData hound = new com.noirm.hound.HoundData();

    public com.noirm.hound.HoundData hound() {
        return hound;
    }

    /** Your summoning contracts and your toad partner (wave "Jiraiya", docs/WAVE_JIRAIYA.md). Server-only. */
    private final com.noirm.summon.SummonData summons = new com.noirm.summon.SummonData();

    public com.noirm.summon.SummonData summons() {
        return summons;
    }

    /** A Hōzuki's body water, spent by hydrification (v0.35.1). Synced (the HUD bar). */
    private final com.noirm.traits.BodyWaterData bodyWater = new com.noirm.traits.BodyWaterData();

    public com.noirm.traits.BodyWaterData bodyWater() {
        return bodyWater;
    }

    /** Your insect colony, if you're an Aburame (docs/ABURAME.md). */
    private final com.noirm.aburame.ColonyData colony = new com.noirm.aburame.ColonyData();

    public com.noirm.aburame.ColonyData colony() {
        return colony;
    }

    /** Ninjutsu, genjutsu, intelligence, strength, stamina, seals, kenjutsu, throwing, perception ({@code training.Skills}). */
    private final com.noirm.training.SkillData skills = new com.noirm.training.SkillData();

    /** The body that trains (0.66.0, docs/WAVE_TRAINING.md). */
    private final com.noirm.workout.Body body = new com.noirm.workout.Body();

    public com.noirm.workout.Body body() {
        return body;
    }

    public com.noirm.training.SkillData skills() {
        return skills;
    }

    public ClanIdentity identity() {
        return identity;
    }

    public JutsuBook jutsu() {
        return jutsu;
    }

    public EyeData eyes() {
        return eyes;
    }

    public AwakeningData awakening() {
        return awakening;
    }

    public BijuData biju() {
        return biju;
    }

    /** Your look and the character creation state. */
    public com.noirm.wear.WardrobeData wear() {
        return wear;
    }

    public com.noirm.creator.CreatorData creator() {
        return creator;
    }

    /** Hidden natures and nature drills. */
    public com.noirm.nature.NatureTraining natureTraining() {
        return natureTraining;
    }

    /** Chakra shapes, shape + nature fusions and the fusion trial. */
    public com.noirm.arts.ArtsData arts() {
        return arts;
    }

    /** Your workshop creations (and ones learned from scrolls). */
    public com.noirm.workshop.CreationBook creations() {
        return creations;
    }

    /** Foods and pills: pharmacology, toxicity, cooldowns, active effects. */
    public com.noirm.pills.PillData pills() {
        return pills;
    }

    /** Foreign blood: implanted clans, rejection, Hashirama cells. */
    public com.noirm.dna.DnaData dna() {
        return dna;
    }

    public java.util.List<java.util.UUID> crew() {
        return crew;
    }

    /** Your shinobi career: the ryo wallet, rank, rank points, the mission you're on, exams. */
    private final com.noirm.mission.CareerData career = new com.noirm.mission.CareerData();

    public com.noirm.mission.CareerData career() {
        return career;
    }

    /** The new-player guide: the Shinobi Handbook and the first-steps tips. */
    private final com.noirm.guide.GuideData guide = new com.noirm.guide.GuideData();

    public com.noirm.guide.GuideData guide() {
        return guide;
    }

    /** Masters' tests passed, lessons learned and styles granted. */
    public com.noirm.master.MasterProgress masters() {
        return masters;
    }

    /** Fighting styles learned in play, and the weapon style picked per weapon ({@code combat.StyleSystem}). */
    private final com.noirm.combat.StyleBook styles = new com.noirm.combat.StyleBook();

    public com.noirm.combat.StyleBook styles() {
        return styles;
    }

    /** The combat redesign: deck picks, move mastery, Garou's learned moves and fragments ({@code combat.FlowSystem}). */
    private final com.noirm.combat.FlowBook flow = new com.noirm.combat.FlowBook();

    public com.noirm.combat.FlowBook flow() {
        return flow;
    }

    public TrainingData training() {
        return training;
    }

    /** Meditation state and nature energy. */
    public com.noirm.senjutsu.MeditationData senjutsu() {
        return senjutsu;
    }

    public void markPowersDirty() {
        powersDirty = true;
    }

    public boolean consumePowersDirty() {
        boolean wasDirty = powersDirty;
        powersDirty = false;
        return wasDirty;
    }

    public float getChakra() {
        return chakra;
    }

    /** Your chakra plus the beast's on your bar (what a cost can be paid from). */
    public float getUsableChakra() {
        return chakra + biju().lent();
    }

    public float getMaxChakra() {
        return maxChakra;
    }

    public float getStamina() {
        return stamina;
    }

    public float getMaxStamina() {
        return maxStamina;
    }

    public float getSpeed() {
        return speed;
    }

    public float getTaijutsu() {
        return taijutsu;
    }

    public String getCombatStyle() {
        return combatStyle;
    }

    public void setCombatStyle(String style) {
        combatStyle = style == null ? "" : style;
    }

    public float getVitality() {
        return vitality;
    }

    public float getReserves() {
        return reserves;
    }

    public float getControl() {
        return control;
    }

    public float getWillpower() {
        return willpower;
    }

    public float getDurability() {
        return durability;
    }

    public void setDurability(float value) {
        durability = Mth.clamp(value, 1f, MAX_STAT);
        dirty = true;
    }

    public void setControl(float value) {
        control = Mth.clamp(value, 1f, MAX_STAT);
        dirty = true;
    }

    public void setWillpower(float value) {
        willpower = Mth.clamp(value, 1f, MAX_STAT);
        dirty = true;
    }

    public void setVitality(float value) {
        vitality = Mth.clamp(value, 1f, MAX_STAT);
        dirty = true;
    }

    public void setReserves(float value) {
        reserves = Mth.clamp(value, 1f, MAX_STAT);
        dirty = true;
    }

    public void setSpeed(float value) {
        speed = Mth.clamp(value, 1f, MAX_STAT);
        dirty = true;
    }

    public void setTaijutsu(float value) {
        taijutsu = Mth.clamp(value, 1f, MAX_STAT);
        dirty = true;
    }

    public void setChakra(float value) {
        float clamped = Mth.clamp(value, 0f, maxChakra);
        if (clamped != chakra) {
            chakra = clamped;
            dirty = true;
        }
    }

    public void setStamina(float value) {
        float clamped = Mth.clamp(value, 0f, maxStamina);
        if (clamped != stamina) {
            stamina = clamped;
            dirty = true;
        }
    }

    /** Sets the maximum (at least 1) and lowers the current value if it no longer fits. */
    public void setMaxChakra(float value) {
        maxChakra = Math.max(1f, value);
        dirty = true;
        setChakra(chakra);
    }

    public void setMaxStamina(float value) {
        maxStamina = Math.max(1f, value);
        dirty = true;
        setStamina(stamina);
    }

    /**
     * Spends chakra if there is enough. Returns false, and spends nothing, otherwise. In the beast cloak the beast's
     * chakra on your bar goes first (biju.BeastChakra); only your own share trains you.
     */
    public boolean tryConsumeChakra(float amount) {
        if (amount < 0f) {
            return false;
        }
        float eaten = Math.min(amount, eyes.rinne().over()); // what the Hungry path swallowed past the brim goes first
        amount -= eaten;
        float own = com.noirm.biju.BeastChakra.spend(biju(), chakra, amount);
        if (own < 0f) {
            return false;
        }
        if (eaten > 0f) {
            eyes.rinne().setOver(eyes.rinne().over() - eaten);
        }
        if (own != amount) {
            dirty = true;
        }
        amount = own;
        setChakra(chakra - amount);
        training.addChakraSpent(amount);
        if (amount >= com.noirm.training.Supplementary.PRESSURE_MIN_SPEND && (chakra < maxChakra * 0.5f || training.drainActive())) {
            training.addPressureSpent(amount); // spending under pressure trains chakra control
        }
        return true;
    }

    /** Spends stamina if there is enough, and pauses stamina recovery briefly. */
    public boolean tryConsumeStamina(float amount) {
        if (amount < 0f || stamina < amount) {
            return false;
        }
        setStamina(stamina - amount);
        skills.spentStamina(amount);
        staminaRegenDelay = STAMINA_REGEN_DELAY_TICKS;
        return true;
    }

    /** Running at full speed takes a little stamina every tick, cruising gives a little back; the usual recovery waits meanwhile. */
    public void breathe(float amount) {
        setStamina(Math.max(0, stamina + amount));
        staminaRegenDelay = Math.max(staminaRegenDelay, 3);
    }

    /** Called once per server tick: regenerates chakra and (after its delay) stamina. */
    public void tick() {
        setChakra(chakra + CHAKRA_REGEN_PER_TICK * chakraRegenMultiplier());
        if (staminaRegenDelay > 0) {
            staminaRegenDelay--;
        } else {
            setStamina(stamina + STAMINA_REGEN_PER_TICK * staminaRegenMultiplier());
        }
        jutsu.tickCooldowns();
    }

    /**
     * Reserves add 2% per point above 10; exhaustion halves recovery; a tailed beast's cloak triples it;
     * the blood's pool multiplier scales it (so big pools refill in the same time).
     */
    public float chakraRegenMultiplier() {
        float multiplier = Math.max(0.5f, 1f + (reserves - DEFAULT_STAT) * TrainingSystem.REGEN_PER_RESERVES);
        if (awakening.isExhausted()) {
            multiplier *= 0.5f;
        }
        multiplier *= com.noirm.pills.PillEffects.chakraRegenMultiplier(this); // foods and pills
        if (training.drainActive()) {
            multiplier *= com.noirm.science.TrainingGear.DRAIN_REGEN; // the chakra drain band (docs/WAVE_SCIENCE.md)
        }
        multiplier *= com.noirm.traits.Perks.mult(this, com.noirm.traits.Perk.CHAKRA_REGEN); // clan blood, talents
        // A huge pool refills as fast as a small one: regen grows with the blood's pool (x100 for an Uzumaki),
        // so the time to refill depends on chakra_regen, not on the size of the pool. Small pools keep normal regen.
        multiplier *= Math.max(1f, com.noirm.traits.Perks.poolMultiplier(this));
        multiplier *= com.noirm.run.RunRules.regenScale(); // a scarce-chakra world (docs/WAVE_UNIQUE_RUNS.md)
        multiplier *= talents.timeFactor(); // Night-born and Sun-born (gifts and flaws, wave 3)
        multiplier *= com.noirm.rinnegan.RinneBody.regen(eyes); // the wheel turns, and chakra comes
        return biju.cloakStage() > 0 ? multiplier * 3f : multiplier;
    }

    /** Quick Recovery (+30%), being locked in (×2) and the cloak (×1.5) speed up stamina. */
    public float staminaRegenMultiplier() {
        float multiplier = identity.has(ClanTrait.QUICK_RECOVERY) ? 1.3f : 1f;
        if (awakening.isLockedIn()) {
            multiplier *= 2f;
        }
        multiplier *= com.noirm.pills.PillEffects.staminaRegenMultiplier(this); // foods and pills
        multiplier *= com.noirm.traits.Perks.mult(this, com.noirm.traits.Perk.STAMINA_REGEN); // clan blood, talents
        multiplier *= com.noirm.training.Skills.staminaRegen(this);
        return biju.cloakStage() > 0 ? multiplier * 1.5f : multiplier;
    }

    public void refillStamina() {
        setStamina(maxStamina);
        staminaRegenDelay = 0;
    }

    public void refill() {
        setChakra(maxChakra);
        setStamina(maxStamina);
        staminaRegenDelay = 0;
    }

    public void copyFrom(ShinobiData other) {
        load(other.save());
    }

    public void markDirty() {
        dirty = true;
    }

    /** Returns whether a sync is needed, and clears the flag. */
    public boolean consumeDirty() {
        boolean wasDirty = dirty;
        dirty = false;
        return wasDirty;
    }

    /**
     * Repairs saves hit by the v0.35.0 downed-execution bug: the finishing blow ({@code Float.MAX_VALUE}
     * damage) trained Vitality and Durability straight to {@link #MAX_STAT}. Reaching 10000 by training
     * would take about 10^10 XP (each point costs {@code TrainingSystem.xpToNext}), so a stat sitting
     * at the cap can only come from that bug (or a cheat command). Each such stat goes back to the
     * player's highest stat that is still believable (at least {@link #DEFAULT_STAT}): stats train
     * side by side, so that is a fair guess at where it stood. Runs once per player, on the first load
     * by v0.35.1 or later. Returns how many stats it repaired. Public for tests.
     */
    public int repairInflatedStats() {
        float[] all = {speed, taijutsu, vitality, reserves, control, willpower, durability};
        float believable = DEFAULT_STAT;
        int inflated = 0;
        for (float value : all) {
            if (value >= MAX_STAT || !Float.isFinite(value)) {
                inflated++;
            } else {
                believable = Math.max(believable, value);
            }
        }
        if (inflated == 0) {
            return 0;
        }
        float fixed = believable;
        java.util.function.UnaryOperator<Float> repair = v -> v >= MAX_STAT || !Float.isFinite(v) ? fixed : v;
        speed = repair.apply(speed);
        taijutsu = repair.apply(taijutsu);
        vitality = repair.apply(vitality);
        reserves = repair.apply(reserves);
        control = repair.apply(control);
        willpower = repair.apply(willpower);
        durability = repair.apply(durability);
        com.noirm.Noirm.LOGGER.info("NOIRM: repaired {} stat(s) inflated by the downed-execution bug (now {})", inflated, fixed);
        return inflated;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("MaxChakra", maxChakra);
        tag.putFloat("Chakra", chakra);
        tag.putFloat("MaxStamina", maxStamina);
        tag.putFloat("Stamina", stamina);
        tag.putFloat("Speed", speed);
        tag.putFloat("Taijutsu", taijutsu);
        tag.putFloat("Vitality", vitality);
        tag.putFloat("Reserves", reserves);
        tag.putFloat("Control", control);
        tag.putFloat("Willpower", willpower);
        tag.putFloat("Durability", durability);
        tag.putBoolean(STATS_REPAIRED_TAG, true); // saved by v0.35.1+: nothing left to repair
        tag.putString("Style", combatStyle);
        net.minecraft.nbt.ListTag crewTag = new net.minecraft.nbt.ListTag();
        crew.forEach(id -> crewTag.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
        tag.put("Crew", crewTag);
        tag.put("Identity", identity.save());
        tag.put("Jutsu", jutsu.save());
        tag.put("Eyes", eyes.save());
        tag.put("Awakening", awakening.save());
        tag.put("Biju", biju.save());
        tag.put("Training", training.save());
        tag.put("Masters", masters.save());
        tag.put("Senjutsu", senjutsu.save());
        tag.put("Creator", creator.save());
        tag.put("Wear", wear.save());
        tag.put("Skills", skills.save());
        tag.put("Body", body.save());
        tag.put("Career", career.save());
        tag.put("NatureTraining", natureTraining.save());
        tag.put("Guide", guide.save());
        tag.put("Arts", arts.save());
        tag.put("Creations", creations.save());
        tag.put("Pills", pills.save());
        tag.put("Styles", styles.save());
        tag.put("Flow", flow.save());
        tag.put("Talents", talents.save());
        tag.put("ChakraIdentity", chakraIdentity.save());
        tag.put("Hound", hound.save());
        tag.put("Colony", colony.save());
        tag.put("Summons", summons.save());
        tag.put("BodyWater", bodyWater.save());
        tag.put("Dna", dna.save());
        tag.put("Talk", talk.save());
        return tag;
    }

    public void load(CompoundTag tag) {
        maxChakra = tag.contains("MaxChakra") ? Math.max(1f, tag.getFloat("MaxChakra")) : DEFAULT_MAX_CHAKRA;
        maxStamina = tag.contains("MaxStamina") ? Math.max(1f, tag.getFloat("MaxStamina")) : DEFAULT_MAX_STAMINA;
        chakra = Mth.clamp(tag.contains("Chakra") ? tag.getFloat("Chakra") : maxChakra, 0f, maxChakra);
        stamina = Mth.clamp(tag.contains("Stamina") ? tag.getFloat("Stamina") : maxStamina, 0f, maxStamina);
        speed = Mth.clamp(tag.contains("Speed") ? tag.getFloat("Speed") : DEFAULT_STAT, 1f, MAX_STAT);
        taijutsu = Mth.clamp(tag.contains("Taijutsu") ? tag.getFloat("Taijutsu") : DEFAULT_STAT, 1f, MAX_STAT);
        vitality = Mth.clamp(tag.contains("Vitality") ? tag.getFloat("Vitality") : DEFAULT_STAT, 1f, MAX_STAT);
        reserves = Mth.clamp(tag.contains("Reserves") ? tag.getFloat("Reserves") : DEFAULT_STAT, 1f, MAX_STAT);
        control = Mth.clamp(tag.contains("Control") ? tag.getFloat("Control") : DEFAULT_STAT, 1f, MAX_STAT);
        willpower = Mth.clamp(tag.contains("Willpower") ? tag.getFloat("Willpower") : DEFAULT_STAT, 1f, MAX_STAT);
        durability = Mth.clamp(tag.contains("Durability") ? tag.getFloat("Durability") : DEFAULT_STAT, 1f, MAX_STAT);
        if (!tag.getBoolean(STATS_REPAIRED_TAG)) {
            repairInflatedStats(); // once, for saves from before v0.35.1
        }
        combatStyle = tag.getString("Style");
        crew.clear();
        tag.getList("Crew", net.minecraft.nbt.Tag.TAG_INT_ARRAY).forEach(t -> crew.add(net.minecraft.nbt.NbtUtils.loadUUID(t)));
        identity.load(tag.getCompound("Identity"));
        jutsu.load(tag.getCompound("Jutsu"));
        eyes.load(tag.getCompound("Eyes"));
        awakening.load(tag.getCompound("Awakening"));
        biju.load(tag.getCompound("Biju"));
        training.load(tag.getCompound("Training"));
        masters.load(tag.getCompound("Masters"));
        senjutsu.load(tag.getCompound("Senjutsu"));
        creator.load(tag.getCompound("Creator"));
        if (tag.contains("Wear")) {
            wear.load(tag.getCompound("Wear"));
        }
        skills.load(tag.getCompound("Skills"));
        if (!tag.contains("Skills")) {
            skills.seed(this); // a world from before 0.65.0: what this body already trained
        }
        body.load(tag.getCompound("Body"));
        if (!tag.contains("Body")) {
            body.seed(this); // a world from before 0.66.0: a body as strong as its stats say
        }
        career.load(tag.getCompound("Career"));
        natureTraining.load(tag.getCompound("NatureTraining"));
        guide.load(tag.getCompound("Guide"));
        arts.load(tag.getCompound("Arts"));
        creations.load(tag.getList("Creations", net.minecraft.nbt.Tag.TAG_COMPOUND));
        pills.load(tag.getCompound("Pills"));
        styles.load(tag.getCompound("Styles"));
        flow.load(tag.getCompound("Flow"));
        talents.load(tag.getCompound("Talents"));
        chakraIdentity.load(tag.getCompound("ChakraIdentity"));
        hound.load(tag.getCompound("Hound"));
        colony.load(tag.getCompound("Colony"));
        summons.load(tag.getCompound("Summons"));
        bodyWater.load(tag.getCompound("BodyWater"));
        dna.load(tag.getCompound("Dna"));
        talk.load(tag.getCompound("Talk"));
        staminaRegenDelay = 0;
        dirty = true;
        powersDirty = true;
    }
}
