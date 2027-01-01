package com.noirm.client.creator;

import com.noirm.clan.Bloodline;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanTrait;
import com.noirm.clan.Nature;
import com.noirm.client.run.WorldTableSkin;
import com.noirm.creator.CharacterCreator;
import com.noirm.creator.CreatorPackets;
import com.noirm.creator.CreatorPackets.RollView;
import com.noirm.creator.NinjaNames;
import com.noirm.run.RunSettings;
import com.noirm.traits.Perk;
import com.noirm.traits.ProfileSync;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Who you are: your clan (the scroll of crests, every roll kept), your gifts and flaws, your name. */
final class YouPage extends FatePage {
    private static final int FATHER = 0xFF2C5D8F;
    private static final int MOTHER = 0xFF9A3E72;
    static final String[] STATS = {"res", "tai", "spd", "ctl", "wil"};
    /** The most a stat bar shows. */
    private static final float FULL = 20f;

    private enum Leaf {
        CLAN("clan"), GIFTS("gifts"), CHAKRA("chakra"), NAME("name");

        final String key;

        Leaf(String key) {
            this.key = key;
        }
    }

    final Reel reel = new Reel();
    private Leaf leaf = Leaf.CLAN;
    /** The clan that stays while the other one is spun; "": both go. Kept until it is let go or gone from the roll. */
    private String kept = "";
    /** The spin running now changes only the partner of {@link #kept}. */
    private boolean partner;
    /** Another roll the mouse rests on, laid beside the kept one. */
    private int beside = -1;
    /** The gifts fall one after the other. */
    float gifts = 1000f;
    private final List<String> ideas = new ArrayList<>();
    private final RandomSource random = RandomSource.create();

    YouPage(CreatorScreen screen) {
        super(screen);
    }

    static List<Reel.Cell> cells(int seed) {
        List<Reel.Cell> out = new ArrayList<>(Crests.clans().stream().map(Reel.Cell::clan).toList());
        for (int i = 0; i < 24; i++) { // and the clans only this world has
            out.add(Reel.Cell.clan("someone" + (seed + i * 7)));
        }
        return out;
    }

    void spin() {
        RollView roll = screen.roll();
        if (roll != null) {
            boolean second = partner && roll.mixed() && roll.clanId().equals(kept); // the scroll shows the one that changed
            int[] seconds = state().run().secondTiers();
            reel.spin(cells(roll.clanId().hashCode()), Reel.Cell.clan(second ? roll.blood().second() : roll.clanId()),
                    second ? state().chosen() < seconds.length ? seconds[state().chosen()] : 0 : tierOf(state().chosen()));
        }
    }

    /** Another kept roll was chosen: the scroll shows it at once. */
    void rest() {
        partner = false;
        RollView roll = screen.roll();
        if (roll != null && !reel.blank()) {
            reel.rest(Reel.Cell.clan(roll.clanId()), tierOf(state().chosen()));
        }
    }

    private int tierOf(int roll) {
        int[] tiers = state().run().clanTiers();
        return roll >= 0 && roll < tiers.length ? tiers[roll] : 0;
    }

    @Override
    void opened() {
        super.opened();
        if (reel.blank()) {
            spin();
        }
    }

    private static final Parts.View NEAR = new Parts.View(1.5f, 0.72f, 18f);

    /** From close by; all of you when your chakra burns. */
    Parts.View view() {
        return leaf == Leaf.CHAKRA ? new Parts.View(0.92f, 0.5f, 12f) : NEAR;
    }

    private void show(Leaf to) {
        if (leaf != to) {
            reel.skip();
            leaf = to;
            turn();
            gifts = to == Leaf.GIFTS ? 0f : gifts;
            screen.look(view());
        }
    }

    @Override
    boolean next() {
        if (leaf == Leaf.NAME) {
            return false;
        }
        show(Leaf.values()[leaf.ordinal() + 1]);
        return true;
    }

    @Override
    boolean back() {
        if (leaf == Leaf.CLAN) {
            return false;
        }
        show(Leaf.values()[leaf.ordinal() - 1]);
        return true;
    }

    @Override
    void draw(Pad p, int x, int y, int w, int h) {
        int bottom = y + h - 12;
        y = heading(p, "step.you", Component.translatable("creator.noirm.you.title"), x, y, w);
        int cx = x + 3;
        for (Leaf l : Leaf.values()) {
            cx += p.word("you_" + l.key, Component.translatable("creator.noirm.you." + l.key), cx, y, l == leaf, () -> show(l)) + 14;
        }
        y += 14;
        Desk.draw(p.g, "line", x, y - 1, w, 3, 0x605A3A22);
        y += 6;
        RollView roll = screen.roll();
        if (roll == null) {
            words(p, Component.translatable("creator.noirm.clan.none"), x, y, w, Desk.INK_FAINT, 1f);
            return;
        }
        switch (leaf) {
            case CLAN -> clan(p, roll, x, y, w, bottom);
            case GIFTS -> gifts(p, roll, x, y, w, bottom);
            case CHAKRA -> chakra(p, roll, x, y, w, bottom);
            case NAME -> name(p, roll, x, y, w, bottom);
        }
    }

