package com.noirm.client.creator;

import com.noirm.client.run.WorldTableSkin;
import com.noirm.creator.Childhood;
import com.noirm.creator.CreatorPackets;
import com.noirm.creator.CreatorPackets.RollView;
import com.noirm.creator.Dreams;
import com.noirm.creator.NinjaNames;
import com.noirm.run.RunOdds;
import com.noirm.traits.Perk;
import com.noirm.traits.ProfileSync;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.RandomSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A whole life on one page: everything is rolled already, a die beside each line asks again. */
final class QuickPage extends FatePage {
    private final RandomSource random = RandomSource.create();
    private final Map<String, String> last = new HashMap<>();
    private int row;

    QuickPage(CreatorScreen screen) {
        super(screen);
    }

    /** Fills in whatever is not written yet. */
    void fill() {
        if (screen.name().isEmpty()) {
            screen.name(NinjaNames.random(random, screen.woman()));
        }
        for (Childhood.View m : state().moments()) {
            if (screen.answer(m.id()) == null) {
                screen.answer(m.id(), m.choices().get(random.nextInt(m.choices().size())).id());
            }
        }
        if (screen.dream().isEmpty()) {
            screen.dream(Dreams.ALL.get(random.nextInt(Dreams.ALL.size())));
        }
    }

    private void again() {
        for (Childhood.View m : state().moments()) {
            screen.answer(m.id(), m.choices().get(random.nextInt(m.choices().size())).id());
        }
    }

    @Override
    void draw(Pad p, int x, int y, int w, int h) {
        int bottom = y + h - 12;
        y = heading(p, "quick", Component.translatable("creator.noirm.quick.title"), x, y, w) - 1;
        CreatorPackets.State s = state();
        RollView roll = screen.roll();
        int rows = s.origin().isEmpty() ? 7 : 8;
        int rh = Math.min(34, (bottom - 22 - y) / rows);
        row = 0;
        if (roll != null) {
            line(p, "name", "you.name", null, "creator.noirm.you.name", Component.literal(roll.clanName() + " " + screen.name()), null, 0, -1,
                    () -> screen.name(NinjaNames.random(random, screen.woman())), x, y, w, rh);
            int tier = s.chosen() < s.run().clanTiers().length ? s.run().clanTiers()[s.chosen()] : 0;
            float chance = s.chosen() < s.run().clanChances().length ? s.run().clanChances()[s.chosen()] : 0f;
            line(p, "clan", null, roll.clanId(), "creator.noirm.you.clan", Component.literal(roll.clanName() + (roll.mixed() ? " × " + roll.secondName() : "")), chanceText(chance), tier, s.rerollsLeft(),
                    () -> screen.send(CreatorPackets.Action.Kind.REROLL, 0), x, y += rh, w, rh);
            MutableComponent gifts = Component.empty();
            for (ProfileSync.TalentView t : roll.talents()) {
                gifts.append(gifts.getSiblings().isEmpty() ? "" : ", ").append(t.name().withStyle(st -> st.withColor((t.hidden() ? Desk.INK_FAINT : ink(t.color())) & 0xFFFFFF)));
            }
            line(p, "gifts", "you.gifts", null, "creator.noirm.you.gifts", roll.talents().isEmpty() ? Component.translatable("talent.noirm.none") : gifts, null, 0, s.talentRerollsLeft(),
                    () -> screen.send(CreatorPackets.Action.Kind.TALENT_REROLL, 0), x, y += rh, w, rh);
        }
        line(p, "birth", "birth." + s.birth(), null, "creator.noirm.step.birth", Component.translatable("birth.noirm." + s.birth()), chanceText(s.run().birthChance()), s.run().birthTier(), s.birthRerollsLeft(),
                () -> screen.send(CreatorPackets.Action.Kind.REROLL_BIRTH, 0), x, y += rh, w, rh);
        if (!s.origin().isEmpty()) {
            line(p, "origin", "origin." + s.origin(), null, "creator.noirm.childhood.origin", Component.translatable("living.origin." + s.origin()), chanceText(s.run().originChance()), s.run().originTier(),
                    s.originRerollsLeft(), () -> screen.send(CreatorPackets.Action.Kind.REROLL_ORIGIN, 0), x, y += rh, w, rh);
        }
        line(p, "childhood", "step.childhood", null, "creator.noirm.step.childhood", grew(), null, 0, -1, this::again, x, y += rh, w, rh);
        String dream = screen.dream();
        line(p, "dream", "dream." + dream, null, "creator.noirm.step.dream", Component.translatable("dream.noirm." + dream), null, 0, -1,
                () -> screen.dream(Dreams.ALL.get(random.nextInt(Dreams.ALL.size()))), x, y += rh, w, rh);
        line(p, "look", "step.look", null, "creator.noirm.step.look", Component.translatable("creator.noirm.quick.look"), null, 0, -1, () -> screen.randomise(null), x, y += rh, w, rh);
        p.button("slowly", "back", Component.translatable("creator.noirm.quick.back"), x, bottom - 17, w, 16, false, true, () -> screen.go(CreatorScreen.Step.WORLD));
    }

