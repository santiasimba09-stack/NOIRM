package com.noirm.talk;

import com.noirm.entity.MasterNinja;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * "What do you see when I fight?" Somebody who knows tells you one good thing and the worst thing, with the numbers ({@link FightEye}), and what to do about it: a plan you can
 * finish in a few days. While you follow it, everything in their field comes faster; when it is done they look again and tell you what has changed.
 */
public final class Plans {
    /** What a finished plan is worth: to the bond, and to the stat it was about. */
    public static final float BOND = 6f, XP = 90f;

    private Plans() {}

    private static final Map<String, TrainingSystem.Stat> STATS = Map.ofEntries(Map.entry("back", TrainingSystem.Stat.SPEED), Map.entry("left", TrainingSystem.Stat.SPEED),
            Map.entry("right", TrainingSystem.Stat.SPEED), Map.entry("open", TrainingSystem.Stat.DURABILITY), Map.entry("broken", TrainingSystem.Stat.DURABILITY),
            Map.entry("greedy", TrainingSystem.Stat.TAIJUTSU), Map.entry("casting", TrainingSystem.Stat.RESERVES), Map.entry("breath", TrainingSystem.Stat.SPEED),
            Map.entry("empty", TrainingSystem.Stat.RESERVES), Map.entry("same", TrainingSystem.Stat.TAIJUTSU), Map.entry("nojutsu", TrainingSystem.Stat.RESERVES),
            Map.entry("onlyjutsu", TrainingSystem.Stat.TAIJUTSU), Map.entry("jutsuhits", TrainingSystem.Stat.SPEED), Map.entry("thrown", TrainingSystem.Stat.SPEED),
            Map.entry("wild", TrainingSystem.Stat.TAIJUTSU), Map.entry("still", TrainingSystem.Stat.SPEED), Map.entry("legs", TrainingSystem.Stat.SPEED),
            Map.entry("arms", TrainingSystem.Stat.TAIJUTSU), Map.entry("heart", TrainingSystem.Stat.VITALITY), Map.entry("control", TrainingSystem.Stat.RESERVES));

    /** What a plan asks, in one line: "Answer 10 blows from behind you: guard, parry or dodge (4/10)". */
    public static MutableComponent asks(TalkData.Plan plan) {
        return Component.translatable("talk.noirm.plan." + plan.event, plan.target).append(" (" + plan.done + "/" + plan.target + ")");
    }

    /** The numbers of a flaw, ready for a line: so many, out of so many, in percent, and who it was against. */
    private static Object[] numbers(FightEye eye, FightEye.Flaw f) {
        String foe = eye.lastFoe();
        return new Object[] {f.n(), f.of(), f.percent(), foe.isEmpty() ? Component.translatable("talk.noirm.someone") : foe};
    }

    /** They tell what they see. {@code back}: what comes after it. */
    public static void look(Talk.Conversation c, Consumer<Talk.Conversation> back) {
        TalkData talk = c.data.talk();
        TalkData.Plan plan = talk.plan;
        long today = Apprentices.day(c.player.level());
        if (plan.on() && plan.until < today && !plan.ready) {
            c.say("plan.late", asks(plan));
            plan.clear();
            talk.touch();
        }
        if (plan.on() && plan.ready) {
            done(c);
            back.accept(c);
            return;
        }
        if (plan.on()) {
            c.say(plan.by.equals(c.person.id()) ? "plan.going" : "plan.other", Component.translatable("talk.noirm.plan." + plan.event, plan.target), plan.done, plan.target, plan.until - today,
                    who(plan.by));
            c.ask(List.of(new Talk.Option(you("plan.on"), back), new Talk.Option(you("plan.drop"), x -> {
                plan.clear();
                talk.touch();
                x.say("plan.dropped");
                back.accept(x);
            })));
            return;
        }
        FightEye eye = talk.fights;
        List<FightEye.Flaw> flaws = eye.flaws(c.data);
        FightEye.Flaw flaw;
        if (flaws.isEmpty()) {
            // nothing bad in the fights, or none seen: the body itself
            boolean seen = eye.fights() > 0;
            if (seen) {
                FightEye.Flaw good = eye.good();
                c.say("good." + good.id(), numbers(eye, good));
            } else {
                c.say("eye.none");
            }
            flaw = new FightEye.Flaw(FightEye.body(c.data), 0f, 0, 1);
        } else {
            FightEye.Flaw good = eye.good();
            c.say("good." + good.id(), numbers(eye, good));
            flaw = flaws.get(0);
        }
        c.say("flaw." + flaw.id(), numbers(eye, flaw));
        FightEye.Cure cure = FightEye.CURES.get(flaw.id());
        c.say("cure." + flaw.id(), cure.amount(), cure.days());
        c.ask(List.of(new Talk.Option(you("plan.yes"), x -> {
            begin(x.player, x.data, x.person.id(), flaw);
            x.say("plan.begin", asks(plan), cure.days());
            back.accept(x);
        }), new Talk.Option(you("plan.no"), x -> {
            x.say("plan.refused");
            back.accept(x);
        }), new Talk.Option(you("plan.lie"), x -> {
            x.say("plan.denied", numbers(eye, flaw));
            if (x.who instanceof MasterNinja m) {
                Bond.add(x.player, x.data, m.masterId(), -0.5f);
            }
            back.accept(x);
        })));
    }

