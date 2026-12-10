package com.noirm.pills;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/**
 * A training drug (docs/WAVE_SCIENCE.md): a pill in all but shape, an injector or a vial. Injectors go in quicker;
 * vials are drunk. Its effects, crash and recipe are its JSON like any pill's ({@code data/noirm/pills/}).
 */
public class DrugItem extends PillItem {
    /** Ticks to inject one (a vial takes {@link PillItem#USE_TICKS} × 2). */
    public static final int INJECT_TICKS = 8;

    private final boolean vial;

    public DrugItem(boolean vial, Properties properties) {
        super(properties);
        this.vial = vial;
    }

    public boolean vial() {
        return vial;
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return vial ? USE_TICKS * 2 : INJECT_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return vial ? UseAnim.DRINK : UseAnim.NONE;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.HONEY_DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return vial ? SoundEvents.HONEY_DRINK : SoundEvents.BOTTLE_EMPTY;
    }
}