    // ------------------------------------------------------------ the clan

    private void clan(Pad p, RollView roll, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        reel.draw(p, x, y, w);
        y += Reel.HEIGHT + 6;
        float a = reel.shown();
        y = pair(p, roll, x, y, w);
        List<RollView> rolls = state().rolls();
        if (rolls.size() > 1) {
            y = kept(p, rolls, x, y, w);
        }
        if (a > 0f) {
            RollView other = beside >= 0 && beside < rolls.size() && beside != state().chosen() ? rolls.get(beside) : null;
            if (other != null) {
                compare(p, roll, other, x, y, w);
            } else {
                int top = y;
                scrolling(p, x, top, w, bottom - 22, sy -> about(p, roll, x, sy, w, a));
            }
        }
        if (locked(roll)) {
            lockedSpin(p, roll, x, bottom - 18, w);
            return;
        }
        partner &= reel.spinning();
        reroll(p, "clan_dice", rerollText("creator.noirm.genetics.reroll", "creator.noirm.genetics.no_rerolls", state().rerollsLeft()), state().rerollsLeft(), reel.spinning(),
                x, bottom - 18, w, CreatorPackets.Action.Kind.REROLL, Component.translatable("creator.noirm.you.reroll_tip"));
    }

    private boolean locked(RollView roll) {
        return roll.mixed() && !kept.isEmpty() && (kept.equals(roll.clanId()) || kept.equals(roll.blood().second()));
    }

    /** The two clans of a mixed child, each with a seal: pressed, that clan stays and the next spin changes only the other. */
    private int pair(Pad p, RollView roll, int x, int y, int w) {
        if (!roll.mixed()) {
            return y;
        }
        GuiGraphics g = p.g;
        int half = (w - 14) / 2;
        int h = 20;
        for (int side = 0; side < 2; side++) {
            String id = side == 0 ? roll.clanId() : roll.blood().second();
            String name = side == 0 ? roll.clanName() : roll.secondName();
            int px = x + side * (half + 14);
            boolean on = kept.equals(id);
            boolean hidden = reel.spinning() && !(partner && on);
            boolean over = p.over(px, y, half, h);
            float a = p.glow("pair" + side, over && !reel.spinning());
            Desk.nine(g, on ? "tile_chosen" : "tile", px, y, half, h, 6, 1f);
            if (a > 0f && !on) {
                Desk.nine(g, "tile_hover", px, y, half, h, 6, a * 0.3f);
            }
            if (hidden) {
                Signs.draw(g, "unknown", px + 4, y + 3, 14, Desk.INK_FAINT);
            } else {
                Crests.draw(g, id, px + 4, y + 3, 14, on ? Desk.RED : Desk.INK);
                Desk.ink(g, p.font, Component.literal(Desk.fit(p.font, name, half - 40)), px + 22, y + 6, half - 40, on ? Desk.RED : Desk.INK);
            }
            padlock(g, px + half - 14, y + 5, on, on ? Desk.RED : a > 0f ? Desk.INK : Desk.INK_FAINT);
            p.area(px, y, half, h, reel.spinning() ? null : () -> kept = on ? "" : id,
                    Component.translatable(on ? "creator.noirm.you.let_go" : "creator.noirm.you.keep", name),
                    Component.translatable("creator.noirm.you.keep_tip", CharacterCreator.LOCKED_SPIN_COST));
        }
        Desk.centred(g, p.font, "×", x + w / 2, y + 6, Desk.INK_FAINT, false);
        return y + h + 5;
    }

    private static void padlock(GuiGraphics g, int x, int y, boolean shut, int argb) {
        g.fill(x, y + 4, x + 8, y + 10, argb);
        g.fill(x + 1, y + 1, x + 2, y + 4, argb);
        g.fill(x + 2, y, x + 6, y + 1, argb);
        g.fill(x + 6, y + 1, x + 7, shut ? y + 4 : y + 2, argb);
        g.fill(x + 3, y + 6, x + 5, y + 8, Desk.BONE);
    }

