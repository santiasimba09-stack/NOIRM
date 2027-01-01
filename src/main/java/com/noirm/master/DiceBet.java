package com.noirm.master;

import com.noirm.economy.Ryo;
import com.noirm.entity.MasterNinja;
import com.noirm.master.method.Methods;
import com.noirm.talk.Plans;
import com.noirm.talk.Talk;
import com.noirm.talk.TalkData;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Tsunade's test is a game of dice: two throws out of three, and if you lose you pay for the sake. She has been the worst gambler alive for thirty years (her dice are only
 * any good once in a while, and then she is the one who worries), so sooner or later you win.
 */
public final class DiceBet {
    public static final String TRIAL = "dice";
    public static final int STAKE = 60, NEED = 2;

    private DiceBet() {}

    public static boolean is(MasterNinja master) {
        MasterDefinition def = master.definition();
        return def != null && TRIAL.equals(def.trial());
    }

    /** Hers: two dice, and whenever they come up well she gets to throw them once more. */
    public static int hers(RandomSource r) {
        int a = 2 + r.nextInt(6) + r.nextInt(6);
        return a > 7 ? 2 + r.nextInt(6) + r.nextInt(6) : a;
    }

    public static void offer(Talk.Conversation c, Consumer<Talk.Conversation> back) {
        TalkData.Memory m = c.data.talk().of(c.person.id());
        if (Methods.number(m, "betday") == (int) Apprentices.day(c.player.level()) + 1) {
            c.say("bet.over");
            back.accept(c);
            return;
        }
        c.say("bet.ask");
        c.ask(List.of(new Talk.Option(Plans.you("bet"), x -> {
            if (Ryo.balance(x.player) < STAKE && !x.player.getAbilities().instabuild) {
                x.say("bet.broke");
                back.accept(x);
            } else {
                x.ask(List.of(new Talk.Option(Plans.you("bet.throw"), y -> roll(y, back, 0, 0))));
            }
        }), new Talk.Option(Plans.you("back"), back::accept)));
    }

    private static void roll(Talk.Conversation c, Consumer<Talk.Conversation> back, int mine, int hers) {
        RandomSource r = c.random();
        int a = 2 + r.nextInt(6) + r.nextInt(6), b = hers(r);
        while (a == b) {
            a = 2 + r.nextInt(6) + r.nextInt(6);
            b = hers(r);
        }
        c.player.level().playSound(null, c.who.blockPosition(), SoundEvents.BONE_BLOCK_HIT, SoundSource.NEUTRAL, 1f, 1.5f);
        boolean won = a > b;
        c.say(won ? "bet.won" : "bet.lost", a, b);
        settle(c, back, mine + (won ? 1 : 0), hers + (won ? 0 : 1));
    }

    /** What the score means. */
    static void settle(Talk.Conversation c, Consumer<Talk.Conversation> back, int mine, int hers) {
        if (mine >= NEED) {
            c.say("bet.done");
            MasterSystem.passTest(c.player, ((MasterNinja) c.who).masterId());
            c.player.level().playSound(null, c.who.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.8f, 1.2f);
            back.accept(c);
        } else if (hers >= NEED) {
            c.say("bet.over");
            Ryo.take(c.player, STAKE);
            c.data.talk().of(c.person.id()).flags.put("betday", String.valueOf((int) Apprentices.day(c.player.level()) + 1));
            back.accept(c);
        } else {
            c.ask(List.of(new Talk.Option(Plans.you("bet.throw"), y -> roll(y, back, mine, hers))));
        }
    }
}
