package com.noirm.client.workout;

import com.noirm.Noirm;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.UiSounds;
import com.noirm.network.NoirmNetwork;
import com.noirm.workout.Body;
import com.noirm.workout.CrewPlans;
import com.noirm.workout.Exercise;
import com.noirm.workout.Exercise.Part;
import com.noirm.workout.GymPackets;
import com.noirm.workout.GymWish;
import com.noirm.workout.Journal;
import com.noirm.workout.Montage;
import com.noirm.workout.Programme;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** The training journal: a small book with the body and the week, the records, a master's programme and the crew, and the promises somebody makes to themselves. */
public final class JournalScreen extends Screen {
    private static final ResourceLocation BOOK = Noirm.id("textures/gui/gym/journal.png");
    private static final int W = 384, H = 236, INK = 0xFF2B201B, FADED = 0xFF7C6A55, RED = 0xFF9E2B20, GOLD = 0xFF9A6A12, LINE = 0x55402E22;
    private static final String[] PAGES = {"body", "records", "plan", "promise"};
    private static final String[] VOWS = {"pushup", "situp", "squat", "pullup", "burpee", "press", "deadlift", "post", "crawl", "climb"};
    private static final int[] HOW_MANY = {50, 100, 250, 500, 1000, 2500};
    /** The page it was left at. */
    private static int page;

    private record Hit(int x, int y, int w, int h, Runnable go) {}

    private CompoundTag tag;
    private final List<Hit> hits = new ArrayList<>();
    private int x0, y0, scroll, vow, many = 2, mx, my;
    private long quitAt;
    private long turnedAt;

    private JournalScreen(CompoundTag tag) {
        super(Component.translatable("journal.noirm.title"));
        this.tag = tag;
    }

    public static void open(CompoundTag tag) {
        Minecraft mc = Minecraft.getInstance();
        if (tag == null) {
            return;
        }
        if (mc.screen instanceof JournalScreen s) {
            s.tag = tag;
        } else {
            UiSounds.open();
            mc.setScreen(new JournalScreen(tag));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        x0 = (width - W) / 2;
        y0 = Math.max(2, (height - H) / 2 - 4);
    }

    private static void wish(GymWish wish, int n, String word) {
        NoirmNetwork.sendToServer(new GymPackets.Wish(wish, n, word));
    }

    // ------------------------------------------------------------ writing

    private void write(GuiGraphics g, Component c, int x, int y, int color) {
        g.drawString(font, c, x, y, color, false);
    }

    private void write(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x, y, color, false);
    }