    /** The dice while a clan is kept: dearer, and it says what stays. */
    private void lockedSpin(Pad p, RollView roll, int x, int y, int w) {
        boolean second = kept.equals(roll.blood().second());
        int left = state().rerollsLeft() + state().run().sharedLeft();
        int cost = CharacterCreator.LOCKED_SPIN_COST;
        Component text = left >= cost ? Component.translatable("creator.noirm.you.locked_spin", second ? roll.secondName() : roll.clanName(), cost, left)
                : Component.translatable("creator.noirm.you.locked_short", cost, left);
        p.button("clan_dice", "dice", Component.literal(Desk.fit(p.font, text.getString(), w - 24)), x, y, w, 17, true, left >= cost && !reel.spinning(), () -> {
            partner = true;
            screen.send(CreatorPackets.Action.Kind.REROLL_PARTNER, second ? 1 : 0);
        }, text, Component.translatable("creator.noirm.you.locked_tip"));
    }

    /** Every roll as its crest; the kept one ringed. */
    private int kept(Pad p, List<RollView> rolls, int x, int y, int w) {
        GuiGraphics g = p.g;
        int size = 22;
        int fit = Math.max(1, w / (size + 3));
        int from = Math.max(0, Math.min(state().chosen(), rolls.size() - fit));
        int shown = Math.min(rolls.size() - from, fit);
        int cx = x + (w - shown * (size + 3) + 3) / 2;
        beside = -1;
        for (int i = from; i < from + shown; i++) {
            RollView r = rolls.get(i);
            boolean on = i == state().chosen();
            boolean hidden = on && reel.spinning(); // not before the scroll says it
            int at = i;
            boolean over = p.over(cx, y, size, size);
            float a = p.glow("kept" + i, over);
            Desk.nine(g, on ? "tile_chosen" : "tile", cx, y, size, size, 6, 1f);
            if (hidden) {
                Signs.draw(g, "unknown", cx + 4, y + 3, 14, Desk.INK_FAINT);
            } else {
                Crests.draw(g, r.clanId(), cx + 3, y + 2, size - 6, WorldTableSkin.TIER_INK[Mth.clamp(tierOf(i), 0, 5)]);
            }
            if (on) {
                Desk.draw(g, "ring", cx - 2, y - 2, size + 4, size + 4);
            } else if (a > 0f) {
                Desk.nine(g, "tile_hover", cx, y, size, size, 6, a * 0.3f);
            }
            if (over && !reel.spinning()) {
                beside = i;
            }
            p.area(cx, y, size, size, on ? null : () -> screen.send(CreatorPackets.Action.Kind.CHOOSE, at));
            cx += size + 3;
        }
        return y + size + 7;
    }

    /** Two rolls beside each other: the kept one and the one the mouse rests on. */
    private void compare(Pad p, RollView kept, RollView other, int x, int y, int w) {
        GuiGraphics g = p.g;
        int half = (w - 40) / 2;
        int left = x + half / 2;
        int right = x + w - half / 2;
        int mid = x + w / 2;
        for (int side = 0; side < 2; side++) {
            RollView r = side == 0 ? kept : other;
            int cx = side == 0 ? left : right;
            Crests.draw(g, r.clanId(), cx - 11, y, 22, side == 0 ? Desk.RED : Desk.INK);
            Desk.centred(g, p.font, Desk.fit(p.font, r.clanName(), half + 18), cx, y + 25, side == 0 ? Desk.RED : Desk.INK, false);
            int nx = cx;
            List<Nature> natures = r.natureList();
            nx -= natures.size() * 11 / 2;
            for (Nature n : natures) {
                g.drawString(p.font, n.kanji(), nx + 1, y + 36, ink(n.color()), false);
                nx += 11;
            }
            if (!r.kekkeiGenkai().isEmpty()) {
                Desk.centred(g, p.font, Desk.fit(p.font, Component.translatable("creator.noirm.genetics.kekkei." + r.kekkeiGenkai()).getString(), half + 18), cx, y + 47, 0xFF7A2E8A, false);
            }
        }
        Desk.centred(g, p.font, Component.translatable("creator.noirm.you.or").getString(), mid, y + 8, Desk.INK_FAINT, false);
        boolean blood = !kept.kekkeiGenkai().isEmpty() || !other.kekkeiGenkai().isEmpty();
        int ty = y + (blood ? 59 : 51);
        for (int i = 0; i < 5; i++) {
            int a = Math.round(kept.stats()[i]);
            int b = Math.round(other.stats()[i]);
            Desk.centred(g, p.font, Component.translatable("creator.noirm.stat." + STATS[i]).getString(), mid, ty, Desk.INK_DIM, false);
            number(p, a, a >= b, mid - 26, ty, -1);
            number(p, b, b >= a, mid + 26, ty, 1);
            ty += blood ? 11 : 12;
        }
        ty += 2;
        for (int side = 0; side < 2; side++) {
            RollView r = side == 0 ? kept : other;
            Component line = Component.translatable("creator.noirm.you.compare_line", r.perks().size(), r.talents().size());
            Desk.centred(g, p.font, Desk.fit(p.font, line.getString(), w / 2 - 6), side == 0 ? x + w / 4 : x + w * 3 / 4, ty, Desk.INK_DIM, false);
        }
        Desk.centred(g, p.font, Component.translatable("creator.noirm.genetics.pick").getString(), mid, ty + 11, Desk.INK_FAINT, false);
    }

