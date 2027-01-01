package com.noirm.jutsu;

import com.noirm.data.BodyMaps;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.Set;

/**
 * What knowing a jutsu well is worth (0.67.0). Every star has a name and gives something you feel: 1 Practised (quicker seals), 2 Steady (a light
 * hit no longer shakes the seals), 3 Own (it takes more chakra), 4 Swift (half the seals), 5 Master (barely a seal, your own colour on its edges,
 * and more chakra again). A cast teaches a little, landing it on somebody who fights back teaches three times that, more if they are stronger.
 *
 * <p>Great jutsu (B rank and up, {@link #POURS}) can be held after the seals: chakra keeps going in, and it comes out up to twice as big. How much
 * goes in is up to your pool and your mastery.
 */
public final class Mastery {
    public static final int PRACTISED = 1, STEADY = 2, OWN = 3, SWIFT = 4, MASTER = 5;
    private static final float[] SEALS = {1f, 0.85f, 0.8f, 0.7f, 0.5f, 0.3f};
    /** Landing it (once a cast), against somebody stronger, and ending the fight with it. */
    public static final int LANDED = 2, STRONGER = 2, FINISHED = 3;
    private static final int LANDS_WITHIN = 160;

    /** Growing: at least a quarter more for anybody, the rest by the pool ({@link #POOL_FULL} reserves for all of it) and by mastery. */
    public static final float LEAST = 0.25f, BY_POOL = 0.5f, BY_OWN = 0.1f, BY_MASTER = 0.15f;
    public static final float POOL_FULL = 100f;
    /** Ticks to put a whole second jutsu's worth in, and what that costs, in the jutsu's own cost. */
    public static final int POUR_TICKS = 50, HOLD_TICKS = 60;
    public static final float POUR_COST = 1.25f;
    private static final Set<String> POURS = Set.of("projectile", "beast", "wave", "burst", "cloud", "pillar", "wall", "rampart", "beam", "strike", "dome", "deep_forest",
            "needle_rain", "nova", "rain", "rock_hounds", "chain", "geyser", "ash_cloud", "wood_dragon", "storm_tide", "bending_laser", "wind_crescent", "detach_cube",
            "pressure_dome", "sand_arm", "steam_mummify", "falling_mountain", "phoenix", "net", "running_fire", "encampment", "spiral", "rolling_blast", "hidden_mist", "pressure",
            "dust_cloud", "sickle_weasel", "murder", "kirin", "false_darkness", "earth_fist", "mud_swamp", "prison_dome", "opening_earth", "sandwich",
            "ice_wall", "magma_wall", "wood_binding", "wood_spears", "great_forest", "wooden_hands", "pillar_prison", "flowering_trees", "ice_lance", "ice_prison", "ice_whale", "molten_fists", "laser_circus", "storm_hounds", "landmine", "clay_spiders", "great_sun", "dust_cube", "dust_ray", "dust_grains", "sand_bind", "iron_gathering", "chains", "chain_lances", "chain_cage", "great_barrier", "frost_field", "storm_cloud", "volcano", "quicklime", "tornado");

    private record Last(ResourceLocation id, long at) {}

    private static final Map<LivingEntity, Last> LAST = BodyMaps.weak();

    private Mastery() {}

    public static int level(LivingEntity caster, ResourceLocation id) {
        if (caster instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.jutsu().masteryLevel(id)).orElse(0);
        }
        return caster instanceof com.noirm.entity.SparringNinja ninja ? ninja.jutsuMastery(id) : 0;
    }

    public static float seals(int level) {
        return SEALS[Math.max(0, Math.min(level, SEALS.length - 1))];
    }

    static int seals(LivingEntity caster, ResourceLocation id, int ticks) {
        return ticks <= 0 ? ticks : Math.max(2, Math.round(ticks * seals(level(caster, id))));
    }

    /** The name of a level: "Practised", "Master". */
    public static Component name(int level) {
        return Component.translatable("noirm.mastery." + Math.min(level, MASTER));
    }

    // ---------------------------------------------------------------- pouring more in

    public static boolean pours(JutsuDefinition def) {
        return POURS.contains(def.behavior()) && !def.quick() && !def.isAburame() && !def.chakraFree() && great(def);
    }

    public static boolean great(JutsuDefinition def) {
        return "B".equals(def.rank()) || "A".equals(def.rank()) || "S".equals(def.rank());
    }

    /** How big this caster can make it, 1.25 to 2. */
    public static float limit(LivingEntity caster, int level) {
        return limit(reserves(caster), level);
    }

    public static float limit(float reserves, int level) {
        float pool = Math.max(0f, Math.min(1f, (reserves - ShinobiData.DEFAULT_STAT) / (POOL_FULL - ShinobiData.DEFAULT_STAT)));
        return Math.min(2f, 1f + LEAST + BY_POOL * pool + (level >= OWN ? BY_OWN : 0f) + (level >= MASTER ? BY_MASTER : 0f));
    }

    public static float reserves(LivingEntity caster) {
        if (caster instanceof Player player) {
            return ShinobiCapability.get(player).map(ShinobiData::getReserves).orElse(ShinobiData.DEFAULT_STAT);
        }
        return caster instanceof com.noirm.combat.CombatStats stats ? stats.combatReserves() : ShinobiData.DEFAULT_STAT;
    }

    // ---------------------------------------------------------------- learning by using it well

    static void cast(LivingEntity caster, ResourceLocation id) {
        LAST.put(caster, new Last(id, caster.level().getGameTime()));
    }

    /** {@code caster}'s jutsu hurt {@code victim}: the first time each cast it counts for its mastery. */
    public static void landed(LivingEntity caster, LivingEntity victim, boolean died) {
        Last last = LAST.get(caster);
        if (last == null || !(caster instanceof Player player) || caster.level().getGameTime() - last.at > LANDS_WITHIN || !fights(victim)) {
            return;
        }
        LAST.remove(caster);
        ShinobiCapability.get(player).ifPresent(data -> {
            int before = data.jutsu().masteryLevel(last.id);
            boolean stronger = reserves(victim) > data.getReserves() * 1.15f;
            data.jutsu().addXp(last.id, LANDED + (stronger ? STRONGER : 0) + (died ? FINISHED : 0));
            grown(player, data, last.id, before);
        });
    }

    private static boolean fights(LivingEntity victim) {
        return victim instanceof Player || victim instanceof com.noirm.combat.CombatStats || victim instanceof net.minecraft.world.entity.monster.Enemy
                || victim instanceof Mob mob && mob.getTarget() != null;
    }

    /** After XP: a new star says its name and what it gives, and may open the next jutsu. */
    static void grown(Player player, ShinobiData data, ResourceLocation id, int before) {
        int now = data.jutsu().masteryLevel(id);
        if (now <= before) {
            return;
        }
        com.noirm.training.Skills.grant(player, com.noirm.training.Skills.Skill.INTELLIGENCE, 12f);
        com.noirm.clan.NatureSystem.checkMasteryUnlocks(player, data, id, true); // Reserves gate (playthrough)
        player.displayClientMessage(Component.translatable("message.noirm.jutsu.mastery", com.noirm.dojutsu.Sharingan.jutsuName(id), name(now),
                Component.translatable("noirm.mastery." + Math.min(now, MASTER) + ".gives")).withStyle(net.minecraft.ChatFormatting.GOLD), false);
        data.markPowersDirty();
    }
}
