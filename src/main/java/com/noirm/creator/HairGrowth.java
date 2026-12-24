package com.noirm.creator;

import com.noirm.config.NoirmConfig;
import com.noirm.creator.PlayerLook.Dial;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumSet;
import java.util.Set;

/**
 * Hair grows: one step of its length slider every {@code hairGrowthDays} days, until it is as long as the style gets. Scissors
 * ({@link HairScissorsItem}) cut it: any style, any fringe, but never longer than it has grown.
 */
public final class HairGrowth {
    static final Set<Slot> SLOTS = EnumSet.of(Slot.HAIR, Slot.HAIR_FRINGE, Slot.HAIR_VOLUME, Slot.HAIR_DYE, Slot.HAIR_LENGTH, Slot.ORNAMENT, Slot.BEARD);
    static final Set<Tone> TONES = EnumSet.of(Tone.HAIR, Tone.HAIR2, Tone.ORNAMENT);

    private HairGrowth() {}

    /** Called once in a while; returns whether it grew now. */
    public static boolean tick(ServerPlayer player, ShinobiData data) {
        int every = NoirmConfig.HAIR_GROWTH_DAYS.get();
        CreatorData creator = data.creator();
        long day = player.level().getDayTime() / 24000L;
        if (every <= 0 || !creator.hasLook() || creator.mode() != CreatorData.Mode.NONE) {
            return false;
        }
        if (creator.hairDay() < 0 || creator.hairDay() > day) {
            creator.setHairDay(day);
            return false;
        }
        if (day - creator.hairDay() < every) {
            return false;
        }
        creator.setHairDay(day);
        PlayerLook look = creator.look();
        int length = look.dial(Dial.HAIR_LENGTH);
        if (look.id(Slot.HAIR).equals("none") || length >= Dial.REACH) {
            return false;
        }
        CharacterCreator.setLook(player, data, look.copy().setDial(Dial.HAIR_LENGTH, length + 1));
        if (length + 1 >= 2) { // the first steps only show to those who look
            player.displayClientMessage(Component.translatable("message.noirm.hair_grew"), true);
        }
        return true;
    }

    /** {@code was} with the hair of {@code cut}: nothing else changes, and scissors make nothing longer. */
    public static PlayerLook cut(PlayerLook was, PlayerLook cut) {
        PlayerLook to = was.copy();
        for (Slot slot : SLOTS) {
            to.set(slot, cut.get(slot)).setMirrored(slot, cut.mirrored(slot));
        }
        for (Tone tone : TONES) {
            to.setColor(tone, cut.color(tone));
        }
        return to.setDial(Dial.HAIR_LENGTH, Math.min(was.dial(Dial.HAIR_LENGTH), cut.dial(Dial.HAIR_LENGTH)));
    }
}