    /** They follow {@code by}'s plan against this flaw from now on. */
    public static void begin(ServerPlayer player, ShinobiData data, String by, FightEye.Flaw flaw) {
        FightEye.Cure cure = FightEye.CURES.get(flaw.id());
        TalkData.Plan plan = data.talk().plan;
        plan.clear();
        plan.weakness = flaw.id();
        plan.by = by;
        plan.event = cure.event();
        plan.target = cure.amount();
        plan.before = flaw.percent();
        plan.until = Apprentices.day(player.level()) + cure.days();
        data.talk().fights.fresh();
        data.talk().touch();
        player.displayClientMessage(asks(plan).withStyle(ChatFormatting.YELLOW), true);
    }

    /** The plan is done and they are back: praise, and the numbers of then and now. */
    private static void done(Talk.Conversation c) {
        TalkData talk = c.data.talk();
        TalkData.Plan plan = talk.plan;
        FightEye.Flaw now = talk.fights.flaw(c.data, plan.weakness);
        boolean fought = talk.fights.fights() > 0 && plan.before > 0;
        boolean mine = plan.by.equals(c.person.id());
        c.say(mine ? "plan.done" : "plan.done_other", who(plan.by));
        if (fought) {
            c.say(now.percent() < plan.before - 5 ? "plan.better" : now.percent() <= plan.before + 5 ? "plan.same" : "plan.worse", plan.before, now.percent());
        }
        TrainingSystem.grant(c.player, STATS.getOrDefault(plan.weakness, TrainingSystem.Stat.TAIJUTSU), XP);
        TalkData.Memory m = talk.of(plan.by);
        m.flags.put("cures", String.valueOf(cures(m) + 1));
        net.minecraft.resources.ResourceLocation by = com.noirm.Noirm.id(plan.by);
        Bond.add(c.player, c.data, by, BOND);
        plan.clear();
        talk.touch();
    }

    public static int cures(TalkData.Memory m) {
        try {
            return Integer.parseInt(m.flags.getOrDefault("cures", "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** A name short enough for a talk: "Kakashi". */
    public static Component who(String person) {
        return Component.translatable("talk.noirm.name." + person);
    }

    /** What the player can say: {@code talk.noirm.you.<what>}. */
    public static Component you(String what, Object... args) {
        return Component.translatable("talk.noirm.you." + what, args);
    }

    // ------------------------------------------------------------ on the way

    static void planGoes(Player player, TalkData.Plan plan) {
        player.displayClientMessage(asks(plan).withStyle(ChatFormatting.YELLOW), true);
    }

    static void planDone(Player player, ShinobiData data) {
        data.talk().touch();
        player.displayClientMessage(Component.translatable("talk.noirm.plan.ready", who(data.talk().plan.by)).withStyle(ChatFormatting.GOLD), false);
        player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.3f);
    }
}
