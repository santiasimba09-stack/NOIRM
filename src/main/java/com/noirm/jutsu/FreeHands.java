package com.noirm.jutsu;

import com.noirm.training.Skills;
import com.noirm.weapon.Moveset;
import com.noirm.weapon.WeaponMoves;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Seals with a weapon in the other hand (0.65.0). With enough skill in hand seals for the jutsu's rank
 * ({@link Skills#oneHandNeed}) one hand is enough and the blade stays out; without it the weapon goes to its place on
 * the body first, which costs a moment. Nothing is ever refused. Knives, claws and empty hands are never in the way.
 */
public final class FreeHands {
    /** The one-handed seals' animation. */
    public static final ResourceLocation ONE_HAND = com.noirm.Noirm.id("cast_seals_one");

    private FreeHands() {}

    /** A weapon that fills a hand. */
    public static boolean full(LivingEntity caster) {
        Moveset held = WeaponMoves.movesetOf(caster);
        return held != null && held != Moveset.KUNAI && held != Moveset.CLAWS && held != Moveset.TANTO;
    }

    public static boolean oneHanded(LivingEntity caster, JutsuDefinition def) {
        return full(caster) && Skills.oneHanded(caster, def);
    }

    /** The seal phase with these hands: quicker with skill, and a moment more to put a weapon away. */
    static int ticks(LivingEntity caster, JutsuDefinition def, int ticks) {
        if (ticks <= 0) {
            return ticks;
        }
        int own = Skills.sealTicks(caster, ticks);
        return full(caster) && !Skills.oneHanded(caster, def) ? own + Skills.STOW_TICKS : own;
    }

    /** A cast teaches the art it belongs to, and its seals the hands. */
    static void trained(Player player, ResourceLocation id, JutsuDefinition def) {
        if (player.level().isClientSide() || def.chakraCost() <= 0f) {
            return;
        }
        boolean genjutsu = com.noirm.traits.Perks.GENJUTSU_BEHAVIORS.contains(def.behavior());
        Skills.practise(player, genjutsu ? Skills.Skill.GENJUTSU : Skills.Skill.NINJUTSU, 2f + Math.min(6f, def.chakraCost() / 12f));
        if (JutsuCaster.sealPhaseTicks(id, def) > 0) {
            Skills.practise(player, Skills.Skill.SEALS, 1f + JutsuSeals.get(id).seals().size() * 0.35f);
        }
    }
}
