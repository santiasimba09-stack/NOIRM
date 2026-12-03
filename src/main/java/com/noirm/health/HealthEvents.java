package com.noirm.health;

import com.noirm.Noirm;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Keeps heals and the world's own damage in proportion with the NOIRM health curve ({@link HealthCurve}):
 * <ul>
 *   <li>every heal (food regeneration, pills, medical jutsu, potions...) is multiplied by {@link HealthCurve#ratio},
 *       so it fills the same share of the bar it used to;</li>
 *   <li>damage nobody dealt (falls, fire, lava, drowning, cactus, starving) is multiplied by the same ratio, so a
 *       30-block fall is as dangerous as before. Blows from fighters and jutsu are not changed: that's what makes fights
 *       last longer. Other damage with no attacker ({@code /kill}, the void, magic) is left alone.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HealthEvents {
    private HealthEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void heal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        float ratio = HealthCurve.ratio(entity);
        if (ratio > 1f) {
            event.setAmount(event.getAmount() * ratio);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void environment(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || event.getSource().getEntity() != null || !worldDamage(event.getSource())) {
            return;
        }
        float ratio = HealthCurve.ratio(entity);
        if (ratio > 1f) {
            event.setAmount(event.getAmount() * ratio);
        }
    }

    /** The world's own damage: falls, fire and lava, drowning, freezing, cactus and berry bushes, suffocating. */
    private static boolean worldDamage(DamageSource source) {
        return source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypeTags.IS_FREEZING) || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH)
                || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FLY_INTO_WALL);
    }
}
