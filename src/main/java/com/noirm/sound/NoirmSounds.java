package com.noirm.sound;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * NOIRM's own sound effects. Every one is synthesised from scratch by {@code tools/soundgen/}
 * (no recorded audio), and listed with its files and subtitle in {@code assets/noirm/sounds.json}.
 * The full list, and where each plays, is in {@code docs/SOUND.md}.
 *
 * <p>Which slider controls what (vanilla's Music &amp; Sounds screen): jutsu, combat and weapons use
 * <b>Players</b> (or <b>Hostile Creatures</b> when an NPC makes them), the UI uses <b>Master</b>,
 * the village and sanctuary ambience uses <b>Ambient/Environment</b>.
 *
 * <p>How far a sound carries is set per file in sounds.json ({@code attenuation_distance}): jutsu
 * 32 blocks, explosions 48, S-rank moments 64; hits and seals keep vanilla's 16.
 */
public final class NoirmSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Noirm.MOD_ID);
    private static final Map<String, RegistryObject<SoundEvent>> ALL = new LinkedHashMap<>();

    // Hand seals and chakra
    public static final RegistryObject<SoundEvent> SEAL_CLAP = register("seal.clap");
    public static final RegistryObject<SoundEvent> SEAL_COMPLETE = register("seal.complete");
    public static final RegistryObject<SoundEvent> CHAKRA_CHARGE = register("chakra.charge");
    public static final RegistryObject<SoundEvent> CHAKRA_RELEASE = register("chakra.release");
    // Combat
    public static final RegistryObject<SoundEvent> HIT_LIGHT = register("combat.hit_light");
    public static final RegistryObject<SoundEvent> HIT_HEAVY = register("combat.hit_heavy");
    public static final RegistryObject<SoundEvent> GUARD = register("combat.guard");
    public static final RegistryObject<SoundEvent> PARRY = register("combat.parry");
    public static final RegistryObject<SoundEvent> JUST_FRAME = register("combat.just_frame");
    public static final RegistryObject<SoundEvent> POSTURE_BREAK = register("combat.posture_break");
    public static final RegistryObject<SoundEvent> SWING_LIGHT = register("combat.swing_light");
    public static final RegistryObject<SoundEvent> SWING_HEAVY = register("combat.swing_heavy");
    public static final RegistryObject<SoundEvent> BODY_THUD = register("combat.body_thud");
    public static final RegistryObject<SoundEvent> WALL_SPLAT = register("combat.wall_splat");
    // Weapons
    public static final RegistryObject<SoundEvent> THROW = register("weapon.throw");
    public static final RegistryObject<SoundEvent> WEAPON_IMPACT = register("weapon.impact");
    public static final RegistryObject<SoundEvent> BLADE_CLASH = register("weapon.clash");
    public static final RegistryObject<SoundEvent> WEAPON_DRAW = register("weapon.draw");
    public static final RegistryObject<SoundEvent> WEAPON_SHEATHE = register("weapon.sheathe");
    public static final RegistryObject<SoundEvent> WEAPON_DRAW_BIG = register("weapon.draw_big");
    public static final RegistryObject<SoundEvent> WEAPON_SWING_BLADE = register("weapon.swing_blade");
    public static final RegistryObject<SoundEvent> WEAPON_SWING_BIG = register("weapon.swing_big");
    public static final RegistryObject<SoundEvent> WEAPON_SWING_POLE = register("weapon.swing_pole");
    public static final RegistryObject<SoundEvent> WEAPON_SWING_CHAIN = register("weapon.swing_chain");
    public static final RegistryObject<SoundEvent> WEAPON_CUT = register("weapon.cut");
    public static final RegistryObject<SoundEvent> WEAPON_CUT_DEEP = register("weapon.cut_deep");
    public static final RegistryObject<SoundEvent> WEAPON_HIT_BIG = register("weapon.hit_big");
    public static final RegistryObject<SoundEvent> WEAPON_HIT_WOOD = register("weapon.hit_wood");
    public static final RegistryObject<SoundEvent> WEAPON_STAB = register("weapon.stab");
    public static final RegistryObject<SoundEvent> WEAPON_FAN_GUST = register("weapon.fan_gust");
    public static final RegistryObject<SoundEvent> WEAPON_BOW = register("weapon.bow");
    public static final RegistryObject<SoundEvent> WEAPON_GUN = register("weapon.gun");
    public static final RegistryObject<SoundEvent> WEAPON_SMOKE = register("weapon.smoke");
    public static final RegistryObject<SoundEvent> WEAPON_FLASH = register("weapon.flash");
    public static final RegistryObject<SoundEvent> WEAPON_BELL = register("weapon.bell");
    public static final RegistryObject<SoundEvent> WEAPON_FORGE = register("weapon.forge");
    public static final RegistryObject<SoundEvent> WEAPON_QUENCH = register("weapon.quench");
    public static final RegistryObject<SoundEvent> WEAPON_SHARK_PURR = register("weapon.shark_purr");
    public static final RegistryObject<SoundEvent> WEAPON_SHARK_GROWL = register("weapon.shark_growl");
    public static final RegistryObject<SoundEvent> WEAPON_SHARK_EAT = register("weapon.shark_eat");
    // Natures
    public static final RegistryObject<SoundEvent> FIRE_ROAR = register("nature.fire_roar");
    public static final RegistryObject<SoundEvent> FIRE_CRACKLE = register("nature.fire_crackle");
    public static final RegistryObject<SoundEvent> FIRE_BURST = register("nature.fire_burst");
    public static final RegistryObject<SoundEvent> WATER_SURGE = register("nature.water_surge");
    public static final RegistryObject<SoundEvent> WATER_SPLASH = register("nature.water_splash");
    public static final RegistryObject<SoundEvent> LIGHTNING_CRACKLE = register("nature.lightning_crackle");
    public static final RegistryObject<SoundEvent> LIGHTNING_SNAP = register("nature.lightning_snap");
    public static final RegistryObject<SoundEvent> WIND_GUST = register("nature.wind_gust");
    public static final RegistryObject<SoundEvent> WIND_WHISTLE = register("nature.wind_whistle");
    public static final RegistryObject<SoundEvent> EARTH_RUMBLE = register("nature.earth_rumble");
    public static final RegistryObject<SoundEvent> EARTH_CRACK = register("nature.earth_crack");
    public static final RegistryObject<SoundEvent> ICE_SHATTER = register("nature.ice_shatter");
    public static final RegistryObject<SoundEvent> LAVA_HISS = register("nature.lava_hiss");
    public static final RegistryObject<SoundEvent> BOIL_STEAM = register("nature.boil_steam");
    public static final RegistryObject<SoundEvent> STORM_HUM = register("nature.storm_hum");
    public static final RegistryObject<SoundEvent> EXPLOSION_BOOM = register("nature.explosion_boom");
    public static final RegistryObject<SoundEvent> SCORCH_SIZZLE = register("nature.scorch_sizzle");
    public static final RegistryObject<SoundEvent> DUST_HUM = register("nature.dust_hum");
    public static final RegistryObject<SoundEvent> MAGNET_HISS = register("nature.magnet_hiss");
    public static final RegistryObject<SoundEvent> WOOD_CREAK = register("nature.wood_creak");
    public static final RegistryObject<SoundEvent> WOOD_BURST = register("nature.wood_burst");
    public static final RegistryObject<SoundEvent> YIN_SWELL = register("nature.yin_swell");
    public static final RegistryObject<SoundEvent> YANG_SWELL = register("nature.yang_swell");
    public static final RegistryObject<SoundEvent> MEDICAL_CHIME = register("nature.medical_chime");
    // Big moments
    public static final RegistryObject<SoundEvent> BIG_IMPACT = register("big.impact");
    public static final RegistryObject<SoundEvent> GENJUTSU = register("big.genjutsu");
    public static final RegistryObject<SoundEvent> CLOAK = register("big.cloak");
    public static final RegistryObject<SoundEvent> SHARINGAN = register("big.sharingan");
    // The eyes and Susanoo (docs/WAVE_MANGEKYO.md)
    public static final RegistryObject<SoundEvent> EYE_OPEN = register("eye.open");
    public static final RegistryObject<SoundEvent> EYE_CLOSE = register("eye.close");
    public static final RegistryObject<SoundEvent> EYE_MANGEKYO = register("eye.mangekyo");
    public static final RegistryObject<SoundEvent> EYE_BLACK_FIRE = register("eye.black_fire");
    public static final RegistryObject<SoundEvent> EYE_CLOCK = register("eye.clock");
    public static final RegistryObject<SoundEvent> EYE_CORD = register("eye.cord");
    public static final RegistryObject<SoundEvent> EYE_GRAVITY = register("eye.gravity");
    // the Rinnegan (docs/WAVE_RINNEGAN.md)
    // the character creator
    public static final RegistryObject<SoundEvent> CREATOR_MUSIC = register("creator.music");
    public static final RegistryObject<SoundEvent> CREATOR_BRUSH = register("creator.brush");
    public static final RegistryObject<SoundEvent> CREATOR_PAGE = register("creator.page");
    public static final RegistryObject<SoundEvent> CREATOR_TICK = register("creator.tick");
    public static final RegistryObject<SoundEvent> CREATOR_STAMP = register("creator.stamp");
    public static final RegistryObject<SoundEvent> CREATOR_COMMON = register("creator.common");
    public static final RegistryObject<SoundEvent> CREATOR_RARE = register("creator.rare");
    public static final RegistryObject<SoundEvent> CREATOR_EPIC = register("creator.epic");
    public static final RegistryObject<SoundEvent> CREATOR_LEGEND = register("creator.legend");
    public static final RegistryObject<SoundEvent> CREATOR_CARD = register("creator.card");
    public static final RegistryObject<SoundEvent> CREATOR_SNIP = register("creator.snip");
    public static final RegistryObject<SoundEvent> CREATOR_WAKE = register("creator.wake");

    public static final RegistryObject<SoundEvent> RINNE_DROP = register("rinne.drop");
    public static final RegistryObject<SoundEvent> RINNE_BOWL = register("rinne.bowl");
    public static final RegistryObject<SoundEvent> RINNE_OPEN = register("rinne.open");
    public static final RegistryObject<SoundEvent> RINNE_TURN = register("rinne.turn");
    public static final RegistryObject<SoundEvent> RINNE_PUSH = register("rinne.push");
    public static final RegistryObject<SoundEvent> RINNE_GREAT_PUSH = register("rinne.great_push");
    public static final RegistryObject<SoundEvent> RINNE_PULL = register("rinne.pull");
    public static final RegistryObject<SoundEvent> RINNE_MOON = register("rinne.moon");
    public static final RegistryObject<SoundEvent> RINNE_TRADE = register("rinne.trade");
    public static final RegistryObject<SoundEvent> RINNE_SWALLOW = register("rinne.swallow");
    public static final RegistryObject<SoundEvent> RINNE_GIVE = register("rinne.give");
    public static final RegistryObject<SoundEvent> RINNE_DOOR = register("rinne.door");
    public static final RegistryObject<SoundEvent> RINNE_DOOR_LOOP = register("rinne.door_loop");
    public static final RegistryObject<SoundEvent> RINNE_DOOR_THROUGH = register("rinne.door_through");
    public static final RegistryObject<SoundEvent> RINNE_DOOR_SHUT = register("rinne.door_shut");
    public static final RegistryObject<SoundEvent> RINNE_ARMS_OUT = register("rinne.arms_out");
    public static final RegistryObject<SoundEvent> RINNE_ARMS_IN = register("rinne.arms_in");
    public static final RegistryObject<SoundEvent> RINNE_ARM_HIT = register("rinne.arm_hit");
    public static final RegistryObject<SoundEvent> RINNE_ARM_CATCH = register("rinne.arm_catch");
    public static final RegistryObject<SoundEvent> RINNE_ARM_BREAK = register("rinne.arm_break");
    public static final RegistryObject<SoundEvent> RINNE_CANNON_CHARGE = register("rinne.cannon_charge");
    public static final RegistryObject<SoundEvent> RINNE_CANNON_SHOT = register("rinne.cannon_shot");
    public static final RegistryObject<SoundEvent> RINNE_CANNON_BEAM = register("rinne.cannon_beam");
    public static final RegistryObject<SoundEvent> RINNE_BEAST_CALL = register("rinne.beast_call");
    public static final RegistryObject<SoundEvent> RINNE_BEAST_VOICE = register("rinne.beast_voice");
    public static final RegistryObject<SoundEvent> RINNE_BEAST_SPLIT = register("rinne.beast_split");
    public static final RegistryObject<SoundEvent> RINNE_BRUSH = register("rinne.brush");
    public static final RegistryObject<SoundEvent> RINNE_HEART = register("rinne.heart");
    public static final RegistryObject<SoundEvent> RINNE_SOUL = register("rinne.soul");
    public static final RegistryObject<SoundEvent> RINNE_DRUM = register("rinne.drum");
    public static final RegistryObject<SoundEvent> RINNE_DRUM_SMALL = register("rinne.drum_small");
    public static final RegistryObject<SoundEvent> RINNE_VOICE = register("rinne.voice");
    public static final RegistryObject<SoundEvent> RINNE_BELL_STRIKE = register("rinne.bell_strike");
    public static final RegistryObject<SoundEvent> RINNE_BELL_LOWER = register("rinne.bell_lower");
    public static final RegistryObject<SoundEvent> RINNE_BELL_BREAK = register("rinne.bell_break");
    public static final RegistryObject<SoundEvent> RINNE_BELL_MEND = register("rinne.bell_mend");
    public static final RegistryObject<SoundEvent> RINNE_ROD = register("rinne.rod");
    public static final RegistryObject<SoundEvent> RINNE_BODIES = register("rinne.bodies");
    public static final RegistryObject<SoundEvent> RINNE_HUSK = register("rinne.husk");
    public static final RegistryObject<SoundEvent> RINNE_HUSK_STEP = register("rinne.husk_step");
    public static final RegistryObject<SoundEvent> RINNE_RETURN = register("rinne.return");
    public static final RegistryObject<SoundEvent> RINNE_UNSEEN = register("rinne.unseen");
    public static final RegistryObject<SoundEvent> RINNE_SHADES = register("rinne.shades");
    public static final RegistryObject<SoundEvent> RINNE_STAR_TONE = register("rinne.star_tone");
    public static final RegistryObject<SoundEvent> RINNE_STAR_BLAST = register("rinne.star_blast");
    public static final RegistryObject<SoundEvent> SUSANOO_RAISE = register("susanoo.raise");
    public static final RegistryObject<SoundEvent> SUSANOO_GROW = register("susanoo.grow");
    public static final RegistryObject<SoundEvent> SUSANOO_SWING = register("susanoo.swing");
    public static final RegistryObject<SoundEvent> SUSANOO_HIT = register("susanoo.hit");
    public static final RegistryObject<SoundEvent> SUSANOO_BREAK = register("susanoo.break");
    public static final RegistryObject<SoundEvent> SUSANOO_CLASH = register("susanoo.clash");
    // Space-time (Flying Raijin, Body Flicker) and genjutsu scenes
    public static final RegistryObject<SoundEvent> HIRAISHIN = register("space.hiraishin");
    public static final RegistryObject<SoundEvent> HIRAISHIN_MARK = register("space.mark");
    public static final RegistryObject<SoundEvent> FLICKER = register("space.flicker");
    public static final RegistryObject<SoundEvent> GENJUTSU_HEARTBEAT = register("genjutsu.heartbeat");
    public static final RegistryObject<SoundEvent> GENJUTSU_WHISPERS = register("genjutsu.whispers");
    public static final RegistryObject<SoundEvent> GENJUTSU_CROWS = register("genjutsu.crows");
    public static final RegistryObject<SoundEvent> GENJUTSU_SHATTER = register("genjutsu.shatter");
    public static final RegistryObject<SoundEvent> GENJUTSU_DRONE = register("genjutsu.drone");
    // UI
    public static final RegistryObject<SoundEvent> UI_OPEN = register("ui.open");
    public static final RegistryObject<SoundEvent> UI_CLOSE = register("ui.close");
    /** One syllable of nobody's language, for the talk box (each person at their own pitch). */
    public static final RegistryObject<SoundEvent> TALK_MURMUR = register("talk.murmur");
    public static final RegistryObject<SoundEvent> UI_HOVER = register("ui.hover");
    public static final RegistryObject<SoundEvent> UI_CLICK = register("ui.click");
    public static final RegistryObject<SoundEvent> UI_TAB = register("ui.tab");
    public static final RegistryObject<SoundEvent> RANK_UP = register("ui.rank_up");
    public static final RegistryObject<SoundEvent> MISSION_COMPLETE = register("ui.mission_complete");
    // Ambience (client-side loops, see com.noirm.client.AmbienceLoops)
    public static final RegistryObject<SoundEvent> AMBIENT_VILLAGE = register("ambient.village");
    public static final RegistryObject<SoundEvent> AMBIENT_SANCTUARY = register("ambient.sanctuary");
    // Aburame insects (docs/ABURAME.md): the swarm's rasping hum (two sizes, loops), the cling itch, a burst, a recall
    public static final RegistryObject<SoundEvent> INSECT_HUM_SMALL = register("insect.hum_small");
    public static final RegistryObject<SoundEvent> INSECT_HUM_LARGE = register("insect.hum_large");
    public static final RegistryObject<SoundEvent> INSECT_ITCH = register("insect.itch");
    public static final RegistryObject<SoundEvent> INSECT_BURST = register("insect.burst");
    public static final RegistryObject<SoundEvent> INSECT_RECALL = register("insect.recall");
    /** World news popups (docs/WAVE_UNIQUE.md): the regional scroll and the world drum. */
    public static final RegistryObject<SoundEvent> NEWS_SCROLL = register("news.scroll");
    public static final RegistryObject<SoundEvent> NEWS_DRUM = register("news.drum");
    public static final RegistryObject<SoundEvent> NEWS_BIRD_CRY = register("news.bird_cry");
    public static final RegistryObject<SoundEvent> NEWS_BIRD_WINGS = register("news.bird_wings");
    /** Hits that land (docs/WAVE_UNIQUE_RUNS.md wave 2): the echo, the ground giving, the impact frame, power moments. */
    public static final RegistryObject<SoundEvent> IMPACT_ECHO = register("impact.echo");
    public static final RegistryObject<SoundEvent> IMPACT_GROUND = register("impact.ground");
    public static final RegistryObject<SoundEvent> IMPACT_FRAME = register("impact.frame");
    public static final RegistryObject<SoundEvent> POWER_RISE = register("power.rise");
    public static final RegistryObject<SoundEvent> POWER_BURST = register("power.burst");
    public static final RegistryObject<SoundEvent> POWER_EXHALE = register("power.exhale");

    /** The Gentle Fist (docs/WAVE_BOTH_EYES.md): dull thuds and low pulses, never metal. */
    public static final RegistryObject<SoundEvent> PALM = register("fist.palm");
    public static final RegistryObject<SoundEvent> PALM_HEAVY = register("fist.palm_heavy");
    public static final RegistryObject<SoundEvent> GATE_SHUT = register("fist.gate_shut");
    /** The caged bird: the seal on a branch forehead closes, and (once, for good) comes off. */
    public static final RegistryObject<SoundEvent> SEAL_CLOSES = register("eye.seal_closes");
    public static final RegistryObject<SoundEvent> SEAL_OPENS = register("eye.seal_opens");
    public static final RegistryObject<SoundEvent> LAST_POINT = register("fist.last_point");
    public static final RegistryObject<SoundEvent> TRIGRAM_FULL = register("fist.trigram_full");
    public static final RegistryObject<SoundEvent> FIELD = register("fist.field");
    public static final RegistryObject<SoundEvent> ROTATION = register("fist.rotation");
    public static final RegistryObject<SoundEvent> BLADES = register("fist.blades");
    public static final RegistryObject<SoundEvent> LIONS = register("fist.lions");
    public static final RegistryObject<SoundEvent> LION_BITE = register("fist.lion_bite");
    public static final RegistryObject<SoundEvent> GENTLE_GATE = register("fist.gentle_gate");
    public static final RegistryObject<SoundEvent> SUN_WAKES = register("eye.sun_wakes");

    /** What a jutsu of some nature is doing: being cast, landing, or held (a sustained sound). */
    public enum Kind { CAST, IMPACT, SUSTAIN }

    private NoirmSounds() {}

    private static RegistryObject<SoundEvent> register(String id) {
        RegistryObject<SoundEvent> sound = SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(Noirm.id(id)));
        ALL.put(id, sound);
        return sound;
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    /** Every NOIRM sound by its id ("combat.hit_light"…), in sounds.json order. */
    public static Map<String, RegistryObject<SoundEvent>> all() {
        return Collections.unmodifiableMap(ALL);
    }

    /**
     * The one place that picks a nature's sound. {@code null} (no nature: plain chakra) gives the
     * chakra release.
     */
    public static SoundEvent forNature(Nature nature, Kind kind) {
        return natureSound(nature, kind).get();
    }

    public static RegistryObject<SoundEvent> natureSound(Nature nature, Kind kind) {
        if (nature == null) {
            return kind == Kind.SUSTAIN ? CHAKRA_CHARGE : CHAKRA_RELEASE;
        }
        return switch (nature) {
            case FIRE -> kind == Kind.CAST ? FIRE_ROAR : kind == Kind.IMPACT ? FIRE_BURST : FIRE_CRACKLE;
            case WATER -> kind == Kind.IMPACT ? WATER_SPLASH : WATER_SURGE;
            case WIND -> kind == Kind.CAST ? WIND_WHISTLE : WIND_GUST;
            case EARTH -> kind == Kind.IMPACT ? EARTH_CRACK : EARTH_RUMBLE;
            case LIGHTNING -> kind == Kind.SUSTAIN ? LIGHTNING_CRACKLE : LIGHTNING_SNAP;
            case WOOD -> kind == Kind.SUSTAIN ? WOOD_CREAK : WOOD_BURST;
            case ICE -> ICE_SHATTER;
            case LAVA -> kind == Kind.IMPACT ? FIRE_BURST : LAVA_HISS;
            case STORM -> kind == Kind.IMPACT ? LIGHTNING_SNAP : STORM_HUM;
            case BOIL -> BOIL_STEAM;
            case EXPLOSION -> kind == Kind.SUSTAIN ? LIGHTNING_CRACKLE : EXPLOSION_BOOM;
            case MAGNET -> MAGNET_HISS;
            case SCORCH -> kind == Kind.IMPACT ? FIRE_BURST : SCORCH_SIZZLE;
            case DUST -> DUST_HUM;
            case YIN -> YIN_SWELL;
            case YANG -> YANG_SWELL;
            case YIN_YANG -> kind == Kind.IMPACT ? YIN_SWELL : YANG_SWELL;
        };
    }

    /** Plays a NOIRM sound at an entity for everyone near (server side), with a little pitch life. */
    public static void play(Entity at, RegistryObject<SoundEvent> sound, SoundSource source, float volume, float pitch) {
        Level level = at.level();
        float jitter = 1f + (level.random.nextFloat() - 0.5f) * 0.08f;
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound.get(), source, volume, pitch * jitter);
    }
}
