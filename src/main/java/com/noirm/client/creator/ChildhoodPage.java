package com.noirm.client.creator;

import com.noirm.creator.Childhood;
import com.noirm.creator.CreatorPackets;
import com.noirm.run.RunSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/** Where you come from, and three moments you answered in your own way. */
final class ChildhoodPage extends FatePage {
    private static final List<String> ORIGINS = List.of("clan_heir", "orphan", "war_refugee", "merchant_kid", "root_recruit", "missing_nin_child", "hermit");

    final Reel reel = new Reel();
    /** 0 the origin, then the moments. */
    private int leaf;

    ChildhoodPage(CreatorScreen screen) {
        super(screen);
    }

    private boolean origin() {
        return !state().origin().isEmpty();
    }

    private int first() {
        return origin() ? 0 : 1;
    }

    static List<Reel.Cell> cells() {
        return ORIGINS.stream().map(o -> Reel.Cell.sign("origin." + o)).toList();
    }

    void spin() {
        reel.spin(cells(), Reel.Cell.sign("origin." + state().origin()), state().run().originTier());
    }

    /** How grown you are on this leaf: the figure is this much of its size. */
    float grown() {
        return switch (leaf) {
            case 1 -> 0.52f;
            case 2 -> 0.68f;
            case 3 -> 0.84f;
            default -> 1f;
        };
    }

    @Override
    void opened() {
        super.opened();
        leaf = Math.max(leaf, first());
        look();
    }

    private void look() {
        if (leaf == 0 && reel.blank()) {
            spin();
        }
    }

    private void show(int to) {
        if (to != leaf) {
            leaf = to;
            turn();
            look();
        }
    }

    @Override
    boolean next() {
        if (leaf >= state().moments().size()) {
            return false;
        }
        show(leaf + 1);
        return true;
    }

    @Override
    boolean back() {
        if (leaf <= first()) {
            return false;
        }
        show(leaf - 1);
        return true;
    }

    @Override
    void draw(Pad p, int x, int y, int w, int h) {
        int bottom = y + h - 12;
        y = heading(p, "step.childhood", Component.translatable("creator.noirm.childhood.title"), x, y, w);
        int cx = x + 3;
        for (int i = first(); i <= state().moments().size(); i++) {
            int at = i;
            Component name = i == 0 ? Component.translatable("creator.noirm.childhood.origin")
                    : Component.translatable("creator.noirm.childhood.age", state().moments().get(i - 1).age());
            cx += p.word("leaf" + i, name, cx, y, i == leaf, () -> show(at)) + 12;
        }
        y += 14;
        Desk.draw(p.g, "line", x, y - 1, w, 3, 0x605A3A22);
        y += 6;
        if (leaf == 0) {
            origin(p, x, y, w, bottom);
        } else if (leaf <= state().moments().size()) {
            moment(p, state().moments().get(leaf - 1), x, y, w, bottom);
        }
    }

    private void origin(Pad p, int x, int y, int w, int bottom) {
        reel.draw(p, x, y, w);
        y += Reel.HEIGHT + 9;
        String id = state().origin();
        float a = reel.shown();
        if (a > 0f) {
            int cx = x + w / 2;
            String name = Component.translatable("living.origin." + id).getString();
            Desk.scaled(p.g, p.font, name, cx - p.font.width(name) * 0.75f, y, 1.5f, Desk.alpha(Desk.INK, Math.max(a, 0.03f)), false);
            y += 16;
            y = odds(p, state().run().originChance(), state().run().originTier(), RunSettings.Part.ORIGIN, cx, y) + 4;
            scrolling(p, x, y, w, bottom - 22, sy -> {
                int yy = words(p, Component.translatable("living.origin." + id + ".desc"), x, sy, w, Desk.INK, a) + 4;
                for (String part : new String[] {"start", "parents", "quest"}) {
                    yy = words(p, Component.translatable("living.origin." + id + "." + part), x, yy, w, Desk.INK_DIM, a) + 3;
                }
                return yy;
            });
        }
        reroll(p, "origin_dice", rerollText("creator.noirm.origin.reroll", "creator.noirm.origin.no_rerolls", state().originRerollsLeft()), state().originRerollsLeft(),
                reel.spinning(), x, bottom - 18, w, CreatorPackets.Action.Kind.REROLL_ORIGIN, Component.translatable("creator.noirm.origin.reroll_tip"));
    }

    private void moment(Pad p, Childhood.View moment, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        // the picture is painted from left to right
        int seen = Math.round(w * Math.min(1f, open * 1.05f));
        g.enableScissor(x, y - 4, x + seen, y + 80);
        y += Signs.scene(g, moment.id(), x, y - 3, w, 0.92f) + 2;
        g.disableScissor();
        String chosen = screen.answer(moment.id());
        int top = y;
        scrolling(p, x, top, w, bottom, sy -> {
            int yy = words(p, Component.translatable(moment.key()), x, sy, w, Desk.INK, open) + 6;
            for (Childhood.ChoiceView choice : moment.choices()) {
                boolean on = choice.id().equals(chosen);
                String key = moment.key() + "." + choice.id();
                Component does = does(choice);
                List<net.minecraft.util.FormattedCharSequence> says = p.font.split(Component.translatable(key), w - 18);
                List<net.minecraft.util.FormattedCharSequence> then = on ? p.font.split(Component.translatable(key + ".then"), w - 18) : List.of();
                int sh = 9 + says.size() * 10 + (on ? then.size() * 10 + 1 : 0) + 11;
                strip(p, "answer_" + choice.id(), x, yy, w, sh, on, () -> {
                    screen.answer(moment.id(), choice.id());
                    CreatorSounds.brush();
                });
                int ty = yy + 5;
                for (var line : says) {
                    g.drawString(p.font, line, x + 9, ty, on ? Desk.RED : Desk.INK, false);
                    ty += 10;
                }
                if (on) {
                    ty += 1;
                    for (var line : then) {
                        g.drawString(p.font, line, x + 9, ty, Desk.INK_DIM, false);
                        ty += 10;
                    }
                }
                g.drawString(p.font, Desk.fitted(p.font, does, w - 18), x + 9, ty + 1, Desk.INK_DIM, false);
                yy += sh + 3;
            }
            return yy;
        });
    }

    static Component does(Childhood.ChoiceView choice) {
        MutableComponent out = effects(choice.perks());
        if (choice.ryo() > 0) {
            if (!choice.perks().isEmpty()) {
                out.append(", ");
            }
            out.append(Component.translatable("creator.noirm.childhood.ryo", choice.ryo()).withStyle(s -> s.withColor(GOOD & 0xFFFFFF)));
        }
        return out;
    }
}
