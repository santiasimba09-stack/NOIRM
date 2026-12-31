package com.noirm.world;

import com.noirm.jutsu.JutsuDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;

import java.util.Map;

/**
 * Posted (server side) when somebody uses one of the greatest arts, the few that shake a whole valley. Senrigan raises a pillar of chakra
 * over them that can be seen from kilometres away. Being in a mode is not enough; the art has to be used.
 */
public final class GreatPower extends LivingEvent {
    /** The jutsu that count, and how great each is (1 is a very great art). */
    private static final Map<String, Float> ARTS = Map.ofEntries(Map.entry("biju/tailed_beast_ball", 1.6f), Map.entry("raiton/kirin", 1.4f),
            Map.entry("doton/falling_mountain", 1.3f), Map.entry("mokuton/thousand_arm_colossus", 1.6f), Map.entry("mokuton/deep_forest_emergence", 1.1f),
            Map.entry("katon/majestic_destroyer_flame", 1f), Map.entry("katon/great_fire_annihilation", 1f), Map.entry("suiton/leviathan_maelstrom", 1.1f),
            Map.entry("futon/raging_tornado", 1f), Map.entry("jinton/particle_detachment", 1.2f), Map.entry("jinton/dust_cube", 1f),
            Map.entry("jiton/world_order", 1.1f), Map.entry("snake/eight_branches", 1.4f), Map.entry("yoton/volcanic_eruption", 1.2f),
            Map.entry("bakuton/final_art", 1.4f), Map.entry("ranton/hundred_bends", 1f), Map.entry("yin_yang/equilibrium_collapse", 1.3f),
            Map.entry("yin_yang/truth_seeking_orb", 1.1f), Map.entry("yin_yang/creation_rebirth", 1f), Map.entry("mangekyo/yasakani", 1.1f),
            Map.entry("mangekyo/yatagarasu", 1.2f), Map.entry("byakugan/high_sun", 1f), Map.entry("taijutsu/daytime_tiger", 1.3f));

    private final int colour;
    private final float power;

    public GreatPower(LivingEntity who, int colour, float power) {
        super(who);
        this.colour = colour;
        this.power = power;
    }

    public int colour() {
        return colour;
    }

    public float power() {
        return power;
    }

    /** The paths of the jutsu whose chakra stands on the horizon. */
    public static java.util.Set<String> arts() {
        return ARTS.keySet();
    }

    public static boolean isGreat(ResourceLocation jutsu) {
        return ARTS.containsKey(jutsu.getPath());
    }

    /** A jutsu was cast. */
    public static void cast(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        Float power = ARTS.get(id.getPath());
        if (power != null) {
            show(caster, def.nature().map(n -> com.noirm.vfx.Vfx.palette(n).mid()).orElse(0x7FB4FF), power);
        }
    }

    public static void show(LivingEntity who, int colour, float power) {
        if (who.level() instanceof ServerLevel) {
            MinecraftForge.EVENT_BUS.post(new GreatPower(who, colour & 0xFFFFFF, power));
        }
    }
}
