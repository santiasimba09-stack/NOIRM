package com.noirm.traits;

import com.noirm.clan.Nature;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuProjectile;
import com.noirm.jutsu.ModeSystem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The element of a hit, for the clan weaknesses (clan revision): lightning breaks a Hōzuki's liquid body, wind
 * scatters an Iburi's smoke. A hit is lightning or wind when it is a vanilla lightning bolt, a jutsu projectile of
 * that nature, a jutsu landing while its caster is casting one of that nature (direct and area jutsu), or a blow
 * from someone wearing a mode of that nature (lightning armour).
 */
public final class HitNature {
    /** The natures of the jutsu being cast right now (JutsuCaster pushes and pops around a behaviour). */
    private static final Deque<Nature> CASTING = new ArrayDeque<>();

    private HitNature() {}

    /** JutsuCaster: a behaviour of this nature starts running. */
    public static void push(Nature nature) {
        CASTING.push(nature == null ? Nature.YIN_YANG : nature); // YIN_YANG stands for "no element" here
    }

    /** JutsuCaster: the behaviour finished. */
    public static void pop() {
        CASTING.poll();
    }

    /** The element of {@code source}, or null if it has none we care about. */
    public static Nature of(DamageSource source) {
        if (source.is(DamageTypeTags.IS_LIGHTNING)) {
            return Nature.LIGHTNING;
        }
        if (source.getDirectEntity() instanceof JutsuProjectile projectile && projectile.nature() != null) {
            return projectile.nature();
        }
        Nature casting = CASTING.peek();
        if (casting != null && casting != Nature.YIN_YANG) {
            return casting;
        }
        if (source.getEntity() instanceof LivingEntity attacker) {
            ResourceLocation mode = ModeSystem.activeMode(attacker);
            JutsuDefinition def = mode == null ? null : JutsuData.get(mode);
            if (def != null) {
                return def.nature().orElse(null);
            }
        }
        return null;
    }

    /** Lightning, or Storm (water and lightning). */
    public static boolean isLightning(Nature nature) {
        return nature == Nature.LIGHTNING || nature == Nature.STORM;
    }

    /** Wind, or the wind-led fusions that scatter smoke (Scorch, Dust, Magnet don't: they are heat, matter, metal). */
    public static boolean isWind(Nature nature) {
        return nature == Nature.WIND;
    }
}
