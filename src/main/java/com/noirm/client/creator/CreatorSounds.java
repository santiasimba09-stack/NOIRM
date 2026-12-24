package com.noirm.client.creator;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;

/** What the creator sounds like: quiet things on paper and wood. */
final class CreatorSounds {
    private static final RandomSource RANDOM = RandomSource.create();

    private CreatorSounds() {}

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** A field of the reel passing by; {@code t} how far it has run. */
    static void tick(float t) {
        play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.7f - 0.6f * t, 0.10f + 0.12f * t);
    }

    /** The reel stops: the rarer, the deeper. */
    static void land(int tier) {
        play(SoundEvents.BOOK_PAGE_TURN, 0.8f, 0.8f);
        if (tier >= 2) {
            play(SoundEvents.BELL_BLOCK, 0.9f - 0.1f * tier, 0.25f + 0.12f * tier);
        }
        if (tier >= 4) {
            play(SoundEvents.BELL_RESONATE, 0.7f, 0.6f);
        }
    }

    /** A brush over paper. */
    static void brush() {
        play(SoundEvents.BRUSH_GENERIC, 1.1f + RANDOM.nextFloat() * 0.3f, 0.5f);
    }

    static void page() {
        play(SoundEvents.BOOK_PAGE_TURN, 0.95f + RANDOM.nextFloat() * 0.2f, 0.7f);
    }

    /** A seal pressed on paper. */
    static void stamp() {
        play(SoundEvents.WOOD_PLACE, 0.6f, 0.9f);
    }
}