    private static Component chanceText(float chance) {
        return chance <= 0f ? null : Component.translatable("creator.noirm.run.one_in", RunOdds.oneIn(chance));
    }

    /** What the three answers add up to. */
    private Component grew() {
        Map<Perk, Float> sum = new TreeMap<>();
        int ryo = 0;
        for (Childhood.View m : state().moments()) {
            for (Childhood.ChoiceView c : m.choices()) {
                if (c.id().equals(screen.answer(m.id()))) {
                    c.perks().forEach((k, v) -> sum.merge(k, v, Float::sum));
                    ryo += c.ryo();
                }
            }
        }
        return ChildhoodPage.does(new Childhood.ChoiceView("", sum, ryo));
    }

    private void line(Pad p, String id, String sign, String clan, String label, Component value, Component odds, int tier, int left, Runnable again, int x, int y, int w, int rh) {
        GuiGraphics g = p.g;
        // a line that changed is written anew
        String now = value.getString() + (clan == null ? "" : clan);
        boolean fresh = !now.equals(last.put(id, now));
        if (fresh) {
            CreatorSounds.brush();
        }
        float wet = p.glow("wet_" + id, fresh);
        float a = Math.min(1f, Math.max(0f, open * 1.8f - row * 0.1f));
        row++;
        if (row % 2 == 1) {
            g.fill(x - 3, y, x + w + 3, y + rh, 0x12402010);
        }
        int size = Math.min(24, rh - 6);
        int inkc = com.noirm.client.ui.Theme.mix(Desk.INK, Desk.RED, Math.min(1f, wet * 3f));
        if (clan != null) {
            Crests.draw(g, clan, x, y + (rh - size) / 2, size, WorldTableSkin.TIER_INK[Math.min(5, Math.max(0, tier))]);
        } else {
            Signs.draw(g, sign, x, y + (rh - size) / 2, size, Desk.alpha(inkc, a));
        }
        int tx = x + 31;
        int room = w - 31 - 34;
        int ty = y + (rh - 18) / 2;
        Desk.scaled(g, p.font, Component.translatable(label).getString(), tx, ty, 0.75f, Desk.INK_FAINT, false);
        if (odds != null) {
            float ow = p.font.width(odds) * 0.75f;
            Desk.scaled(g, p.font, odds.getString(), tx + room - ow, ty, 0.75f, WorldTableSkin.TIER_INK[Math.min(5, Math.max(0, tier))], false);
        }
        g.drawString(p.font, Desk.fitted(p.font, value, room), tx, ty + 8, inkc, false);
        p.area(tx, y, room, rh, null, tips(p, value, room));
        boolean can = left < 0 || canReroll(left);
        Component count = left < 0 ? null : Component.literal("" + (left > 0 ? left : state().run().sharedLeft()));
        p.button("again_" + id, "dice", count, x + w - 30, y + (rh - 16) / 2, 30, 16, false, can, again);
    }

    private static List<Component> tips(Pad p, Component value, int room) {
        return p.font.width(value) > room ? List.of(value) : List.of();
    }
}