    private static void number(Pad p, int value, boolean better, int x, int y, int side) {
        String text = "" + value;
        int w = p.font.width(text);
        p.g.drawString(p.font, text, side < 0 ? x - w : x, y, better ? GOOD : Desk.INK_FAINT, false);
        int bar = Math.round(46 * Math.min(1f, value / FULL));
        int bx = side < 0 ? x - w - 4 - bar : x + w + 4;
        p.g.fill(bx, y + 2, bx + bar, y + 6, better ? 0xFF6E8F3E : 0xFFB79A6A);
    }

    private int about(Pad p, RollView roll, int x, int y, int w, float a) {
        GuiGraphics g = p.g;
        int chosen = state().chosen();
        // the name, large, both clans of a mixed child
        String name = roll.clanName() + (roll.mixed() ? " × " + roll.secondName() : "") + (roll.blood() != null && roll.blood().rarePair() ? " ★" : "");
        float k = Math.min(1.5f, w / (float) p.font.width(name));
        int cx = x + w / 2;
        Desk.scaled(g, p.font, name, cx - p.font.width(name) * k / 2f, y, k, Desk.alpha(Desk.INK, Math.max(a, 0.03f)), false);
        y += 15;
        if (chosen >= 0 && chosen < state().run().clanChances().length) {
            y = odds(p, state().run().clanChances()[chosen], tierOf(chosen), RunSettings.Part.CLAN, cx, y);
        }
        y += 3;
        Component flavour = roll.canon() ? Component.translatable("clan.noirm." + roll.clanId() + ".desc") : Component.translatable("creator.noirm.clan.generated");
        y = words(p, flavour, x, y, w, Desk.INK, a) + 4;
        // its natures and its kekkei genkai
        int nx = x;
        for (Map.Entry<Integer, Float> e : roll.natures()) {
            if (e.getKey() < 0 || e.getKey() >= Nature.values().length) {
                continue;
            }
            Nature n = Nature.values()[e.getKey()];
            String strength = e.getValue() >= Clan.PRIMARY_AFFINITY ? "nature.noirm.strength.primary" : e.getValue() >= Clan.SECONDARY_AFFINITY ? "nature.noirm.strength.secondary"
                    : "nature.noirm.strength.trained";
            Component word = Component.translatable(n.translationKey());
            int ww = p.font.width(word) + 15;
            if (nx + ww > x + w) {
                nx = x;
                y += 12;
            }
            g.drawString(p.font, n.kanji(), nx, y, ink(n.color()), false);
            g.drawString(p.font, word, nx + 11, y, ink(n.color()), false);
            p.area(nx, y - 1, ww - 4, 11, null, Component.translatable(n.translationKey()), Component.translatable(strength));
            nx += ww;
        }
        y += 13;
        if (!roll.kekkeiGenkai().isEmpty()) {
            Desk.icon(g, "eyes", x, y - 1, 10, 0xFF7A2E8A);
            Desk.ink(g, p.font, Component.translatable("creator.noirm.genetics.kekkei." + roll.kekkeiGenkai()), x + 14, y, w - 14, 0xFF7A2E8A);
            y += 12;
        }
        y = stats(p, roll, x, y, w, a) + 4;
        y = parents(p, roll, x, y, w);
        y = blood(p, roll, x, y, w);
        y = missed(p, roll, x, y, w);
        if (!roll.clanJutsu().isEmpty()) {
            MutableComponent jutsu = Component.empty();
            for (String raw : roll.clanJutsu()) {
                ResourceLocation id = ResourceLocation.tryParse(raw);
                if (id != null) {
                    jutsu.append(jutsu.getSiblings().isEmpty() ? "" : ", ").append(Component.translatable("jutsu." + id.getNamespace() + "." + id.getPath().replace('/', '.')));
                }
            }
            int top = y;
            y = words(p, Component.translatable("creator.noirm.clan.jutsu", jutsu), x, y, w, Desk.GOLD_INK, a) + 3;
            p.area(x, top, w, y - top, null, Component.translatable("creator.noirm.clan.jutsu_tip"));
        }
        return com.noirm.client.aburame.NestCard.draw(g, p.font, x, y, w, roll);
    }

