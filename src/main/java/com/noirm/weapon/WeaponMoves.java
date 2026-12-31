package com.noirm.weapon;

import com.noirm.combat.CombatData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;

/**
 * Which weapon moveset an item gives (common code: the server picks moves with it, the client
 * picks the stance with it).
 */
public final class WeaponMoves {
    private WeaponMoves() {}

    /** An item that brings its own moveset. */
    public interface Armed {
        Moveset moveset();
    }

    /** The moveset {@code stack} fights with, or null for none (fists, blocks, food…). */
    public static Moveset movesetFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof Armed armed) {
            return armed.moveset();
        }
        if (stack.getItem() instanceof SwordItem) {
            return Moveset.SWORD;
        }
        return null;
    }

    /** Strength from which one hand is enough for a katana, for a spear or staff, and for a great blade. */
    public static final float KATANA_ONE_HAND = 40f, GREAT_ONE_HAND = 110f;

    /**
     * How {@code entity} fights with what is in both hands: two blades at once are a style of their own ({@link Moveset#TWIN}),
     * if the arms are strong enough for each; otherwise the main hand decides.
     */
    public static Moveset movesetOf(LivingEntity entity) {
        Moveset main = movesetFor(entity.getMainHandItem());
        if (main == null || entity.getOffhandItem().isEmpty()) {
            return main;
        }
        return oneHand(entity, main) && oneHand(entity, movesetFor(entity.getOffhandItem())) ? Moveset.TWIN : main;
    }

    /** True if {@code entity} can swing a weapon of this kind with one arm, beside another. */
    public static boolean oneHand(LivingEntity entity, Moveset moveset) {
        if (moveset == null) {
            return false;
        }
        float need = switch (moveset) {
            case SWORD, TANTO, KUNAI -> 0f;
            case KATANA -> KATANA_ONE_HAND;
            case GREATSWORD, SHARK -> GREAT_ONE_HAND;
            default -> Float.MAX_VALUE;
        };
        return need <= 0f || need < Float.MAX_VALUE && com.noirm.training.Skills.of(entity, com.noirm.training.Skills.Skill.STRENGTH) >= need;
    }

    /** The style {@code entity} fights with what is in its hands, or null (fists). */
    public static ResourceLocation styleFor(LivingEntity entity) {
        Moveset moveset = movesetOf(entity);
        return moveset == null || CombatData.style(moveset.style()) == null ? null : moveset.style();
    }

    /**
     * The combat style the weapon in hand overrides the fighter's own with, or null. Only once
     * the style's JSON has loaded, so a missing file falls back to fists instead of no moves.
     */
    public static ResourceLocation styleFor(ItemStack stack) {
        Moveset moveset = movesetFor(stack);
        return moveset == null || CombatData.style(moveset.style()) == null ? null : moveset.style();
    }

    /** The weapon's stance animation ({@code noirm:stance_kunai}…), or null without one. */
    public static ResourceLocation stanceFor(ItemStack stack) {
        Moveset moveset = movesetFor(stack);
        return moveset == null ? null : moveset.stance();
    }

    /** True if right click in combat mode should be a heavy attack with this in hand. */
    public static boolean isMeleeWeapon(ItemStack stack) {
        return movesetFor(stack) != null;
    }

    /** True if using this item throws it (kunai, shuriken, fūma, senbon, explosive kunai). */
    public static boolean throwsOnUse(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ThrowingWeaponItem;
    }
}
