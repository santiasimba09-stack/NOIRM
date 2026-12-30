package com.noirm.rinnegan;

import com.noirm.ally.AllyMind;
import com.noirm.ally.CrewPackets;
import com.noirm.ally.Trait;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What those who walk with you think of all this (docs/WAVE_RINNEGAN_2.md, answer 78). The brave are proud of you, the careful are afraid of you, the proud are
 * impressed at last, and the one who is loyal is the one who asks you to stop. If you give them your word, they hold you to it.
 */
public final class RinneCompany {
    private static final double SEES = 40;
    private static final String SAW = "noirm_saw_rings", ASKED = "noirm_asked_stop", WORD = "noirm_gave_word";
    /** What each of them ({@link Trait}, in its order) thinks of it: brave, cautious, loyal, proud. */
    private static final Map<String, float[]> THINKS = Map.of(
            "open", new float[] {8, -4, 2, 10},
            "broke", new float[] {4, -14, -8, 6},
            "fear", new float[] {5, -9, -6, 9},
            "woken", new float[] {8, 14, 16, 6});

    private RinneCompany() {}

    /** Everybody of the crew who was there to see it says something, one after the other. */
    static void sees(ServerPlayer player, String what) {
        int after = 60;
        for (SparringNinja one : CrewPackets.loaded(player)) {
            if (one.level() != player.level() || one.distanceTo(player) > SEES || one.isYielded() || RinneSix.is(one)) {
                continue;
            }
            RinneClock.later(player.serverLevel(), after, () -> thinks(player, one, what));
            after += 70;
        }
    }

    /** Whoever sees the rings for the first time. */
    static void watch(ServerPlayer player) {
        if (!Rinnegan.isOpen(player)) {
            return;
        }
        for (SparringNinja one : CrewPackets.loaded(player)) {
            if (one.level() == player.level() && !one.getPersistentData().getBoolean(SAW) && one.distanceTo(player) < 14 && one.getTarget() == null && !RinneSix.is(one) && one.hasLineOfSight(player)) {
                one.getPersistentData().putBoolean(SAW, true);
                RinneTeachers.look(one, player);
                RinneClock.later(player.serverLevel(), 34, () -> thinks(player, one, "open"));
                return;
            }
        }
    }

    private static void thinks(ServerPlayer player, SparringNinja one, String what) {
        if (!one.isAlive() || !player.isAlive() || one.level() != player.level() || one.leaderId() == null) {
            return;
        }
        Trait trait = one.trait();
        one.getLookControl().setLookAt(player, 60, 60);
        boolean word = one.getPersistentData().getBoolean(WORD);
        if (word && (what.equals("broke") || what.equals("fear"))) { // you had promised
            one.getPersistentData().remove(WORD);
            RinneTeachers.answer(player, one, Component.translatable("crew.noirm.rings.word_broken"));
            AllyMind.respect(one, -34f, null);
            return;
        }
        RinneTeachers.answer(player, one, Component.translatable("crew.noirm.rings." + what + "." + trait.name().toLowerCase(Locale.ROOT)));
        AllyMind.respect(one, THINKS.get(what)[trait.ordinal()], null);
        if (what.equals("broke") && trait == Trait.LOYAL && !one.getPersistentData().getBoolean(ASKED)) {
            one.getPersistentData().putBoolean(ASKED, true);
            RinneClock.later(player.serverLevel(), 80, () -> stop(player, one));
        }
    }

    private static void stop(ServerPlayer player, SparringNinja one) {
        if (!one.isAlive() || !player.isAlive() || one.distanceTo(player) > SEES || player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < 100) {
            one.getPersistentData().remove(ASKED); // another time
            return;
        }
        Asks.ask(player, Asks.Mood.PAPER, one.getDisplayName(), List.of(Component.translatable("crew.noirm.rings.stop.0", com.noirm.creator.NinjaNames.first(player)), Component.translatable("crew.noirm.rings.stop.1")),
                List.of(Component.translatable("answer.noirm.rings.stop.promise"), Component.translatable("answer.noirm.rings.stop.no")), pick -> {
                    if (pick == 0) {
                        one.getPersistentData().putBoolean(WORD, true);
                        AllyMind.respect(one, 18f, null);
                    } else {
                        AllyMind.respect(one, -10f, null);
                    }
                    RinneTeachers.answer(player, one, Component.translatable(pick == 0 ? "crew.noirm.rings.stop.thanks" : "crew.noirm.rings.stop.stays"));
                });
    }
}
