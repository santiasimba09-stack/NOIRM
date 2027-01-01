package com.noirm.master.method;

import com.noirm.talk.Plans;
import com.noirm.talk.Talk;
import com.noirm.training.TrainingSystem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.damagesource.DamageSource;

/** Lessons that are a talk: three questions (two right is enough), or a price. */
final class Questions {
    static final int ASKED = 3, ENOUGH = 2;

    private Questions() {}

    /** The next question, or the end of it. The questions are {@code method.quiz}: how many there are, each with {@code answers} of which the first is right. */
    static void ask(Talk.Conversation c, Consumer<Talk.Conversation> back, List<Integer> asked, int right) {
        int there = GsonHelper.getAsInt(c.person.method(), "quiz", 0);
        if (asked.size() >= ASKED || asked.size() >= there) {
            boolean won = right >= ENOUGH;
            Methods.reward(c.player, c.data, c.person, won);
            c.say(won ? "method.won" : "method.lost", right, asked.size());
            Methods.gift(c);
            back.accept(c);
            return;
        }
        int q;
        do {
            q = 1 + c.random().nextInt(there);
        } while (asked.contains(q));
        asked.add(q);
        String key = "talk.noirm." + c.person.id() + ".quiz." + q;
        c.say(Component.translatable(key));
        List<Talk.Option> answers = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            boolean good = i == 1;
            answers.add(new Talk.Option(Component.translatable(key + ".a" + i), x -> {
                x.say(good ? "quiz.right" : "quiz.wrong");
                if (!good) {
                    x.say(Component.translatable(key + ".why"));
                }
                ask(x, back, asked, right + (good ? 1 : 0));
            }));
        }
        Collections.shuffle(answers, new java.util.Random(c.random().nextLong()));
        c.ask(answers);
    }

    /** "Everything has a price": blood for knowledge, a secret for less of it, or the door. */
    static void price(Talk.Conversation c, Consumer<Talk.Conversation> back) {
        c.ask(List.of(new Talk.Option(Plans.you("price.blood"), x -> {
            if (x.player.getHealth() < x.player.getMaxHealth() * 0.6f) {
                x.say("price.weak");
                back.accept(x);
                return;
            }
            x.player.setHealth(x.player.getHealth() - x.player.getMaxHealth() * 0.5f);
            com.noirm.gore.Gore.addMark(x.player, com.noirm.gore.Gore.Mark.BLOOD, 0.4f);
            x.say("price.blood");
            Methods.reward(x.player, x.data, x.person, true);
            TrainingSystem.grant(x.player, TrainingSystem.Stat.RESERVES, Methods.XP);
            Methods.gift(x);
            back.accept(x);
        }), new Talk.Option(Plans.you("price.secret"), x -> {
            x.say("price.secret");
            Methods.reward(x.player, x.data, x.person, true);
            back.accept(x);
        }), new Talk.Option(Plans.you("price.no"), x -> {
            x.say("method.refused");
            back.accept(x);
        })));
    }
}
