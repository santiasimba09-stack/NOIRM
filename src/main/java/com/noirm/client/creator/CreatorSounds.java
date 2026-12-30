package com.noirm.client.creator;

import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraftforge.registries.RegistryObject;

/** What the creator sounds like: quiet things on paper and wood (made in {@code tools/soundgen/recipes.py}). Its music is {@link CreatorMusic}. */
final class CreatorSounds {
    private static final RandomSource RANDOM = RandomSource.create();

    private CreatorSounds() {}

    private static void play(RegistryObject<SoundEvent> sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound.get(), pitch, volume));
    }

    /** A field of the reel passing by; {@code t} how far it has run: slower, lower, louder. */
    static void tick(float t) {
        play(NoirmSounds.CREATOR_TICK, 1.35f - 0.45f * t, 0.35f + 0.45f * t);
    }

    /** The reel stops: the rarer, the more there is to hear (0 ordinary to 5 once in a hundred lives). */
    static void land(int tier) {
        play(tier >= 4 ? NoirmSounds.CREATOR_LEGEND : tier == 3 ? NoirmSounds.CREATOR_EPIC : tier == 2 ? NoirmSounds.CREATOR_RARE : NoirmSounds.CREATOR_COMMON, 1f, 0.9f);
        if (tier >= 2) {
            CreatorMusic.hush(tier >= 4 ? 150 : tier == 3 ? 90 : 60);
        }
    }

    /** A brush over paper. */
    static void brush() {
        play(NoirmSounds.CREATOR_BRUSH, 0.94f + RANDOM.nextFloat() * 0.14f, 0.9f);
    }

    static void page() {
        play(NoirmSounds.CREATOR_PAGE, 0.95f + RANDOM.nextFloat() * 0.12f, 0.9f);
    }

    /** A seal pressed on paper. */
    static void stamp() {
        play(NoirmSounds.CREATOR_STAMP, 1f, 1f);
    }

    /** The card comes flying. */
    static void card() {
        play(NoirmSounds.CREATOR_CARD, 1f, 1f);
    }

    /** Your eyes open. */
    static void wake() {
        play(NoirmSounds.CREATOR_WAKE, 1f, 0.9f);
    }
}
