package com.noirm.talk;

import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a teacher gives besides jutsu: words before a fight (once a day, for some minutes), a faster hand in their own field while you follow their plan, and one lasting gift
 * from everybody who taught you to the end. All of it is perks, so it reaches whatever perks reach ({@code traits/Perks}).
 */
public final class Boosts {
    private Boosts() {}

    /** Adds what people gave to a player's perks. */
    public static void contribute(EnumMap<Perk, Float> totals, ShinobiData data) {
        TalkData talk = data.talk();
        for (String g : talk.gifts()) {
            add(totals, People.get(g).gift(), 1f);
        }
        if (!talk.wordsBy.isEmpty()) {
            add(totals, People.get(talk.wordsBy).words(), 1f);
        }
        if (talk.plan.on() && !talk.plan.ready) {
            add(totals, People.get(talk.plan.by).field(), 1f);
        }
    }

    private static void add(EnumMap<Perk, Float> totals, Map<String, Float> from, float scale) {
        from.forEach((key, amount) -> {
            Perk p = Perk.byKey(key);
            if (p != null) {
                totals.merge(p, amount * scale, Float::sum);
            }
        });
    }

    /** Can this person still find words for them today? */
    public static boolean wordsLeft(ServerPlayer player, TalkData talk, People.Person person) {
        return !person.words().isEmpty() && talk.wordsDay != Apprentices.day(player.level());
    }

    /** Words that stay in the ears for a while. */
    public static void speakWords(ServerPlayer player, ShinobiData data, People.Person person) {
        TalkData talk = data.talk();
        talk.wordsBy = person.id();
        talk.wordsUntil = player.level().getGameTime() + person.minutes() * 1200L;
        talk.wordsDay = Apprentices.day(player.level());
        talk.touch();
        player.displayClientMessage(Component.translatable("talk.noirm.words.begin", com.noirm.traits.Perks.inline(person.words()), person.minutes()).withStyle(ChatFormatting.GOLD), true);
        com.noirm.workout.Workouts.golden(player.serverLevel(), player, 16);
    }

    /** The one thing that stays for good. */
    public static boolean give(ServerPlayer player, ShinobiData data, People.Person person) {
        if (person.gift().isEmpty() || !data.talk().gifts().add(person.id())) {
            return false;
        }
        data.talk().touch();
        data.markPowersDirty();
        player.sendSystemMessage(Component.translatable("talk.noirm.gift.got", com.noirm.traits.Perks.inline(person.gift())).withStyle(ChatFormatting.GOLD));
        com.noirm.workout.Workouts.golden(player.serverLevel(), player, 40);
        player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1f);
        return true;
    }

    /** Words fade. */
    public static void tick(ServerPlayer player, ShinobiData data) {
        TalkData talk = data.talk();
        if (!talk.wordsBy.isEmpty() && player.level().getGameTime() > talk.wordsUntil) {
            talk.wordsBy = "";
            talk.touch();
            player.displayClientMessage(Component.translatable("talk.noirm.words.end").withStyle(ChatFormatting.GRAY), true);
        }
    }
}
