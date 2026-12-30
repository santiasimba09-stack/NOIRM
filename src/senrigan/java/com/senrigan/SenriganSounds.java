package com.senrigan;

import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The new land's own sounds (made by tools/landgen/gen_sky.py). */
public final class SenriganSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Senrigan.ID);
    public static final RegistryObject<SoundEvent> WIND = sound("sky.wind"), SAND = sound("sky.sand"), LEAVES = sound("sky.leaves"), SNOW = sound("sky.snow"),
            MONKEY_COO = sound("wild.monkey_coo"), MONKEY_CRY = sound("wild.monkey_cry"), TANUKI_FLOP = sound("wild.tanuki_flop");

    private SenriganSounds() {}

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Senrigan.id(name)));
    }
}