    /** Five bars, the clan's share of each in red. */
    private int stats(Pad p, RollView roll, int x, int y, int w, float a) {
        int bw = w - 96;
        for (int i = 0; i < 5; i++) {
            float value = roll.stats()[i];
            int base = Math.min(Math.round(value), roll.base()[i]);
            Desk.ink(p.g, p.font, Component.translatable("creator.noirm.stat_name." + STATS[i]), x, y, 76, Desk.INK_DIM);
            int bx = x + 78;
            float grow = Mth.clamp(a * 1.6f - i * 0.12f, 0f, 1f);
            p.g.fill(bx, y + 2, bx + bw, y + 7, 0x305A3A22);
            int full = Math.round(bw * Math.min(1f, value / FULL) * grow);
            int own = Math.round(bw * Math.min(1f, base / FULL) * grow);
            p.g.fill(bx, y + 2, bx + full, y + 7, Desk.RED);
            p.g.fill(bx, y + 2, bx + own, y + 7, Desk.INK_DIM);
            String text = "" + Math.round(value);
            p.g.drawString(p.font, text, x + w - p.font.width(text), y, Desk.INK, false);
            int bonus = Math.round(value - roll.base()[i]);
            p.area(x, y - 1, w, 11, null, Component.translatable("creator.noirm.stat_line", Component.translatable("creator.noirm.stat_name." + STATS[i]), Math.round(value), roll.base()[i], bonus));
            y += 11;
        }
        return y;
    }

    private static boolean father(RollView roll, byte source) {
        return (source == Bloodline.DOMINANT) == roll.blood().fatherDominant();
    }

    private int parents(Pad p, RollView roll, int x, int y, int w) {
        Bloodline blood = roll.blood();
        if (blood == null || blood.dominant().isEmpty()) {
            return y;
        }
        GuiGraphics g = p.g;
        int half = w / 2 - 3;
        if (roll.mixed()) {
            String father = blood.fatherDominant() ? roll.clanName() + " ★" : roll.secondName();
            String mother = blood.fatherDominant() ? roll.secondName() : roll.clanName() + " ★";
            Desk.ink(g, p.font, Component.translatable("bloodline.noirm.father_of", father), x, y, half, FATHER);
            Desk.ink(g, p.font, Component.translatable("bloodline.noirm.mother_of", mother), x + half + 6, y, half, MOTHER);
            p.area(x, y - 1, w, 11, null, Component.translatable("bloodline.noirm.dominant_tip", roll.clanName()), Component.translatable("bloodline.noirm.perks_tip"));
        } else {
            Desk.ink(g, p.font, Component.translatable("bloodline.noirm.pure", roll.clanName()), x, y, w - 20, Desk.INK_DIM);
            p.area(x, y - 1, w - 20, 11, null, Component.translatable("bloodline.noirm.pure_tip"));
        }
        y += 12;
        if (blood.chakraColor() != 0) {
            g.fill(x, y, x + 14, y + 8, 0xFF2A1A14);
            g.fill(x + 1, y + 1, x + 13, y + 7, 0xFF000000 | blood.chakraColor());
            Desk.ink(g, p.font, Component.translatable("bloodline.noirm.chakra"), x + 19, y, w - 19, Desk.INK_DIM);
            p.area(x, y - 1, w, 11, null, Component.translatable("bloodline.noirm.chakra_tip"));
            y += 12;
        }
        if (!blood.dormantKekkei().isEmpty()) {
            y = told(p, Component.translatable("bloodline.noirm.dormant_line", Component.translatable("creator.noirm.genetics.kekkei." + blood.dormantKekkei())), "bloodline.noirm.dormant_tip", 0xFF6A3E9C, x, y, w);
        }
        if (!blood.special().isEmpty()) {
            y = told(p, Component.translatable("bloodline.noirm.special_line", Component.translatable("bloodline.noirm.special." + blood.special())), "bloodline.noirm.special." + blood.special() + ".desc", Desk.GOLD_INK, x, y, w);
        }
        if (blood.rarePair()) {
            y = told(p, Component.translatable("bloodline.noirm.rare_line"), "bloodline.noirm.rare_tip", 0xFF7A2E8A, x, y, w);
        }
        return y;
    }

    private int told(Pad p, Component line, String tip, int argb, int x, int y, int w) {
        Desk.ink(p.g, p.font, line, x, y, w, argb);
        p.area(x, y - 1, w, 11, null, line, Component.translatable(tip));
        return y + 12;
    }

