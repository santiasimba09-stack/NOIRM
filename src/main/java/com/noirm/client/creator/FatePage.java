package com.noirm.client.creator;

import com.noirm.client.run.WorldTableSkin;
import com.noirm.client.ui.Theme;
import com.noirm.creator.CreatorPackets;
import com.noirm.run.RunOdds;
import com.noirm.run.RunSettings;
import com.noirm.traits.Perk;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.function.IntUnaryOperator;

/** A page of the steps before and after the Look: what they share. */
abstract class FatePage {
    static final int GOOD = 0xFF3F6B2A;
    static final int BAD = 0xFFA8321E;

    final CreatorScreen screen;
    private float scroll;
    private float scrollTo;
    private int tall;
    private int room;
    /** Comes in when the page is opened or turned. */
    float open;

    FatePage(CreatorScreen screen) {
        this.screen = screen;
    }

    abstract void draw(Pad p, int x, int y, int w, int h);

    /** The next leaf of this page; false when it was the last. */
    boolean next() {
        return false;
    }

    /** The leaf before; false when it was the first. */
    boolean back() {
        return false;
    }

    /** Called when the step is opened, from the step before or after it. */
    void opened() {
        turn();
    }

    boolean typed(char c) {
        return false;
    }

    boolean key(int key) {
        return false;
    }

    /** Another leaf. */
    void turn() {
        open = 0f;
        scroll = 0f;
        scrollTo = 0f;
        CreatorSounds.page();
    }

    boolean scrolled(double delta) {
        scrollTo -= (float) delta * 26f;
        return tall > room;
    }

    CreatorPackets.State state() {
        return screen.state();
    }

    // ------------------------------------------------------------ the page's furniture

    /** The step's sign and name, large, on a line. Returns the y below. */
    int heading(Pad p, String sign, Component name, int x, int y, int w) {
        open += (1f - open) * Math.min(1f, 0.13f * p.dt);
        Signs.draw(p.g, sign, x, y + 7, 19, Desk.INK);
        Desk.scaled(p.g, p.font, name.getString(), x + 24, y + 11, 1.5f, Desk.INK, false);
        Desk.draw(p.g, "line", x, y + 27, w, 4, 0xC05A3A22);
        return y + 35;
    }

    /** What is longer than its place: drawn by {@code content} (from a y to the y below it), scrolled by the wheel. */
    void scrolling(Pad p, int x, int top, int w, int bottom, IntUnaryOperator content) {
        room = bottom - top;
        scrollTo = Mth.clamp(scrollTo, 0, Math.max(0, tall - room));
        scroll += (scrollTo - scroll) * Math.min(1f, 0.3f * p.dt);
        int start = top - Math.round(scroll) + Math.round((1f - open) * 7);
        p.clip(x - 6, top, w + 12, bottom);
        tall = content.applyAsInt(start) - start;
        p.unclip();
        if (tall > room) {
            int bar = Math.max(16, room * room / tall);
            int by = top + Math.round((room - bar) * scroll / Math.max(1, tall - room));
            p.g.fill(x + w + 4, top, x + w + 5, bottom, 0x30402010);
            p.g.fill(x + w + 3, by, x + w + 6, by + bar, 0x905A3A22);
        }
    }

    /** "Jōnin, 1 in 74 (1.4 %)" in the tier's ink, centred. */
    int odds(Pad p, float chance, int tier, RunSettings.Part part, int cx, int y) {
        if (chance > 0f) {
            RunSettings.Tier t = tier(tier);
            Component line = Component.translatable("creator.noirm.run.odds_line", Component.translatable("run.noirm.tier." + t.key()), RunOdds.oneIn(chance), RunOdds.percent(chance));
            Desk.centred(p.g, p.font, line.getString(), cx, y, WorldTableSkin.TIER_INK[t.ordinal()], false);
            int w = p.font.width(line);
            p.area(cx - w / 2, y - 1, w, 10, null, Component.translatable("run.noirm.tier." + t.key() + ".desc"));
            y += 11;
        }
        if (state().run().pity() && part != null && state().run().misses(part) > 0) {
            Component line = Component.translatable("creator.noirm.run.pity_line", Math.round(state().run().misses(part) * RunSettings.PITY_STEP * 100));
            Desk.centred(p.g, p.font, line.getString(), cx, y, Desk.GOLD_INK, false);
            y += 11;
        }
        return y;
    }

    static RunSettings.Tier tier(int ordinal) {
        RunSettings.Tier[] all = RunSettings.Tier.values();
        return all[Mth.clamp(ordinal, 0, all.length - 1)];
    }

    boolean canReroll(int own) {
        return own > 0 || state().run().sharedLeft() > 0;
    }

    /** "Reroll (3 left)", "Reroll (shared, 2 left)" or "No rerolls left". */
    Component rerollText(String key, String none, int own) {
        if (own > 0) {
            return Component.translatable(key, own);
        }
        int shared = state().run().sharedLeft();
        return shared > 0 ? Component.translatable("creator.noirm.run.shared_reroll", shared) : Component.translatable(none);
    }

    void reroll(Pad p, String id, Component text, int own, boolean waiting, int x, int y, int w, CreatorPackets.Action.Kind kind, Component tip) {
        boolean can = canReroll(own) && !waiting;
        p.button(id, "dice", Component.literal(Desk.fit(p.font, text.getString(), w - 24)), x, y, w, 17, true, can, () -> screen.send(kind, 0), text, tip);
    }

    /** What a gift or an answer does: "+6 stamina, +4 % chakra regen", good in green, bad in red. */
    static MutableComponent effects(Map<Perk, Float> perks) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (Map.Entry<Perk, Float> e : perks.entrySet()) {
            if (!first) {
                out.append(Component.literal(", ").withStyle(s -> s.withColor(Desk.INK_FAINT & 0xFFFFFF)));
            }
            first = false;
            out.append(Component.translatable(e.getKey().translationKey(), e.getKey().format(e.getValue()))
                    .withStyle(s -> s.withColor((e.getKey().good(e.getValue()) ? GOOD : BAD) & 0xFFFFFF)));
        }
        return out;
    }

    /** A colour made for dark ground, as ink on paper. */
    static int ink(int bright) {
        return Theme.mix(0xFF000000 | bright, 0xFF1A0E08, 0.48f);
    }

    /** Wrapped words that come in one after the other as the page opens. */
    int words(Pad p, Component text, int x, int y, int w, int argb, float a) {
        return Desk.words(p.g, p.font, text, x, y, w, argb & 0xFFFFFF | Math.max(5, Math.round((argb >>> 24) * Mth.clamp(a, 0f, 1f))) << 24);
    }

    /** A strip of paper to choose; {@code sign} may be null. */
    static void strip(Pad p, String id, int x, int y, int w, int h, boolean chosen, Runnable click, Component... tip) {
        boolean over = p.over(x, y, w, h);
        float a = p.glow(id, over);
        GuiGraphics g = p.g;
        Desk.nine(g, chosen ? "strip_chosen" : "strip", x, y, w, h, 6, 1f);
        if (!chosen && a > 0f) {
            Desk.nine(g, "strip_hover", x, y, w, h, 6, a);
        }
        p.area(x, y, w, h, click, tip);
    }
}