    private void right(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x - font.width(s), y, color, false);
    }

    private int wrapped(GuiGraphics g, Component c, int x, int y, int w, int color) {
        for (FormattedCharSequence line : font.split(c, w)) {
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    private String fit(String s, int w) {
        return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - font.width("…")) + "…";
    }

    /** A heading with a stroke of ink under it. */
    private int head(GuiGraphics g, String key, int x, int y, int w) {
        write(g, Component.translatable("journal.noirm." + key), x, y, INK);
        for (int i = 0; i < w; i += 3) { // the brush runs dry
            float k = i / (float) w;
            g.fill(x + i, y + 10 + (i * 7 % 11 == 0 ? 1 : 0), x + i + 3, y + 11 + (k < 0.5f ? 1 : 0), Theme.alpha(INK, 0.85f - 0.75f * k));
        }
        return y + 17;
    }

    private void button(GuiGraphics g, Component label, int x, int y, int w, boolean can, int color, Runnable go) {
        boolean over = can && mx >= x && mx < x + w && my >= y && my < y + 14;
        g.fill(x, y, x + w, y + 14, over ? 0x30402010 : 0x14402010);
        g.fill(x, y + 13, x + w, y + 14, Theme.alpha(can ? color : FADED, over ? 1f : 0.55f));
        String s = fit(label.getString(), w);
        write(g, s, x + (w - font.width(s)) / 2, y + 3, can ? over ? RED : color : Theme.alpha(FADED, 0.7f));
        if (can) {
            hits.add(new Hit(x, y, w, 14, go));
        }
    }

    private void bar(GuiGraphics g, int x, int y, int w, float part, int color) {
        g.fill(x, y, x + w, y + 3, 0x33402E22);
        g.fill(x, y, x + Math.round(w * Mth.clamp(part, 0f, 1f)), y + 3, color);
    }

    private static String number(float f) {
        return String.format(Locale.ROOT, "%.1f", f);
    }

    // ------------------------------------------------------------ pages

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        hits.clear();
        mx = mouseX;
        my = mouseY;
        float turned = Mth.clamp((System.currentTimeMillis() - turnedAt) / 260f, 0f, 1f);
        g.fill(0, 0, width, height, 0x8C0A0706);
        for (int i = 0; i < PAGES.length; i++) { // ribbons at the top
            Component c = Component.translatable("journal.noirm.page." + PAGES[i]);
            int w = 78, x = x0 + 22 + i * (w + 8) + (i > 1 ? 10 : 0), y = y0 - (i == page ? 4 : 0);
            boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y0 + 18;
            g.fill(x, y, x + w, y0 + 20, i == page ? 0xFF8C2A20 : over ? 0xFF6E2A22 : 0xFF4A211C);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFE0C0);
            String s = fit(c.getString(), w - 6);
            write(g, s, x + (w - font.width(s)) / 2, y + 4, i == page ? 0xFFF6E9D2 : 0xFFC9AE94);
            int to = i;
            hits.add(new Hit(x, y, w, 18, () -> {
                if (page != to) {
                    page = to;
                    scroll = 0;
                    turnedAt = System.currentTimeMillis();
                    minecraft.player.playSound(net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 0.8f, 1f);
                }
            }));
        }
        g.blit(BOOK, x0, y0 + 15, 0, 0, W, H, W, H);
        Body b = GymPackets.MINE;
        int l = x0 + 18, r = x0 + W / 2 + 14, w = W / 2 - 34, y = y0 + 29;
        switch (page) {
            case 0 -> body(g, b, l, r, w, y);
            case 1 -> records(g, b, l, r, w, y);
            case 2 -> plan(g, b, l, r, w, y);
            default -> promise(g, b, l, r, w, y);
        }
        if (turned < 1f) { // a page goes over
            int to = Math.round((W / 2f - 8) * Mth.cos(turned * Mth.HALF_PI));
            g.fill(x0 + W / 2, y0 + 20, x0 + W / 2 + to, y0 + 14 + H - 6, 0xFFE0D0AE);
            g.fill(x0 + W / 2 + Math.max(0, to - 5), y0 + 20, x0 + W / 2 + to, y0 + 14 + H - 6, 0x50402E22);
        }
        super.render(g, mouseX, mouseY, partial);
    }

    private void body(GuiGraphics g, Body b, int l, int r, int w, int y) {
        long now = minecraft.level.getGameTime();
        int top = head(g, "body", l, y, w), row = top;
        float[] tired = new float[4];
        for (Part p : Part.values()) {
            tired[p.ordinal()] = Math.max(b.tired(p), b.strained(p, now) ? 1f : b.sore(p) * 0.8f);
        }
        ink(g, l + 22, top + 40, 74, tired);
        for (Part p : Part.values()) {
            int x = l + 52;
            write(g, p.label(), x, row, INK);
            right(g, number(b.exact(p)), l + w, row, GOLD);
            bar(g, x, row + 10, w - 52, b.exact(p) % 1f, 0xFF8A6A32);
            String how = b.strained(p, now) ? "strained" : b.sore(p) > 0.25f ? "sore" : b.tired(p) > 0.7f ? "spent" : b.tired(p) > 0.3f ? "warm" : "fresh";
            write(g, Component.translatable("journal.noirm.is." + how), x + font.width(p.label()) + 5, row, how.equals("strained") ? RED : FADED);
            row += 20;
        }
        row = top + 86;
        line(g, "streak", Integer.toString(b.streak()), l, row, w);
        line(g, "hands", Math.round(b.hands()) + "", l, row + 11, w);
        line(g, "stored", Math.round(b.stored()) + "", l, row + 22, w);
        line(g, "food", Math.round(b.waiting(false)) + "", l, row + 33, w);
        line(g, "sleep", Math.round(b.waiting(true)) + "", l, row + 44, w);
        wrapped(g, Component.translatable("journal.noirm.hint." + hint(b, now), weakest(b).label()).withStyle(s -> s.withItalic(true)), l, row + 60, w, RED);

        // the curve that goes up
        row = head(g, "curve", r, y, w);
        List<Float> c = new ArrayList<>(b.curve());
        c.add(b.sum());
        int h = 74;
        g.fill(r, row + h, r + w, row + h + 1, 0xAA402E22);
        g.fill(r, row, r + 1, row + h, 0xAA402E22);
        float low = c.stream().min(Float::compare).orElse(0f), high = Math.max(low + 4f, c.stream().max(Float::compare).orElse(1f));
        int beforeX = 0, beforeY = 0;
        for (int i = 0; i < c.size(); i++) {
            int x = r + 4 + (c.size() == 1 ? 0 : Math.round((w - 10) * i / (float) (c.size() - 1))), v = row + h - 6 - Math.round((h - 14) * (c.get(i) - low) / (high - low));
            if (i > 0) {
                stroke(g, beforeX, beforeY, x, v);
            }
            beforeX = x;
            beforeY = v;
        }
        g.fill(beforeX - 1, beforeY - 1, beforeX + 3, beforeY + 3, RED);
        right(g, number(b.sum()), r + w, Math.max(row - 2, beforeY - 11), RED);
        row = head(g, "week", r, row + h + 12, w);
        List<Float> week = new ArrayList<>(b.worked());
        week.add(b.workToday());
        week = week.subList(Math.max(0, week.size() - 7), week.size());
        float most = Math.max(40f, week.stream().max(Float::compare).orElse(1f));
        for (int i = 0; i < 7; i++) {
            int at = i - (7 - week.size()), x = r + 4 + i * ((w - 8) / 7), tall = at < 0 ? 0 : Math.round(44 * week.get(at) / most);
            for (int k = 0; k < tall; k += 2) { // hatched in ink
                g.fill(x + (k / 2 % 2), row + 48 - k, x + 13 + (k / 2 % 2), row + 49 - k, i == 6 ? RED : INK);
            }
            g.fill(x, row + 50, x + 14, row + 51, 0x88402E22);
        }
        write(g, Component.translatable("journal.noirm.today"), r + 4 + 6 * ((w - 8) / 7) - 4, row + 54, FADED);
    }

    private void line(GuiGraphics g, String key, String value, int x, int y, int w) {
        Component c = Component.translatable("journal.noirm." + key);
        write(g, c, x, y, INK);
        int from = x + font.width(c) + 3, to = x + w - font.width(value) - 3;
        for (int i = from; i < to; i += 4) {
            g.fill(i, y + 6, i + 1, y + 7, LINE);
        }
        right(g, value, x + w, y, GOLD);
    }

    private static void stroke(GuiGraphics g, int x0, int y0, int x1, int y1) {
        int n = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= n; i++) {
            int x = x0 + (x1 - x0) * i / n, y = y0 + (y1 - y0) * i / n;
            g.fill(x, y, x + 2, y + 2, INK);
        }
    }

    private static void ink(GuiGraphics g, int cx, int cy, int h, float[] tired) {
        GymHud.figure(g, cx, cy, h, tired, 1f);
    }

    private static Part weakest(Body b) {
        Part least = Part.LEGS;
        for (Part p : Part.values()) {
            least = b.exact(p) < b.exact(least) ? p : least;
        }
        return least;
    }

    /** One line, and only here. */
    private String hint(Body b, long now) {
        for (Part p : Part.values()) {
            if (b.strained(p, now)) {
                return "strained";
            }
        }
        if (Programme.open(minecraft.player, b.programme())) {
            return "programme";
        }
        if (b.waiting(false) > 60f) {
            return "eat";
        }
        if (b.tired() > 0.65f) {
            return "rest";
        }
        if (b.waiting(true) > 220f) {
            return "sleep";
        }
        float sum = b.sum() / 4f;
        return b.exact(weakest(b)) < sum * 0.8f ? "weak" : b.streak() == 0 ? "begin" : "fresh";
    }

    private void records(GuiGraphics g, Body b, int l, int r, int w, int y) {
        int row = head(g, "mine", l, y, w), rows = 16;
        List<Map.Entry<String, Float>> all = new ArrayList<>(b.records().entrySet());
        all.removeIf(e -> !I18n.exists("record.noirm." + e.getKey()));
        scroll = Mth.clamp(scroll, 0, Math.max(0, all.size() - rows));
        if (all.isEmpty()) {
            wrapped(g, Component.translatable("journal.noirm.nothing"), l, row, w, FADED);
        }
        for (int i = scroll; i < Math.min(all.size(), scroll + rows); i++) {
            String v = Journal.told(all.get(i).getKey(), all.get(i).getValue());
            write(g, fit(I18n.get("record.noirm." + all.get(i).getKey()).replace(", kilos", "").replace(" in a row", ""), w - font.width(v) - 6), l, row, INK);
            right(g, v, l + w, row, GOLD);
            row += 11;
        }
        if (all.size() > rows) {
            right(g, (scroll + 1) + "–" + Math.min(all.size(), scroll + rows) + " / " + all.size(), l + w, y, FADED);
        }
        row = head(g, "land", r, y, w);
        ListTag land = tag.getList("land", Tag.TAG_COMPOUND);
        for (int i = 0; i < land.size(); i++) {
            CompoundTag one = land.getCompound(i);
            String v = Journal.told(one.getString("key"), one.getFloat("value"));
            boolean mine = one.getBoolean("mine");
            write(g, fit(I18n.get("record.noirm." + one.getString("key")), w - font.width(v) - 6), r, row, INK);
            right(g, v, r + w, row, mine ? GOLD : INK);
            write(g, fit(one.getString("who"), w), r + 6, row + 9, mine ? GOLD : FADED);
            row += 21;
        }
    }

    private void plan(GuiGraphics g, Body b, int l, int r, int w, int y) {
        Programme.Going go = b.programme();
        Programme p = go.programme();
        int row = head(g, "programme", l, y, w);
        if (p == null) {
            row = wrapped(g, Component.translatable("journal.noirm.no_programme"), l, row, w, FADED);
        } else {
            write(g, p.label(), l, row, RED);
            right(g, I18n.get("journal.noirm.day_of", Math.min(p.days(), go.day + 1), p.days()), l + w, row, GOLD);
            bar(g, l, row + 11, w, go.day / (float) p.days(), 0xFF8A6A32);
            row += 19;
            boolean over = go.session >= p.aDay();
            boolean open = Programme.open(minecraft.player, go);
            write(g, over ? I18n.get("journal.noirm.day_over") : I18n.get("journal.noirm.session", go.session + 1, p.aDay(), I18n.get("programme.noirm.hour." + p.from(go.session) / 3000)), l, row, over || !open ? FADED : INK);
            row += 13;
            if (!over) {
                for (Map.Entry<String, Integer> e : p.asks(b, go.day, go.session).entrySet()) {
                    int did = go.did.getOrDefault(e.getKey(), 0);
                    boolean done = did >= e.getValue();
                    write(g, Programme.word(e.getKey()), l + 6, row, done ? GOLD : INK);
                    right(g, did + " / " + e.getValue() + (Programme.metres(e.getKey()) ? " m" : ""), l + w, row, done ? GOLD : INK);
                    bar(g, l + 6, row + 10, w - 6, did / (float) e.getValue(), done ? 0xFFB08430 : 0xFF6E4A36);
                    row += 17;
                }
            }
            row = Math.max(row + 4, y + 118);
            write(g, Component.translatable("journal.noirm.skip"), l, row, INK);
            row += 12;
            int left = p.days() - go.day, each = w / 3;
            String why = tag.getString("skip");
            for (int i = 0; i < Montage.DAYS.length; i++) {
                int days = Math.min(Montage.DAYS[i], left);
                boolean can = why.isEmpty() && (i == 0 || Montage.DAYS[i - 1] < left);
                button(g, Component.translatable("journal.noirm.days", days), l + i * each, row, each - 4, can, INK, () -> {
                    wish(GymWish.JOURNAL, days, "skip");
                    onClose();
                });
            }
            row += 18;
            Component note = why.isEmpty() ? Component.translatable("journal.noirm.skip_note") : Component.Serializer.fromJson(why);
            row = wrapped(g, note == null ? Component.empty() : note, l, row, w, why.isEmpty() ? FADED : RED);
            boolean sure = System.currentTimeMillis() - quitAt < 4000;
            button(g, Component.translatable(sure ? "journal.noirm.sure" : "journal.noirm.quit"), l, y0 + H - 14, 84, true, sure ? RED : FADED, () -> {
                if (System.currentTimeMillis() - quitAt < 4000) {
                    wish(GymWish.JOURNAL, 0, "quit");
                    quitAt = 0;
                } else {
                    quitAt = System.currentTimeMillis();
                }
            });
        }
        row = head(g, "crew", r, y, w);
        ListTag crew = tag.getList("crew", Tag.TAG_COMPOUND);
        if (crew.isEmpty()) {
            wrapped(g, Component.translatable("journal.noirm.no_crew"), r, row, w, FADED);
            return;
        }
        row = wrapped(g, Component.translatable("journal.noirm.crew_note"), r, row, w, FADED) + 4;
        List<String> plans = List.copyOf(CrewPlans.PLANS.keySet());
        for (int i = 0; i < Math.min(8, crew.size()); i++) {
            CompoundTag one = crew.getCompound(i);
            String plan = one.getString("plan");
            write(g, fit(com.noirm.client.science.Paper.who(one.getString("name")), w - 78), r, row + 3, INK);
            button(g, Component.translatable("crewplan.noirm." + (plan.isEmpty() ? "none" : plan)), r + w - 74, row, 74, true, plan.isEmpty() ? FADED : RED,
                    () -> wish(GymWish.PLAN, one.getInt("id"), plans.get((plans.indexOf(plan) + 1) % plans.size())));
            row += 18;
        }
    }

    private void promise(GuiGraphics g, Body b, int l, int r, int w, int y) {
        long day = minecraft.level.getDayTime() / Body.DAY;
        int row = head(g, "daily", l, y, w);
        row = wrapped(g, Component.translatable("journal.noirm.daily_note"), l, row, w, FADED) + 4;
        String[] of = {"pushup", "situp", "squat", "run"};
        for (int i = 0; i < 4; i++) {
            int did = Math.min(Journal.DAILY[i], b.today(i, day));
            boolean done = did >= Journal.DAILY[i];
            write(g, Exercise.get(of[i]).label(), l, row, done ? GOLD : INK);
            right(g, did + " / " + Journal.DAILY[i] + (i == 3 ? " m" : ""), l + w, row, done ? GOLD : INK);
            bar(g, l, row + 10, w, did / (float) Journal.DAILY[i], done ? 0xFFB08430 : 0xFF6E4A36);
            row += 18;
        }
        button(g, Component.translatable(b.daily() ? "journal.noirm.daily_on" : "journal.noirm.daily_off"), l, row + 2, w, true, b.daily() ? GOLD : INK, () -> wish(GymWish.TOGGLE, 0, "daily"));
        row = head(g, "settings", l, y0 + H - 46, w);
        button(g, Component.translatable(b.easy() ? "journal.noirm.easy_on" : "journal.noirm.easy_off"), l, row, w / 2 - 3, true, b.easy() ? GOLD : FADED, () -> wish(GymWish.TOGGLE, 0, "easy"));
        button(g, Component.translatable(b.grows() ? "journal.noirm.grows_on" : "journal.noirm.grows_off"), l + w / 2 + 3, row, w / 2 - 3, true, b.grows() ? GOLD : FADED, () -> wish(GymWish.TOGGLE, 0, "grows"));

        row = head(g, "vow", r, y, w);
        if (b.vowGoal() > 0) {
            Exercise e = Exercise.get(b.vow());
            row = wrapped(g, Component.translatable("journal.noirm.vowed", b.vowGoal(), e == null ? Component.empty() : e.label()), r, row, w, INK) + 6;
            GymHud.number(g, b.vowDone(), r + w / 2f, row + 24, 38f, 0xF49E2B20, 1f);
            bar(g, r, row + 52, w, b.vowDone() / (float) b.vowGoal(), RED);
            wrapped(g, Component.translatable("journal.noirm.vow_break"), r, row + 62, w, FADED);
            return;
        }
        row = wrapped(g, Component.translatable("journal.noirm.vow_note", Journal.VOW_DAYS), r, row, w, FADED) + 6;
        int each = w / 2;
        for (int i = 0; i < VOWS.length; i++) {
            int n = i;
            button(g, Exercise.get(VOWS[i]).label(), r + i % 2 * each, row + i / 2 * 16, each - 4, true, i == vow ? RED : INK, () -> vow = n);
        }
        row += 16 * 5 + 6;
        for (int i = 0; i < HOW_MANY.length; i++) {
            int n = i;
            button(g, Component.literal(Integer.toString(HOW_MANY[i])), r + i * (w / 6), row, w / 6 - 2, true, i == many ? RED : INK, () -> many = n);
        }
        button(g, Component.translatable("journal.noirm.swear"), r, row + 22, w, true, RED, () -> wish(GymWish.VOW, HOW_MANY[many], VOWS[vow]));
    }

    // ------------------------------------------------------------ hands

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        for (Hit h : List.copyOf(hits)) {
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
                UiSounds.click();
                h.go.run();
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double by) {
        scroll -= (int) Math.signum(by) * 2;
        return true;
    }
}
