package com.noirm.client.creator;

import com.noirm.creator.CreatorPackets;
import com.noirm.dna.Births;
import com.noirm.run.RunSettings;
import net.minecraft.network.chat.Component;

import java.util.List;

/** What your body is: the first thing fate rolls. */
final class BirthPage extends FatePage {
    private static final List<String> KNOWN = List.of("village", "test_subject", "perfect_clone", "rejects_nothing", "hashirama_survivor", "born_strong", "frail_birth",
            "mutant", "sage_touched", "early_awakening", "engineered_body", "kama_born", "amado_lab_child");

    final Reel reel = new Reel();

    BirthPage(CreatorScreen screen) {
        super(screen);
    }

    static List<Reel.Cell> cells() {
        return KNOWN.stream().map(b -> Reel.Cell.sign("birth." + b)).toList();
    }

    void spin() {
        reel.spin(cells(), Reel.Cell.sign("birth." + state().birth()), state().run().birthTier());
    }

    @Override
    void opened() {
        super.opened();
        if (reel.blank() && !state().birth().isEmpty()) {
            spin();
        }
    }

    @Override
    void draw(Pad p, int x, int y, int w, int h) {
        int bottom = y + h - 12;
        y = heading(p, "step.birth", Component.translatable("creator.noirm.birth.title"), x, y, w);
        y = words(p, Component.translatable("creator.noirm.birth.lead"), x, y - 1, w, Desk.INK_FAINT, open) + 4;
        reel.draw(p, x, y, w);
        y += Reel.HEIGHT + 9;
        String id = state().birth();
        float a = reel.shown();
        if (!id.isEmpty() && a > 0f) {
            int cx = x + w / 2;
            String name = Component.translatable("birth.noirm." + id).getString();
            float k = Math.min(1.5f, w / (float) p.font.width(name));
            Desk.scaled(p.g, p.font, name, cx - p.font.width(name) * k / 2f, y, k, Desk.alpha(Desk.INK, Math.max(a, 0.03f)), false);
            y += 16;
            y = odds(p, state().run().birthChance(), state().run().birthTier(), RunSettings.Part.BIRTH, cx, y) + 4;
            int top = y;
            scrolling(p, x, top, w, bottom - 42, sy -> {
                int yy = sy;
                if (id.equals("perfect_clone")) {
                    int plus = Births.cloneStats(id, state().birthQuality());
                    yy = words(p, Component.translatable("creator.noirm.birth.quality_line", Math.round(state().birthQuality() * 100), plus), x, yy, w, GOOD, a) + 3;
                }
                yy = words(p, Component.translatable("birth.noirm." + id + ".desc"), x, yy, w, Desk.INK, a) + 6;
                return words(p, Component.translatable("creator.noirm.birth.note"), x, yy, w, Desk.INK_FAINT, a);
            });
        }
        boolean waiting = reel.spinning();
        Component text = rerollText("creator.noirm.birth.reroll", "creator.noirm.birth.no_rerolls", state().birthRerollsLeft());
        reroll(p, "birth_dice", text, state().birthRerollsLeft(), waiting, x, bottom - 18, w, CreatorPackets.Action.Kind.REROLL_BIRTH, Component.translatable("creator.noirm.birth.reroll_tip"));
        if (state().originRerollsLeft() > 0) {
            Component trade = Component.translatable("creator.noirm.birth.trade", state().originRerollsLeft());
            p.button("birth_trade", "scales", Component.literal(Desk.fit(p.font, trade.getString(), w - 24)), x, bottom - 38, w, 17, false, !waiting,
                    () -> screen.send(CreatorPackets.Action.Kind.TRADE_FOR_BIRTH, 0), trade, Component.translatable("creator.noirm.birth.trade_tip"));
        }
    }
}