    private int blood(Pad p, RollView roll, int x, int y, int w) {
        GuiGraphics g = p.g;
        g.drawString(p.font, Component.translatable("creator.noirm.clan.blood"), x, y, Desk.INK, false);
        y += 12;
        if (roll.perks().isEmpty()) {
            Desk.ink(g, p.font, Component.translatable("creator.noirm.clan.no_perks"), x, y, w, Desk.INK_FAINT);
            y += 11;
        }
        for (Map.Entry<Perk, Float> e : roll.perks().entrySet()) {
            Perk perk = e.getKey();
            boolean good = perk.good(e.getValue());
            g.drawString(p.font, good ? "+" : "−", x, y, good ? GOOD : BAD, false);
            Component line = Component.translatable(perk.translationKey(), perk.format(e.getValue()));
            int room = w - 10;
            List<Component> tip = new ArrayList<>(List.of(line, Component.translatable(perk.translationKey() + ".desc")));
            if (roll.mixed()) {
                byte source = source(roll, perk);
                boolean special = source == Bloodline.SPECIAL;
                Component tag = Component.translatable(special ? "bloodline.noirm.tag.special" : father(roll, source) ? "bloodline.noirm.tag.father" : "bloodline.noirm.tag.mother");
                g.drawString(p.font, tag, x + w - p.font.width(tag), y, special ? Desk.GOLD_INK : father(roll, source) ? FATHER : MOTHER, false);
                room -= p.font.width(tag) + 4;
            }
            Desk.ink(g, p.font, line, x + 10, y, room, good ? GOOD : BAD);
            p.area(x, y - 1, w, 11, null, tip);
            y += 11;
        }
        for (ClanTrait trait : roll.traitList()) {
            Desk.icon(g, "star", x, y, 8, Desk.GOLD_INK);
            Desk.ink(g, p.font, Component.translatable(trait.translationKey()), x + 10, y, w - 10, Desk.INK_DIM);
            y += 11;
        }
        return y + 3;
    }

    /** Where this perk's (largest) share came from. */
    private static byte source(RollView roll, Perk perk) {
        byte best = Bloodline.DOMINANT;
        float most = -1f;
        for (Bloodline.PerkPick pick : roll.blood().picks()) {
            if (pick.kept() && pick.source() != Bloodline.DORMANT && perk == Perk.byKey(pick.key()) && Math.abs(pick.value()) > most) {
                most = Math.abs(pick.value());
                best = pick.source();
            }
        }
        return best;
    }

    /** "Not inherited: 4 perks"; hover for which. */
    private int missed(Pad p, RollView roll, int x, int y, int w) {
        if (!roll.mixed()) {
            return y;
        }
        List<Component> tip = new ArrayList<>(List.of(Component.translatable("bloodline.noirm.missed_title")));
        int lost = 0;
        int held = 0;
        for (Bloodline.PerkPick pick : roll.blood().picks()) {
            Perk perk = Perk.byKey(pick.key());
            if (perk == null || pick.kept() && pick.source() != Bloodline.DORMANT) {
                continue;
            }
            MutableComponent line = Component.translatable(perk.translationKey(), perk.format(pick.value()));
            if (pick.kept()) {
                held++;
                tip.add(Component.literal("◇ ").append(line).append(Component.translatable("bloodline.noirm.held")));
            } else {
                lost++;
                tip.add(Component.literal("✗ ").append(line).append(" (" + (pick.source() == Bloodline.DOMINANT ? roll.clanName() : roll.secondName()) + ")"));
            }
        }
        if (lost + held > 0) {
            Desk.ink(p.g, p.font, Component.translatable("bloodline.noirm.missed", lost, held), x, y, w, Desk.INK_FAINT);
            p.area(x, y - 1, w, 11, null, tip);
            y += 13;
        }
        return y;
    }

    // ------------------------------------------------------------ the chakra

    private String tried;

    /** The texture that burns round the figure: the one the mouse rests on, or yours; null when the leaf is another one. */
    String chakra() {
        if (leaf != Leaf.CHAKRA) {
            tried = null;
            return null;
        }
        return tried != null ? tried : screen.chakra();
    }

    /** Its colour is the blood's, its shape is yours to pick. */
    private void chakra(Pad p, RollView roll, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        tried = null;
        scrolling(p, x, y, w, bottom, sy -> {
            int yy = words(p, Component.translatable("creator.noirm.chakra.about"), x, sy, w, Desk.INK, open) + 5;
            int rgb = roll.blood() == null || roll.blood().chakraColor() == 0 ? Wisps.PLAIN : roll.blood().chakraColor();
            g.fill(x, yy, x + 14, yy + 8, 0xFF2A1A14);
            g.fill(x + 1, yy + 1, x + 13, yy + 7, 0xFF000000 | rgb);
            Desk.ink(g, p.font, Component.translatable("bloodline.noirm.chakra"), x + 19, yy, w - 19, Desk.INK_DIM);
            yy += 14;
            yy = shape(p, "", Component.translatable("creator.noirm.chakra.born"), Component.translatable("creator.noirm.chakra.born.tip"), Component.empty(), x, yy, w);
            for (com.noirm.creator.Childhood.ChoiceView c : state().chakras()) {
                yy = shape(p, c.id(), Component.translatable("chakra.noirm.texture." + c.id()), Component.translatable("creator.noirm.chakra." + c.id()), ChildhoodPage.does(c), x, yy, w);
            }
            float rare = state().rareChakra();
            return rare <= 0f ? yy : words(p, Component.translatable("creator.noirm.chakra.rare", Math.round(1f / rare)), x, yy + 3, w, Desk.INK_FAINT, open) + 2;
        });
    }

