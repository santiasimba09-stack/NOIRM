package com.noirm.config;

import com.noirm.Noirm;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The survival tuning file, {@code config/noirm-common.toml}. Every default is today's behaviour, so
 * a fresh file plays exactly like the mod did before it existed. Forge re-reads the file when it
 * changes, even while the game runs; {@code /noirm config} shows the values in use.
 *
 * <p><b>Config and gamerules.</b> The file is for the whole install (every world); the gamerules are
 * per world. Where both exist, both must agree:
 * <ul>
 *   <li>Terrain: jutsu break terrain only if {@code world.terrainDestruction} is on <b>and</b> the
 *       world's {@code noirmTerrainDamage} rule is true. Regrowth takes {@code noirmTerrainRegen}
 *       seconds × {@code world.terrainRegenScale} (a rule of 0 still means "never grows back").</li>
 *   <li>Gore: only if {@code gore.enabled} <b>and</b> the {@code noirmGore} rule are on; each
 *       player's own {@code goreLevel} (client file) can still turn it down on their screen.</li>
 *   <li>Wild ninjas: the {@code noirmWildNinjas} rule (percent) × {@code wildNinjas.ratePercent} / 100.</li>
 * </ul>
 *
 * <p>The values are kept in plain fields (read for free by hot code) and refreshed when Forge loads
 * the file. Tests change them with {@link Value#override} and put them back with {@link Value#reset},
 * which never touches the file.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NoirmConfig {
    /** One option: its file entry, its default and the value in use. */
    public static final class Value<T> {
        private final String path;
        private final T fallback;
        private ForgeConfigSpec.ConfigValue<T> spec;
        private volatile T current;
        private volatile T override;

        Value(String path, T fallback) {
            this.path = path;
            this.fallback = fallback;
            this.current = fallback;
        }

        /** The value in use: a test's override, else the file's, else the default. */
        public T get() {
            T o = override;
            return o != null ? o : current;
        }

        /** The default (today's behaviour). */
        public T defaultValue() {
            return fallback;
        }

        /** "difficulty.npcDamage". */
        public String path() {
            return path;
        }

        /** For tests: use {@code value} until {@link #reset}. The file is not changed. */
        public void override(T value) {
            override = value;
        }

        public void reset() {
            override = null;
        }

        void read() {
            if (spec != null) {
                current = spec.get();
            }
        }
    }

    private static final List<Value<?>> ALL = new ArrayList<>();

    // ---------------------------------------------------------------- difficulty
    public static final Value<Double> NPC_DAMAGE = value("difficulty.npcDamage", 1.0);
    public static final Value<Double> NPC_HEALTH = value("difficulty.npcHealth", 1.0);
    public static final Value<Double> CHAKRA_COST = value("difficulty.chakraCost", 1.0);
    public static final Value<Double> CHAKRA_REINFORCEMENT = value("difficulty.chakraReinforcement", 1.0);
    public static final Value<Double> NINJA_ARMOUR = value("difficulty.ninjaArmour", (double) com.noirm.combat.ChakraReinforcement.ARMOUR_SHARE);
    // ---------------------------------------------------------------- wild ninjas
    public static final Value<Integer> WILD_RATE = value("wildNinjas.ratePercent", 100);
    public static final Value<Integer> WILD_MAX_GROUPS = value("wildNinjas.maxGroupsNear", 3);
    public static final Value<Integer> WILD_MAX_NINJAS = value("wildNinjas.maxNinjasNear", 8);
    public static final Value<Integer> WILD_SAFE_MINUTES = value("wildNinjas.safeStartMinutes", 20);
    // ---------------------------------------------------------------- hunter squads (docs/WAVE_WORLD.md)
    public static final Value<Boolean> HUNTS_ENABLED = value("hunts.enabled", true);
    public static final Value<Integer> HUNT_RATE = value("hunts.ratePercent", 100);
    public static final Value<Integer> HUNT_SAFE_MINUTES = value("hunts.safeStartMinutes", 60);
    public static final Value<Integer> HUNT_GRACE_MINUTES = value("hunts.graceMinutes", 10);
    public static final Value<Integer> HUNT_COOLDOWN_MINUTES = value("hunts.cooldownMinutes", 20);
    public static final Value<Integer> HUNT_MAX_SQUAD = value("hunts.maxSquad", 6);
    public static final Value<Integer> HUNT_SHADOW_SECONDS = value("hunts.shadowSeconds", 120);
    public static final Value<Integer> HUNT_GATHER_SECONDS = value("hunts.gatherSeconds", 180);
    public static final Value<Double> HUNT_FAME_PER_KILL = value("hunts.famePerKill", 1.0);
    public static final Value<Integer> HUNT_FAME_FADE_MINUTES = value("hunts.fameFadeMinutes", 5);
    public static final Value<Double> HUNT_FAME_MAX = value("hunts.fameMax", 30.0);
    // ---------------------------------------------------------------- world events (docs/WAVE_WORLD.md)
    public static final Value<Boolean> EVENTS_ENABLED = value("events.enabled", true);
    public static final Value<Integer> WAR_EVERY_MINUTES = value("events.warEveryMinutes", 150);
    public static final Value<Integer> WAR_DAYS = value("events.warDays", 3);
    public static final Value<Double> WAR_XP = value("events.warXpMultiplier", 5.0);
    public static final Value<Integer> WAR_MAX_NINJAS = value("events.warMaxNinjas", 16);
    public static final Value<Integer> SMALL_EVENT_MINUTES = value("events.smallEveryMinutes", 40);
    // ---------------------------------------------------------------- the downed system (docs/WAVE_WORLD.md)
    public static final Value<Boolean> DOWNED_ENABLED = value("downed.enabled", true);
    public static final Value<Integer> DOWNED_BLEED_SECONDS = value("downed.bleedOutSeconds", 45);
    public static final Value<Integer> DOWNED_EXECUTE_TICKS = value("downed.executeTicks", 40);
    public static final Value<Integer> DOWNED_REVIVE_TICKS = value("downed.reviveTicks", 60);
    public static final Value<Integer> DOWNED_WOUNDED_MINUTES = value("downed.woundedMinutes", 3);
    public static final Value<Integer> DOWNED_CARRY_MAX_SECONDS = value("downed.carryMaxSeconds", 30);
    public static final Value<Double> DOWNED_CARRY_DROP_DAMAGE = value("downed.carryDropDamage", 6.0);
    // ---------------------------------------------------------------- masters (canon apprenticeships)
    public static final Value<Boolean> MASTER_ROAMING = value("masters.roaming", true);
    /** The talk box: how big, and whether voices murmur. */
    public static final Value<Double> TALK_SIZE = value("talk.boxSize", 1.0);
    public static final Value<Boolean> TALK_VOICES = value("talk.voices", true);
    public static final Value<Boolean> TALK_STREETS = value("talk.streetTalk", true);
    public static final Value<Boolean> MASTER_PUPILS = value("masters.pupils", true);
    public static final Value<Double> MASTER_SPAWN_CHANCE = value("masters.spawnChance", 0.15);
    public static final Value<Double> MASTER_LESSON_SPEED = value("masters.lessonSpeed", 1.0);
    public static final Value<Double> MASTER_BOND_SPEED = value("masters.bondSpeed", 1.0);
    public static final Value<Double> MASTER_AID_CHANCE = value("masters.aidChance", 1.0);
    // ---------------------------------------------------------------- legends
    public static final Value<Integer> LEGEND_COUNT = value("legends.perWorld", 4);
    public static final Value<Integer> LEGEND_SAFE_RADIUS = value("legends.safeRadius", 1000);
    public static final Value<Integer> LEGEND_GRACE_MINUTES = value("legends.graceMinutes", 120);
    // ---------------------------------------------------------------- world
    public static final Value<Boolean> TERRAIN_DESTRUCTION = value("world.terrainDestruction", true);
    public static final Value<Double> TERRAIN_REGEN_SCALE = value("world.terrainRegenScale", 1.0);
    public static final Value<Boolean> SCARS_STAY = value("world.scarsStay", true);
    public static final Value<Integer> SCAR_GRASS_DAYS = value("world.scarGrassDays", 3);
    public static final Value<Integer> SCAR_SOFT_DAYS = value("world.scarSoftDays", 24);
    public static final Value<Boolean> GREAT_SCARS_HEAL = value("world.greatScarsHeal", false);
    public static final Value<Boolean> NOIRM_WORLD_DEFAULT = value("world.noirmWorldDefault", true);
    public static final Value<Integer> ROAD_TRAVELLERS = value("world.roadTravellers", 50);
    public static final Value<Boolean> NINJA_RUN = value("world.ninjaRun", true);
    public static final Value<Double> NINJA_RUN_SPEED = value("world.ninjaRunSpeed", 1.0);
    // ---------------------------------------------------------------- gore
    public static final Value<Boolean> GORE_ENABLED = value("gore.enabled", true);
    public static final Value<Double> GORE_INTENSITY = value("gore.intensity", 1.0);
    // ---------------------------------------------------------------- progression
    public static final Value<Double> TRAINING_SPEED = value("progression.trainingSpeed", 1.0);
    public static final Value<Boolean> TRAINING_TIREDNESS = value("progression.trainingTiredness", true);
    public static final Value<Boolean> BODIES_GROW = value("progression.bodiesGrow", true);
    public static final Value<Double> DRILL_TIME = value("progression.drillTime", 1.0);
    public static final Value<Double> RYO_REWARDS = value("progression.ryoRewards", 1.0);
    // ---------------------------------------------------------------- medicine (foods and pills)
    public static final Value<Double> PILL_STRENGTH = value("medicine.pillStrength", 1.0);
    // ---------------------------------------------------------------- creatures (docs/entities/)
    public static final Value<Double> SHUKAKU_SCALE = value("creatures.shukakuSize", 22.0);
    // ---------------------------------------------------------------- clan DNA and Hashirama cells (docs/WAVE_DNA.md)
    public static final Value<Boolean> DNA_ENABLED = value("dna.enabled", true);
    public static final Value<Double> DNA_SPOIL_DAYS = value("dna.spoilDays", 3.0);
    public static final Value<Double> DNA_DROP_CHANCE = value("dna.dropChance", 0.05);
    public static final Value<Double> DNA_REJECTION_BASE = value("dna.rejectionBase", 0.15);
    public static final Value<Double> DNA_REJECTION_PER_CLAN = value("dna.rejectionPerClan", 0.12);
    public static final Value<Double> DNA_IMPURITY_WEIGHT = value("dna.impurityWeight", 0.5);
    public static final Value<Double> DNA_MEDICAL_CUT = value("dna.medicalCut", 0.7);
    public static final Value<Double> DNA_LAB_FACTOR = value("dna.labFactor", 0.75);
    public static final Value<Double> DNA_HELPER_FACTOR = value("dna.helperFactor", 0.8);
    public static final Value<Double> DNA_REJECTION_DAYS = value("dna.rejectionDays", 3.0);
    public static final Value<Double> DNA_EXPRESSION_DAYS = value("dna.expressionDays", 5.0);
    public static final Value<Double> DNA_LOAD_THRESHOLD = value("dna.loadThreshold", 2.0);
    public static final Value<Double> DNA_CLEAN_CHANCE = value("dna.cleanChance", 0.25);
    public static final Value<Double> DNA_GLITCH_CHANCE = value("dna.glitchChance", 0.15);
    public static final Value<Double> DNA_HEAT_PER_CLAN = value("dna.heatPerClan", 4.0);
    public static final Value<Double> HASHIRAMA_BASE_SURVIVAL = value("dna.hashiramaBaseSurvival", 0.08);
    public static final Value<Double> HASHIRAMA_TAKEOVER_RATE = value("dna.takeoverRate", 1.5);
    public static final Value<Double> HASHIRAMA_TAKEOVER_HOLD = value("dna.takeoverHold", 80.0);
    public static final Value<Double> HASHIRAMA_LIMITER_DAYS = value("dna.limiterDays", 7.0);
    public static final Value<Double> DNA_BLACK_MARKET_CHANCE = value("dna.blackMarketChance", 0.01);
    public static final Value<Double> HYDRIFY_DRY_SHARE = value("clans.hydrifyDryShare", 0.6);
    public static final Value<Double> HYDRIFY_CHAKRA_COST = value("clans.hydrifyChakraCost", 2.0);
    public static final Value<Double> BODY_WATER_PER_DODGE = value("clans.bodyWaterPerDodge", 10.0);
    public static final Value<Double> BODY_WATER_CHAKRA_COST = value("clans.bodyWaterChakraCost", 0.5);
    public static final Value<Double> BODY_WATER_WET_BONUS = value("clans.bodyWaterWetBonus", 0.5);
    public static final Value<Double> BODY_WATER_BOTTLE = value("clans.bodyWaterBottle", 40.0);
    public static final Value<Double> BODY_WATER_SWIM = value("clans.bodyWaterSwimPerSecond", 8.0);
    public static final Value<Double> BODY_WATER_RAIN = value("clans.bodyWaterRainPerSecond", 3.0);
    public static final Value<Double> BODY_WATER_PASSIVE = value("clans.bodyWaterPassivePerSecond", 0.25);

    // kamui (docs/WAVE_EYES.md)
    public static final Value<Boolean> KAMUI_TRAP_PLAYERS = value("kamui.trapPlayers", true);
    public static final Value<Integer> KAMUI_PLAYER_RELEASE = value("kamui.playerReleaseSeconds", 180);
    public static final Value<Double> KAMUI_PHASE_DRAIN = value("kamui.phaseDrainPerSecond", 0.6);
    public static final Value<Double> KAMUI_INSIDE_DRAIN = value("kamui.insideDrainPerSecond", 0.5);

    // the Sharingan (docs/WAVE_SHARINGAN.md)
    public static final Value<Boolean> EYES_COPY_PLAYERS = value("eyes.copyPlayers", true);
    public static final Value<String> SUSANOO_BREAKS = value("eyes.susanooBreaks", "whole");
    public static final Value<String> AMATERASU_SPREADS = value("eyes.amaterasuSpreads", "singleplayer");
    public static final Value<Integer> KOTO_REST_DAYS = value("eyes.kotoamatsukamiRestDays", 365);
    public static final Value<Boolean> MASSACRE = value("eyes.uchihaMassacre", true);
    public static final Value<Boolean> KOTO_PLAYERS = value("eyes.kotoamatsukamiOnPlayers", true);

    // ---- your body
    public static final Value<Boolean> HEIGHT_MATTERS = value("body.heightMatters", true);
    public static final Value<Integer> HAIR_GROWTH_DAYS = value("body.hairGrowthDays", 8);
    public static final Value<Boolean> EYE_FEAR = value("eyes.fear", true);
    public static final Value<Double> RINNE_NPCS = value("eyes.rinneganNinja", 0.6);
    public static final Value<Double> RINNE_STRANGER = value("eyes.rinneganStranger", 1.0);
    public static final Value<Boolean> RINNE_GATES = value("eyes.villagesShutGates", true);
    public static final Value<Boolean> RINNE_VISITORS = value("eyes.rinneganVisitors", true);
    public static final Value<String> RINNEGAN = value("eyes.rinnegan", "normal");

    public static final ForgeConfigSpec SPEC;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.comment("Difficulty. 1.0 = normal.").push("difficulty");
        NPC_DAMAGE.spec = b.comment("How hard ninjas and tailed beasts hit you (players only; crew mates are unaffected).")
                .defineInRange("npcDamage", 1.0, 0.1, 10.0);
        NPC_HEALTH.spec = b.comment("Health of enemy ninjas (not your crew) and tailed beasts.")
                .defineInRange("npcHealth", 1.0, 0.1, 10.0);
        CHAKRA_COST.spec = b.comment("Chakra cost of the jutsu players cast (NPCs pay the normal price).")
                .defineInRange("chakraCost", 1.0, 0.1, 10.0);
        CHAKRA_REINFORCEMENT.spec = b.comment("Chakra reinforcement: how much Reserves and CTL add to melee hits and take off ninja attacks (everyone: players and NPCs). 0 = off.")
                .defineInRange("chakraReinforcement", 1.0, 0.0, 3.0);
        NINJA_ARMOUR.spec = b.comment("Share of vanilla armour's normal protection (and its enchantments') that counts against ninja attacks and jutsu. 1.0 = full vanilla armour; vanilla mobs always meet full armour.")
                .defineInRange("ninjaArmour", (double) com.noirm.combat.ChakraReinforcement.ARMOUR_SHARE, 0.0, 1.0);
        b.pop();

        b.comment("Wild ninjas: groups that turn up around you in the wild.").push("wildNinjas");
        WILD_RATE.spec = b.comment("How often groups turn up, in percent of normal (0 = never). Multiplied with the world's noirmWildNinjas gamerule.")
                .defineInRange("ratePercent", 100, 0, 1000);
        WILD_MAX_GROUPS.spec = b.comment("At most this many wild groups within 128 blocks of a player.")
                .defineInRange("maxGroupsNear", 3, 0, 16);
        WILD_MAX_NINJAS.spec = b.comment("At most this many wild ninjas within 128 blocks of a player.")
                .defineInRange("maxNinjasNear", 8, 0, 64);
        WILD_SAFE_MINUTES.spec = b.comment("Near the world spawn, nothing turns up until a player has played this many minutes.")
                .defineInRange("safeStartMinutes", 20, 0, 10000);
        b.pop();

        b.comment("Hunter squads: they shadow you, learn how you fight, then ambush you (docs/WAVE_WORLD.md).").push("hunts");
        HUNTS_ENABLED.spec = b.comment("Whether hunter squads come at all.").define("enabled", true);
        HUNT_RATE.spec = b.comment("How often hunts start, in percent of normal (0 = never).").defineInRange("ratePercent", 100, 0, 1000);
        HUNT_SAFE_MINUTES.spec = b.comment("No hunts in a player's first this-many minutes of play.").defineInRange("safeStartMinutes", 60, 0, 100000);
        HUNT_GRACE_MINUTES.spec = b.comment("No hunt for this many minutes after you respawn.").defineInRange("graceMinutes", 10, 0, 10000);
        HUNT_COOLDOWN_MINUTES.spec = b.comment("Minutes of play between the end of one hunt and the next.").defineInRange("cooldownMinutes", 20, 0, 10000);
        HUNT_MAX_SQUAD.spec = b.comment("At most this many hunters in an ambush.").defineInRange("maxSquad", 6, 1, 12);
        HUNT_SHADOW_SECONDS.spec = b.comment("How long the scout shadows you before it starts studying your fights.").defineInRange("shadowSeconds", 120, 10, 3600);
        HUNT_GATHER_SECONDS.spec = b.comment("How long the scout studies you, at most, before it reports.").defineInRange("gatherSeconds", 180, 10, 3600);
        HUNT_FAME_PER_KILL.spec = b.comment("Fame and fear: heat per ninja you kill, times (1 + its class: D 1, C 2, B 3, A 4, S 5). 0 = off.").defineInRange("famePerKill", 1.0, 0.0, 20.0);
        HUNT_FAME_FADE_MINUTES.spec = b.comment("Fame fades by 1 heat per this many minutes of play.").defineInRange("fameFadeMinutes", 5, 1, 1000);
        HUNT_FAME_MAX.spec = b.comment("Fame adds at most this much heat.").defineInRange("fameMax", 30.0, 0.0, 100.0);
        b.pop();

        b.comment("World events: the Ninja War and the smaller events between wars (docs/WAVE_WORLD.md).").push("events");
        EVENTS_ENABLED.spec = b.comment("Whether world events start by themselves (the /noirm event commands still work).").define("enabled", true);
        WAR_EVERY_MINUTES.spec = b.comment("Minutes of play between two wars.").defineInRange("warEveryMinutes", 150, 10, 100000);
        WAR_DAYS.spec = b.comment("How many in-game days a war lasts (a day is 20 minutes).").defineInRange("warDays", 3, 1, 30);
        WAR_XP.spec = b.comment("Combat XP multiplier during a war (people born in war are either very strong or die young). Your own bonuses (training weights, a stronger opponent) still multiply on top; the event part never goes above 10.").defineInRange("warXpMultiplier", 5.0, 1.0, 10.0);
        WAR_MAX_NINJAS.spec = b.comment("At most this many war ninjas at the front at once.").defineInRange("warMaxNinjas", 16, 2, 64);
        SMALL_EVENT_MINUTES.spec = b.comment("Minutes of play between two small events (skirmish, rogue uprising, beast rampage).").defineInRange("smallEveryMinutes", 40, 5, 100000);
        b.pop();

        b.comment("The downed system: at 0 health you collapse instead of dying (docs/WAVE_WORLD.md).").push("downed");
        DOWNED_ENABLED.spec = b.comment("Whether players collapse (downed) instead of dying at once.").define("enabled", true);
        DOWNED_BLEED_SECONDS.spec = b.comment("Seconds a downed player has before bleeding out (a normal death).").defineInRange("bleedOutSeconds", 45, 5, 600);
        DOWNED_EXECUTE_TICKS.spec = b.comment("Ticks an enemy needs, standing over you unhurt, to finish you (20 = 1 s).").defineInRange("executeTicks", 40, 5, 400);
        DOWNED_REVIVE_TICKS.spec = b.comment("Ticks a friend (or you, sneaking, with a way to self-revive) needs to get you up.").defineInRange("reviveTicks", 60, 5, 600);
        DOWNED_WOUNDED_MINUTES.spec = b.comment("Minutes you stay wounded after getting up (weaker, slower; downed again while wounded = death).").defineInRange("woundedMinutes", 3, 0, 60);
        DOWNED_CARRY_MAX_SECONDS.spec = b.comment("A rescuer carrying a downed body puts it down and revives it after this long, even if enemies are still near.").defineInRange("carryMaxSeconds", 30, 3, 600);
        DOWNED_CARRY_DROP_DAMAGE.spec = b.comment("One hit at least this strong on a carrier makes them drop the body (6 = three hearts).").defineInRange("carryDropDamage", 6.0, 0.5, 1000.0);
        b.pop();

        b.comment("The canon masters' apprenticeships (Kakashi...; docs/WAVE_MASTERS.md).").push("masters");
        MASTER_ROAMING.spec = b.comment("Whether canon masters roam the world on their routines (off: only /noirm master spawn).")
                .define("roaming", true);
        MASTER_PUPILS.spec = b.comment("Whether masters have their other students around them.").define("pupils", true);
        MASTER_SPAWN_CHANCE.spec = b.comment("Chance, every 10 seconds near their place during their hours, that a master shows up.")
                .defineInRange("spawnChance", 0.15, 0.0, 1.0);
        MASTER_LESSON_SPEED.spec = b.comment("Multiplies progress on drill and field lesson steps (2 = lessons twice as fast).")
                .defineInRange("lessonSpeed", 1.0, 0.1, 100.0);
        MASTER_BOND_SPEED.spec = b.comment("Multiplies every bond gain with a master (2 = they warm up twice as fast).")
                .defineInRange("bondSpeed", 1.0, 0.1, 100.0);
        MASTER_AID_CHANCE.spec = b.comment("Multiplies the chance a master comes to help their downed or ambushed pupil (0 = never).")
                .defineInRange("aidChance", 1.0, 0.0, 10.0);
        b.pop();

        b.comment("Talking: the box beside a speaker's head (docs/WAVE_MASTERS_PEOPLE.md).").push("talk");
        TALK_SIZE.spec = b.comment("How big the talk box is drawn (1 = like the rest of the screen).").defineInRange("boxSize", 1.0, 0.6, 2.0);
        TALK_VOICES.spec = b.comment("Whether people murmur while their words appear.").define("voices", true);
        TALK_STREETS.spec = b.comment("Whether people talk among themselves, and say things as you pass.").define("streetTalk", true);
        b.pop();

        b.comment("Legendary ninjas from the bingo book.").push("legends");
        LEGEND_COUNT.spec = b.comment("How many legends a new world's bingo book lists (read when the book is first filled).")
                .defineInRange("perWorld", 4, 0, 6);
        LEGEND_SAFE_RADIUS.spec = b.comment("Legends are never seen closer than this many blocks to the world spawn.")
                .defineInRange("safeRadius", 1000, 0, 100000);
        LEGEND_GRACE_MINUTES.spec = b.comment("Legends never come for a player in their first this-many minutes of play.")
                .defineInRange("graceMinutes", 120, 0, 100000);
        b.pop();

        b.comment("Terrain. The world's gamerules still apply: destruction needs both this and noirmTerrainDamage.").push("world");
        TERRAIN_DESTRUCTION.spec = b.comment("Whether jutsu and big hits break terrain at all.")
                .define("terrainDestruction", true);
        NINJA_RUN.spec = b.comment("Running like a ninja: keep sprinting for two seconds outside a fight and the run builds up.")
                .define("ninjaRun", true);
        NINJA_RUN_SPEED.spec = b.comment("How fast that run is. 1.0 = 10 blocks a second for a beginner, 18 for a strong ninja.")
                .defineInRange("ninjaRunSpeed", 1.0, 0.3, 2.0);
        SCARS_STAY.spec = b.comment("Do craters, cracks and broken walls stay? true = the world keeps its scars, and very slowly grass covers them; false = the ground closes again after noirmTerrainRegen seconds.")
                .define("scarsStay", true);
        SCAR_GRASS_DAYS.spec = b.comment("Game days (20 minutes each) after the last fight there until grass creeps into a scar from its edges; after as long again it is grown over, and after as long once more flowers stand in it. It only happens where no player is near.")
                .defineInRange("scarGrassDays", 3, 0, 10000);
        SCAR_SOFT_DAYS.spec = b.comment("Game days until a scar's edges round off. Its shape stays.")
                .defineInRange("scarSoftDays", 24, 0, 10000);
        GREAT_SCARS_HEAL.spec = b.comment("Does the ground grow back after the greatest arts too (the Rinnegan's great push and little moon)? false = what they did to the land stays.")
                .define("greatScarsHeal", false);
        TERRAIN_REGEN_SCALE.spec = b.comment("Regrowth time = the noirmTerrainRegen gamerule (seconds) × this. 0.5 = twice as fast.")
                .defineInRange("terrainRegenScale", 1.0, 0.05, 100.0);
        NOIRM_WORLD_DEFAULT.spec = b.comment("Whether Create World picks the NOIRM world type (lands, hidden villages, roads) by default. Vanilla types stay selectable.")
                .define("noirmWorldDefault", true);
        ROAD_TRAVELLERS.spec = b.comment("In a NOIRM world: the share (percent) of wild ninja groups that turn up on a road near the player, travelling it.")
                .defineInRange("roadTravellers", 50, 0, 100);
        b.pop();

        b.comment("Gore. Needs both this and the noirmGore gamerule; each player's goreLevel (noirm-client.toml) can turn it down further.").push("gore");
        GORE_ENABLED.spec = b.comment("Wounds, blood and severed limbs at all.")
                .define("enabled", true);
        GORE_INTENSITY.spec = b.comment("How fast wounds build up and how often a killing blow severs a limb (1.0 = normal).")
                .defineInRange("intensity", 1.0, 0.0, 3.0);
        b.pop();

        b.comment("Progression speed. 1.0 = normal.").push("progression");
        TRAINING_SPEED.spec = b.comment("Stat XP from training and fights (2.0 = stats grow twice as fast).")
                .defineInRange("trainingSpeed", 1.0, 0.1, 10.0);
        TRAINING_TIREDNESS.spec = b.comment("Do arms, legs, core and lungs get tired, sore and strained from training?")
                .define("trainingTiredness", true);
        BODIES_GROW.spec = b.comment("Does training show on a body (arms, legs, trunk)?")
                .define("bodiesGrow", true);
        DRILL_TIME.spec = b.comment("How long a nature drill takes (0.5 = half as long).")
                .defineInRange("drillTime", 1.0, 0.05, 10.0);
        RYO_REWARDS.spec = b.comment("Ryo paid by missions and bounties.")
                .defineInRange("ryoRewards", 1.0, 0.0, 10.0);
        b.pop();

        b.comment("Medicine: pills from the apothecary, shops and loot (docs/PILLS.md).").push("medicine");
        PILL_STRENGTH.spec = b.comment("How strong pills are: their boosts and refills (1.0 = normal). Crashes and toxicity are not scaled.")
                .defineInRange("pillStrength", 1.0, 0.1, 5.0);
        b.pop();

        b.comment("Creatures: sizes of the beasts and summons that have their own models (docs/entities/).").push("creatures");
        SHUKAKU_SCALE.spec = b.comment("Shukaku's size. 22 (default) = the giant, about 60 blocks tall; 6 or more is a giant (its own movement and attacks,",
                        "a boss bar); below 6 it is partner-sized (1.3 = about 3 blocks tall) and fights like the other beasts.")
                .defineInRange("shukakuSize", 22.0, 0.5, 40.0);
        b.pop();
        b.comment("Clan DNA implants and Hashirama cells (docs/WAVE_DNA.md). Days are in-game days (20 real minutes each).").push("dna");
        DNA_ENABLED.spec = b.comment("Whether ninjas can be harvested for DNA and samples or cells implanted at all.")
                .define("enabled", true);
        DNA_SPOIL_DAYS.spec = b.comment("An open sample (not in a sealed jar or the gene lab) spoils after this many in-game days.")
                .defineInRange("spoilDays", 3.0, 0.05, 1000.0);
        DNA_DROP_CHANCE.spec = b.comment("Chance a clan ninja's death drops a (less pure) DNA sample.")
                .defineInRange("dropChance", 0.05, 0.0, 1.0);
        DNA_REJECTION_BASE.spec = b.comment("Rejection chance of any implant before clans, purity, compatibility and medicine.")
                .defineInRange("rejectionBase", 0.15, 0.0, 1.0);
        DNA_REJECTION_PER_CLAN.spec = b.comment("Rejection chance added for every clan you already carry (your born clan counts).")
                .defineInRange("rejectionPerClan", 0.12, 0.0, 1.0);
        DNA_IMPURITY_WEIGHT.spec = b.comment("Rejection chance added by an impure sample: this x (1 - purity).")
                .defineInRange("impurityWeight", 0.5, 0.0, 2.0);
        DNA_MEDICAL_CUT.spec = b.comment("How much of the rejection chance perfect medical skill (100) removes (0.7 = 70%).")
                .defineInRange("medicalCut", 0.7, 0.0, 1.0);
        DNA_LAB_FACTOR.spec = b.comment("Rejection chance x this when the implant is done at the gene lab.")
                .defineInRange("labFactor", 0.75, 0.0, 1.0);
        DNA_HELPER_FACTOR.spec = b.comment("Rejection chance x this when a medic helps (a medic crew mate near you).")
                .defineInRange("helperFactor", 0.8, 0.0, 1.0);
        DNA_REJECTION_DAYS.spec = b.comment("How many in-game days a rejection weakens you.")
                .defineInRange("rejectionDays", 3.0, 0.0, 100.0);
        DNA_EXPRESSION_DAYS.spec = b.comment("In-game days for a new clan's perks to rise from 20% to 100%.")
                .defineInRange("expressionDays", 5.0, 0.0, 100.0);
        DNA_LOAD_THRESHOLD.spec = b.comment("Genetic load your body takes before it glitches (each implanted clan adds 1; medical skill adds up to 3).")
                .defineInRange("loadThreshold", 2.0, 0.0, 100.0);
        DNA_GLITCH_CHANCE.spec = b.comment("Chance per minute, per point of load over the threshold, of a glitch (stat flicker, chakra hiccup, rejection flare).")
                .defineInRange("glitchChance", 0.15, 0.0, 1.0);
        DNA_CLEAN_CHANCE.spec = b.comment("An implant done with rejection odds at or under this goes in clean: full strength at once, none of the clan's weaknesses, no genetic load (1 = every implant that takes is clean, 0 = none).")
                .defineInRange("cleanChance", 0.25, 0.0, 1.0);
        DNA_HEAT_PER_CLAN.spec = b.comment("Hunter heat per implanted clan (Hashirama cells add 10 more).")
                .defineInRange("heatPerClan", 4.0, 0.0, 50.0);
        HASHIRAMA_BASE_SURVIVAL.spec = b.comment("Chance anyone survives Hashirama cells before blood, vitality, medicine and the lab.")
                .defineInRange("hashiramaBaseSurvival", 0.08, 0.0, 1.0);
        HASHIRAMA_TAKEOVER_RATE.spec = b.comment("How fast the cells take over (points a minute out of 100) when you can't hold them at all.")
                .defineInRange("takeoverRate", 1.5, 0.0, 100.0);
        HASHIRAMA_TAKEOVER_HOLD.spec = b.comment("The average of chakra control and willpower that holds the cells back completely.")
                .defineInRange("takeoverHold", 80.0, 1.0, 10000.0);
        HASHIRAMA_LIMITER_DAYS.spec = b.comment("In-game days a limiter seal holds the cells.")
                .defineInRange("limiterDays", 7.0, 0.0, 1000.0);
        DNA_BLACK_MARKET_CHANCE.spec = b.comment("Chance per minute of night that a black-market dealer turns up near you.")
                .defineInRange("blackMarketChance", 0.01, 0.0, 1.0);
        b.pop();
        b.comment("Clan abilities (docs/CLANS.md).").push("clans");
        HYDRIFY_DRY_SHARE.spec = b.comment("NPC Hozuki away from water: this share of the full (wet) dodge chance.",
                        "0.6 (default) = about 45% dry against 75% wet, in the rain or near water. Players use the body-water meter instead.")
                .defineInRange("hydrifyDryShare", 0.6, 0.0, 1.0);
        HYDRIFY_CHAKRA_COST.spec = b.comment("Chakra each liquefied dodge costs an NPC Hozuki. Without it, the blow lands.")
                .defineInRange("hydrifyChakraCost", 2.0, 0.0, 100.0);
        BODY_WATER_PER_DODGE.spec = b.comment("Player Hozuki: body water (of 100) each liquefied dodge spends. Below this, no hydrification.")
                .defineInRange("bodyWaterPerDodge", 10.0, 0.0, 100.0);
        BODY_WATER_CHAKRA_COST.spec = b.comment("Player Hozuki: the little chakra each liquefied dodge costs on top of the water.")
                .defineInRange("bodyWaterChakraCost", 0.5, 0.0, 100.0);
        BODY_WATER_WET_BONUS.spec = b.comment("Player Hozuki: being wet (in water, rain or next to it) adds this to the meter's factor (1 = full chance).")
                .defineInRange("bodyWaterWetBonus", 0.5, 0.0, 1.0);
        BODY_WATER_BOTTLE.spec = b.comment("Player Hozuki: body water one drunk water bottle gives back.")
                .defineInRange("bodyWaterBottle", 40.0, 0.0, 100.0);
        BODY_WATER_SWIM.spec = b.comment("Player Hozuki: body water per second while swimming or standing in water.")
                .defineInRange("bodyWaterSwimPerSecond", 8.0, 0.0, 100.0);
        BODY_WATER_RAIN.spec = b.comment("Player Hozuki: body water per second while standing in the rain.")
                .defineInRange("bodyWaterRainPerSecond", 3.0, 0.0, 100.0);
        BODY_WATER_PASSIVE.spec = b.comment("Player Hozuki: body water per second anywhere else (0.25 = empty to full in under 7 minutes).")
                .defineInRange("bodyWaterPassivePerSecond", 0.25, 0.0, 100.0);
        b.pop();
        b.comment("Kamui: the Mangekyō that warps things into its own dimension (docs/WAVE_EYES.md).").push("kamui");
        KAMUI_TRAP_PLAYERS.spec = b.comment("Can Kamui pull other players into the dimension? Off: it only tears a piece off them.")
                .define("trapPlayers", true);
        KAMUI_PLAYER_RELEASE.spec = b.comment("A player held in someone's Kamui is let out after this many seconds (0 = only when released).")
                .defineInRange("playerReleaseSeconds", 180, 0, 3600);
        KAMUI_PHASE_DRAIN.spec = b.comment("Chakra per second while intangible (right eye). 0 = free.")
                .defineInRange("phaseDrainPerSecond", 0.6, 0.0, 100.0);
        KAMUI_INSIDE_DRAIN.spec = b.comment("Chakra per second a Kamui user pays to stay inside the dimension; at none left, they're pushed out.")
                .defineInRange("insideDrainPerSecond", 0.5, 0.0, 100.0);
        b.pop();
        b.comment("The Sharingan (docs/WAVE_SHARINGAN.md).").push("eyes");
        EYES_COPY_PLAYERS.spec = b.comment("Can a Sharingan copy jutsu from other players? Off: only from ninjas.")
                .define("copyPlayers", true);
        SUSANOO_BREAKS.spec = b.comment("When a Susanoo breaks the world: \"never\", \"whole\" (only once it stands on legs: it walks through trees and houses and its blade cuts the ground) or \"always\" (its overhead blow and arrows from the start). It grows back like any broken terrain.")
                .defineInList("susanooBreaks", "whole", java.util.List.of("never", "whole", "always"));
        AMATERASU_SPREADS.spec = b.comment("Do Amaterasu's black flames spread over blocks that burn: \"singleplayer\", \"always\" or \"never\".")
                .define("amaterasuSpreads", "singleplayer");
        KOTO_REST_DAYS.spec = b.comment("Days before Kotoamatsukami can be used again (365 = a Minecraft year).")
                .defineInRange("kotoamatsukamiRestDays", 365, 0, 100000);
        MASSACRE.spec = b.comment("Can the night the Uchiha end happen in this world? (from day 60 on, five days of signs first; clanlife/Massacre)")
                .define("uchihaMassacre", true);
        EYE_FEAR.spec = b.comment("Do ninja who see open rings, a Mangekyō or three tomoe run, freeze or speak of it (by how good they are)?")
                .define("fear", true);
        RINNE_NPCS.spec = b.comment("How many of a hundred elite (A-class) ninja have the Rinnegan. Three times as many of the S-class ones. 0: none.")
                .defineInRange("rinneganNinja", 0.6, 0.0, 100.0);
        RINNE_STRANGER.spec = b.comment("The chance (in a hundred) each day that a stranger with six bodies walks past somebody. 0: never.")
                .defineInRange("rinneganStranger", 1.0, 0.0, 100.0);
        RINNE_GATES.spec = b.comment("Do some villages shut their gates when somebody comes with open rings?")
                .define("villagesShutGates", true);
        RINNE_VISITORS.spec = b.comment("Do people come for somebody with a Rinnegan: challengers with a letter, somebody for their eyes at night, Madara once in a world?")
                .define("rinneganVisitors", true);
        RINNEGAN.spec = b.comment("Whose eyes may become a Rinnegan by waking: \"normal\" (anybody who has what it takes), \"one\" (only the first person in this world), \"off\" (nobody).")
                .defineInList("rinnegan", "normal", java.util.List.of("normal", "one", "off"));
        KOTO_PLAYERS.spec = b.comment("Can Kotoamatsukami plant a thought in other players? Off: they only see its feather.")
                .define("kotoamatsukamiOnPlayers", true);
        b.pop();
        b.comment("Your own body (docs/WAVE_CREATOR_SCREEN.md).").push("body");
        HEIGHT_MATTERS.spec = b.comment("Does height change more than how you look? Tall arms reach a little further, short legs are a little quicker.")
                .define("heightMatters", true);
        HAIR_GROWTH_DAYS.spec = b.comment("In-game days until your hair is one step longer. 0: it never grows.")
                .defineInRange("hairGrowthDays", 8, 0, 1000);
        b.pop();
        SPEC = b.build();
    }

    private NoirmConfig() {}

    private static <T> Value<T> value(String path, T fallback) {
        Value<T> v = new Value<>(path, fallback);
        ALL.add(v);
        return v;
    }

    /** Called once while the mod loads. */
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC, "noirm-common.toml");
    }

    /** Every option, in file order. */
    public static List<Value<?>> all() {
        return Collections.unmodifiableList(ALL);
    }

    /** Clears every test override. */
    public static void resetAll() {
        ALL.forEach(Value::reset);
    }

    // ---------------------------------------------------------------- helpers for the game code

    /** {@code amount} ryo after the reward multiplier (missions, bounties). */
    public static int ryoReward(int amount) {
        return (int) Math.round(amount * RYO_REWARDS.get());
    }

    public static float f(Value<Double> value) {
        return value.get().floatValue();
    }

    @SubscribeEvent
    public static void loaded(ModConfigEvent.Loading event) {
        read(event.getConfig());
    }

    @SubscribeEvent
    public static void reloaded(ModConfigEvent.Reloading event) {
        read(event.getConfig());
    }

    private static void read(ModConfig config) {
        if (config.getSpec() == SPEC) {
            ALL.forEach(Value::read);
        }
    }
}
