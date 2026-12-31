package com.noirm.weapon;

import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Now and then a weapon leaves the hand: a parry with sai twists it out, a broken guard shakes it loose. It lies there; whoever it was may fetch it. */
public final class Disarm {
    public static final float SAI = 0.22f, PARRY = 0.03f, BROKEN = 0.1f;

    private Disarm() {}

    public static void parried(LivingEntity defender, LivingEntity attacker) {
        maybe(attacker, defender, WeaponMoves.movesetFor(defender.getMainHandItem()) == Moveset.SAI ? SAI : PARRY);
    }

    public static void broken(LivingEntity target, LivingEntity by) {
        maybe(target, by, BROKEN);
    }

    private static void maybe(LivingEntity one, LivingEntity by, float chance) {
        if (!one.level().isClientSide() && WeaponMoves.movesetFor(by.getMainHandItem()) != null && one.getRandom().nextFloat() < chance) {
            drop(one, by);
        }
    }

    /** {@code one}'s weapon flies out of their hand. False if there was nothing to lose, or it can't be lost (a famous blade, a bow grown fast). */
    public static boolean drop(LivingEntity one, LivingEntity by) {
        ItemStack held = one.getMainHandItem();
        if (!WeaponCare.isWeapon(held) || held.getItem() instanceof MistBladeItem || one instanceof Player p && p.getAbilities().instabuild) {
            return false;
        }
        Vec3 way = one.position().subtract(by.position()).multiply(1, 0, 1).normalize().yRot(one.getRandom().nextBoolean() ? 1.1f : -1.1f);
        ItemEntity out = new ItemEntity(one.level(), one.getX(), one.getY() + 1.2, one.getZ(), held.copy(), way.x * 0.3, 0.34, way.z * 0.3);
        out.setPickUpDelay(24);
        if (!(one instanceof Player)) {
            out.lifespan = 1200;
        }
        one.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        one.level().addFreshEntity(out);
        one.level().playSound(null, one.getX(), one.getY() + 1, one.getZ(), NoirmSounds.BLADE_CLASH.get(), one.getSoundSource(), 1.1f, 1.35f);
        Vfx.hit(one.level(), one.position().add(0, 1.2, 0), Vfx.HIT, false);
        for (LivingEntity who : new LivingEntity[] {one, by}) {
            if (who instanceof Player p) {
                p.displayClientMessage(Component.translatable(who == one ? "message.noirm.disarmed" : "message.noirm.disarms").withStyle(ChatFormatting.GOLD), true);
            }
        }
        return true;
    }
}