    private int shape(Pad p, String id, Component name, Component how, Component does, int x, int y, int w) {
        boolean on = screen.chakra().equals(id);
        int h = 27;
        boolean over = p.shows(y, h) && p.over(x, y, w, h);
        float a = p.glow("shape_" + id, over);
        Desk.nine(p.g, on ? "tile_chosen" : "tile", x, y, w, h, 8, 1f);
        if (a > 0f && !on) {
            Desk.nine(p.g, "tile_hover", x, y, w, h, 8, a);
        }
        if (over) {
            tried = id;
        }
        String title = name.getString();
        title = title.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + title.substring(1);
        p.g.drawString(p.font, title, x + 7, y + 5, on ? Desk.RED : Desk.INK, false);
        float k = 0.75f;
        float dw = p.font.width(does) * k;
        p.g.pose().pushPose();
        p.g.pose().translate(x + w - 7 - dw, y + 6, 0);
        p.g.pose().scale(k, k, 1f);
        p.g.drawString(p.font, does, 0, 0, Desk.INK_DIM, false);
        p.g.pose().popPose();
        Desk.scaled(p.g, p.font, Desk.fit(p.font, how.getString(), Math.round((w - 14) / k)), x + 7, y + 16, k, Desk.INK_DIM, false);
        p.area(x, y, w, h, () -> screen.chakra(id));
        return y + h + 3;
    }

    // ------------------------------------------------------------ gifts and flaws

    private void gifts(Pad p, RollView roll, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        gifts += p.dt;
        y = words(p, Component.translatable("creator.noirm.clan.talents_note"), x, y, w, Desk.INK_FAINT, open) + 4;
        int top = y;
        scrolling(p, x, top, w, bottom - 22, sy -> {
            int yy = sy;
            if (roll.talents().isEmpty()) {
                yy = words(p, Component.translatable("talent.noirm.none"), x, yy, w, Desk.INK_DIM, 1f);
            }
            int i = 0;
            for (ProfileSync.TalentView t : roll.talents()) {
                float a = Mth.clamp((gifts - i * 9f) / 10f, 0f, 1f);
                if (a > 0f && gifts - i * 9f - p.dt <= 0f) {
                    CreatorSounds.brush();
                }
                i++;
                List<net.minecraft.util.FormattedCharSequence> what = p.font.split(t.description(), w - 20);
                List<net.minecraft.util.FormattedCharSequence> does = t.hidden() ? List.of() : p.font.split(effects(t.modifiers()), w - 20);
                int hh = 20 + what.size() * 10 + does.size() * 10;
                int ox = x + Math.round((1f - a) * (1f - a) * 40);
                if (a > 0f) {
                    Desk.nine(g, "strip", ox, yy, w, hh, 6, a);
                    int ink = t.hidden() ? Desk.INK_FAINT : ink(t.color());
                    g.fill(ox + 5, yy + 6, ox + 7, yy + hh - 8, ink);
                    int ty = yy + 5;
                    Desk.ink(g, p.font, t.name(), ox + 11, ty, w - 90, ink);
                    String kind = t.kindLine().getString();
                    Desk.scaled(g, p.font, kind, ox + w - 8 - p.font.width(kind) * 0.75f, ty + 1, 0.75f, Desk.INK_FAINT, false);
                    ty += 11;
                    for (var line : what) {
                        g.drawString(p.font, line, ox + 11, ty, Desk.INK_DIM, false);
                        ty += 10;
                    }
                    for (var line : does) {
                        g.drawString(p.font, line, ox + 11, ty, Desk.INK_DIM, false);
                        ty += 10;
                    }
                }
                yy += hh + 3;
            }
            return yy;
        });
        // the sets seen, and the dice
        int bw = w;
        if (roll.talentSets() > 1) {
            bw = w - 62;
            int px = x + w - 58;
            int by = bottom - 18;
            p.button("set_back", "back", null, px, by, 17, 17, false, roll.talentSet() > 0, () -> screen.send(CreatorPackets.Action.Kind.CHOOSE_TALENTS, roll.talentSet() - 1));
            Component count = Component.literal(roll.talentSet() + 1 + "/" + roll.talentSets());
            Desk.centred(g, p.font, count.getString(), px + 29, by + 5, Desk.INK, false);
            p.area(px + 18, by, 22, 17, null, Component.translatable("creator.noirm.genetics.talent_sets", roll.talentSet() + 1, roll.talentSets()));
            p.button("set_next", "next", null, px + 41, by, 17, 17, false, roll.talentSet() < roll.talentSets() - 1, () -> screen.send(CreatorPackets.Action.Kind.CHOOSE_TALENTS, roll.talentSet() + 1));
        }
        reroll(p, "gift_dice", rerollText("creator.noirm.genetics.talent_reroll", "creator.noirm.genetics.no_talent_rerolls", state().talentRerollsLeft()), state().talentRerollsLeft(), false,
                x, bottom - 18, bw, CreatorPackets.Action.Kind.TALENT_REROLL, Component.translatable("creator.noirm.you.gift_tip"));
    }

    // ------------------------------------------------------------ the name

    private void name(Pad p, RollView roll, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        y = words(p, Component.translatable("creator.noirm.name.lead"), x, y, w, Desk.INK_FAINT, open) + 12;
        int cx = x + w / 2;
        String own = screen.name();
        // written as large as it fits: the clan's name, then yours
        String clan = roll.clanName();
        float k = Math.min(1.5f, (w - 10) / (float) p.font.width(clan));
        Desk.scaled(g, p.font, clan, cx - p.font.width(clan) * k / 2f, y, k, Desk.INK_DIM, false);
        y += 17;
        boolean blink = Util.getMillis() / 500 % 2 == 0;
        String shown = own.isEmpty() && !blink ? " " : own;
        float big = Math.min(2.6f, (w - 26) / (float) Math.max(1, p.font.width(own.isEmpty() ? "M" : own)));
        float tw = p.font.width(shown) * big;
        Desk.scaled(g, p.font, shown, cx - tw / 2f, y, big, Desk.INK, false);
        if (blink) {
            int bx = Math.round(cx + p.font.width(own) * big / 2f) + 2;
            g.fill(bx, y - 1, bx + 2, y + Math.round(8 * big), Desk.RED);
        }
        y += 25;
        Desk.draw(g, "brush", x + 14, y, w - 28, 7, Desk.alpha(Desk.RED, 0.85f));
        y += 14;
        Desk.centred(g, p.font, Component.translatable("creator.noirm.name.type").getString(), cx, y, Desk.INK_FAINT, false);
        y += 18;
        if (ideas.isEmpty()) {
            think();
        }
        g.drawString(p.font, Component.translatable("creator.noirm.name.ideas"), x, y, Desk.INK, false);
        p.inkIcon("name_dice", "dice", x + w - 14, y - 3, 13, false, this::think, Component.translatable("creator.noirm.name.more"));
        y += 15;
        int step = w / 3;
        for (int i = 0; i < ideas.size(); i++) {
            String idea = ideas.get(i);
            int ix = x + i % 3 * step + (step - p.font.width(idea)) / 2;
            p.word("idea" + i, Component.literal(idea), ix, y + i / 3 * 17, idea.equals(own), () -> {
                screen.name(idea);
                CreatorSounds.brush();
            });
        }
        words(p, Component.translatable("creator.noirm.name.note"), x, bottom - 20, w, Desk.INK_FAINT, 1f);
    }

    private void think() {
        ideas.clear();
        for (int i = 0; i < 60 && ideas.size() < 12; i++) {
            String n = NinjaNames.random(random, screen.woman());
            if (!ideas.contains(n)) {
                ideas.add(n);
            }
        }
    }

    @Override
    boolean typed(char c) {
        if (leaf != Leaf.NAME || Character.isISOControl(c)) {
            return false;
        }
        String was = screen.name();
        String now = was + c;
        if (now.codePointCount(0, now.length()) <= NinjaNames.LONGEST && (Character.isLetter(c) || !was.isEmpty() && (c == ' ' || c == '-' || c == '\''))) {
            screen.name(was.isEmpty() ? now.toUpperCase(java.util.Locale.ROOT) : now);
        }
        return true;
    }

    @Override
    boolean key(int key) {
        if (leaf != Leaf.NAME) {
            return false;
        }
        String own = screen.name();
        if (key == GLFW.GLFW_KEY_BACKSPACE && !own.isEmpty()) {
            screen.name(own.substring(0, own.offsetByCodePoints(own.length(), -1)));
            return true;
        }
        return key == GLFW.GLFW_KEY_BACKSPACE;
    }
}
