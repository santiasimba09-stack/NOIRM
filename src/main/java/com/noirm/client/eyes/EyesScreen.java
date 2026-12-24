package com.noirm.client.eyes;

import com.noirm.client.ClientPowers;
import com.noirm.client.MangekyoEffects;
import com.noirm.client.heart.HeartCandle;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.combat.GarouStyle;
import com.noirm.dojutsu.CopyLedger;
import com.noirm.dojutsu.EyeGrowth.Moment;
import com.noirm.dojutsu.EyePackets;
import com.noirm.dojutsu.EyeSync;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.SharinganAwakening;
import com.noirm.dojutsu.TomoeTree;
import com.noirm.genjutsu.GenjutsuLook;
import com.noirm.vfx.VfxSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * The Eyes screen (sneak + the eye key): the skill tree, drawn as the eye itself ({@link EyeTreeView}); your eye, big and
 * turning, with its tomoe, its strain and the look of its genjutsu; the moments that bring a tomoe; and the ledger of everything the eyes have seen.
 */
public final class EyesScreen extends Screen implements NoirmStyled {
    private enum Tab { TREE, WHEEL, HEART, MOMENTS, LEDGER }

    private record Hit(int x, int y, int w, int h, Runnable act, Component tip) {}

    private static final int MAX_W = 470, MAX_H = 316, SIDE = 128, ROW = 22;
    private static final int RED = 0xFFD02028;
    private static Tab tab = Tab.TREE;

    private final ScreenMotion motion = new ScreenMotion();
    private final HoverTracker hover = new HoverTracker();
    private final List<Hit> hits = new ArrayList<>();
    private int left, top, w, h, scroll;
    private long openedAt = System.currentTimeMillis();
    private final EyeTreeView tree = new EyeTreeView();

    public EyesScreen() {
        super(Component.translatable("screen.noirm.eyes"));
    }

    @Override
    protected void init() {
        w = Math.min(MAX_W, width - 16);
        h = Math.min(MAX_H, height - 8);
        left = (width - w) / 2;
        top = (height - h) / 2;
        if (!motion.started()) {
            motion.open();
            ClientGrowth.askLedger();
        }
    }

    @Override
    public void tick() {
        motion.tick();
    }

    @Override
    public void onClose() {
        motion.close(super::onClose);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** The wheel only has a page once it has begun to turn. */
    private static Tab[] tabs() {
        boolean wheel = com.noirm.client.rinnegan.WheelPage.any();
        if (tab == Tab.WHEEL && (!wheel || com.noirm.client.rinnegan.ClientRinne.has())) {
            tab = Tab.TREE;
        }
        return java.util.Arrays.stream(Tab.values()).filter(t -> t != Tab.WHEEL || wheel).toArray(Tab[]::new);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        hits.clear();
        motion.scrim(g, width, height);
        motion.begin(g);
        Ui.panel(g, left, top, w, h);
        EyePackets.Growth now = ClientGrowth.now();
        int x = left + Theme.S5, y = top + Theme.S4, inner = w - 2 * Theme.S5;
        Component note = now.stage() == 0 ? null : now.free() > 0 ? Component.translatable("screen.noirm.eyes.points", now.free())
                : copies(now.copies());
        Ui.header(g, font, x, y, inner, "眼", Theme.SEAL, title, note, now.free() > 0 ? Theme.GOLD : Theme.TEXT_DIM);
        y += 24;
        Tab[] tabs = tabs();
        boolean whole = tab == Tab.TREE && now.stage() > 0 || tab == Tab.WHEEL || tab == Tab.HEART; // the tree is an eye of its own and takes the whole panel, so does the candle
        if (!whole) {
            side(g, x, y, SIDE, top + h - Theme.S4 - y, now, mx, my);
        }
        int cx = whole ? x : x + SIDE + Theme.S4, cw = whole ? inner : inner - SIDE - Theme.S4;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            int sx = Ui.segX(cx, cw, i, tabs.length), sw = Ui.segW(cw, i, tabs.length);
            Ui.segment(g, font, cx, y, cw, 16, i, tabs.length, Component.translatable("screen.noirm.eyes.tab." + t.name().toLowerCase(java.util.Locale.ROOT)),
                    tab == t, hover.get(HoverTracker.key(1, i), mx, my, sx, y, sw, 16), RED);
            hits.add(new Hit(sx, y, sw, 16, () -> {
                if (t == Tab.WHEEL && com.noirm.client.rinnegan.ClientRinne.has()) { // rings have a screen of their own
                    com.noirm.client.rinnegan.RinneScreen.open(null);
                    return;
                }
                tab = t;
                scroll = 0;
                openedAt = System.currentTimeMillis();
            }, null));
        }
        int cy = y + 21, ch = top + h - Theme.S4 - cy;
        switch (tab) {
            case TREE -> {
                if (whole) {
                    tree.render(g, font, cx, cy, cw, ch, mx, my, now);
                }
            }
            case WHEEL -> com.noirm.client.rinnegan.WheelPage.render(g, font, cx, cy, cw, ch, mx, my);
            case HEART -> HeartCandle.render(g, font, cx, cy, cw, ch);
            case MOMENTS -> moments(g, cx, cy, cw, ch, now);
            case LEDGER -> ledger(g, cx, cy, cw, ch, mx, my);
        }
        motion.end(g);
        super.render(g, mx, my, partial);
        for (Hit hit : hits) {
            if (hit.tip() != null && Ui.in(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                g.renderTooltip(font, font.split(hit.tip(), 210), mx, my);
            }
        }
    }

    private static Component copies(int count) {
        int rank = CopyLedger.titleFor(count);
        Component text = Component.translatable("screen.noirm.eyes.copies", count);
        return rank < 0 ? text : Component.translatable("title.noirm.copy." + rank).append(" · ").append(text);
    }

    // ---------------------------------------------------------------- the eye

    private void side(GuiGraphics g, int x, int y, int sw, int sh, EyePackets.Growth now, int mx, int my) {
        Ui.well(g, x, y, sw, sh);
        EyeSync.EyeState eyes = ClientEyes.state();
        float cx = x + sw / 2f, cy = y + 38;
        float time = (System.currentTimeMillis() % 1000000) / 1000f;
        float since = (System.currentTimeMillis() - openedAt) / 1000f;
        float open = now.stage() == 0 ? 0.10f + 0.05f * Mth.sin(time * 1.3f) : Mth.clamp(since * 3f, 0f, 1f) * blink(time);
        g.enableScissor(x + 1, y + 1, x + sw - 1, y + 76);
        IrisArt.almond(g, cx, cy, 52, 27, open, 0xFFEDE6DC, 1f);
        var powers = ClientPowers.get();
        if (now.stage() > 0) {
            // the pupil follows the mouse a little
            float lookX = Mth.clamp((mx - cx) / 60f, -5f, 5f), lookY = Mth.clamp((my - cy) / 60f, -2.5f, 2.5f);
            boolean mangekyo = powers != null && powers.mangekyo();
            if (mangekyo) {
                MangekyoEffects.drawPattern(g, cx + lookX, cy + lookY, 48, powers.mangekyoPattern(), time * 25f, 1f);
            } else {
                IrisArt.mine(g, cx + lookX, cy + lookY, 24, now.stage(), time * 0.7f, 1f);
            }
        } else {
            IrisArt.halo(g, cx, cy, 0, 24, 0xFF1A1010, 0xFF2E2220, 1f);
        }
        IrisArt.lids(g, cx, cy, 53, 30, open, Theme.WELL, 1f);
        g.disableScissor();
        int ty = y + 80;
        int tw = sw - 2 * Theme.S3, tx = x + Theme.S3;
        if (now.stage() == 0) {
            Component line = Component.translatable(now.pressure() >= 0 ? "screen.noirm.eyes.asleep" : "screen.noirm.eyes.none");
            ty = Ui.wrap(g, font, line, tx, ty, tw, y + sh - 26, Theme.TEXT_DIM);
            if (now.pressure() >= 0) {
                Ui.bar(g, tx, ty + 3, tw, 3, now.pressure() / SharinganAwakening.MAX_PRESSURE, RED);
            }
        } else {
            Ui.textCentered(g, font, Component.translatable("screen.noirm.eyes.stage", now.stage()).getString(), x + sw / 2, ty, Theme.TEXT);
            ty += 12;
            if (now.nextXp() > 0) {
                int from = Sharingan.STAGE_XP[now.stage()];
                Ui.bar(g, tx, ty, tw, 3, (now.xp() - from) / (float) (now.nextXp() - from), RED);
                ty += 6;
                ty = Ui.wrap(g, font, now.waiting() ? Component.translatable("screen.noirm.eyes.waiting")
                        : Component.translatable("screen.noirm.eyes.xp", now.xp(), now.nextXp()), tx, ty, tw, ty + 32, now.waiting() ? Theme.RED : Theme.TEXT_DIM);
            } else {
                Ui.bar(g, tx, ty, tw, 3, Math.floorMod(now.xp() - Sharingan.STAGE_XP[3], TomoeTree.XP_PER_POINT) / (float) TomoeTree.XP_PER_POINT, RED);
                ty = Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.full"), tx, ty + 6, tw, ty + 32, Theme.TEXT_DIM);
            }
            if (now.shockSeconds() > 0) {
                ty = Ui.wrap(g, font, Component.translatable("hud.noirm.eyes.shock", clock(now.shockSeconds())), tx, ty + 1, tw, ty + 24, Theme.AMBER);
            }
            if (powers != null && powers.mangekyo()) {
                strain(g, tx, ty + 2, tw, eyes);
            }
        }
        if (now.stage() > 0 && ty < y + sh - 66) {
            looks(g, tx, y + sh - 64, tw, now, mx, my);
        }
        boolean shown = VfxSettings.eyeIcons();
        int volume = VfxSettings.eyeVolume(), vy = y + sh - 32;
        Component loud = Component.translatable("screen.noirm.eyes.volume");
        g.drawString(font, Ui.fit(font, loud, tw - 34), tx + 2, vy + 3, hover.get(HoverTracker.key(2, 1), mx, my, tx, vy, tw, 13) > 0.5f ? Theme.TEXT : Theme.TEXT_DIM, false);
        for (int i = 1; i <= 4; i++) {
            Ui.surface(g, tx + tw - 34 + i * 7, vy + 11 - i * 2, 5, 1 + i * 2, volume >= i * 25 ? RED : Theme.alpha(Theme.TEXT_FAINT, 0.5f));
        }
        hits.add(new Hit(tx, vy, tw, 13, () -> VfxSettings.set("eye_volume", String.valueOf(volume >= 100 ? 0 : volume / 25 * 25 + 25)),
                Component.translatable("screen.noirm.eyes.volume.tip", volume)));
        int by = y + sh - 17;
        Component label = Component.translatable("screen.noirm.eyes.icons");
        Ui.toggle(g, font, tx, by, tw, 13, label, shown, hover.get(HoverTracker.key(2, 0), mx, my, tx, by, tw, 13), RED);
        hits.add(new Hit(tx, by, tw, 13, () -> VfxSettings.set("eyes", String.valueOf(!shown)), Component.translatable("screen.noirm.eyes.icons.tip")));
    }

    /** Both eyes' strain, side by side (the right eye on the left, as you'd face them). */
    private void strain(GuiGraphics g, int x, int y, int bw, EyeSync.EyeState eyes) {
        int half = (bw - 4) / 2;
        Ui.bar(g, x, y, half, 3, eyes.right().blind() ? 1f : eyes.right().strain() / 100f, eyes.right().blind() ? 0xFF606060 : Theme.AMBER);
        Ui.bar(g, x + half + 4, y, half, 3, eyes.left().blind() ? 1f : eyes.left().strain() / 100f, eyes.left().blind() ? 0xFF606060 : Theme.AMBER);
    }

    private static float blink(float time) {
        float t = time % 5.3f;
        return t < 0.16f ? Math.abs(t - 0.08f) / 0.08f : 1f;
    }

    static String clock(int seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    // ---------------------------------------------------------------- the tree

    /** Which of the four looks your genjutsu has: a row of four, the closed ones dark (docs/WAVE_BOTH_EYES.md). */
    private int looks(GuiGraphics g, int x, int y, int tw, EyePackets.Growth now, int mx, int my) {
        GenjutsuLook[] looks = GenjutsuLook.values();
        g.drawString(font, Ui.fit(font, Component.translatable("screen.noirm.eyes.looks"), tw), x, y, Theme.TEXT_DIM, false);
        y += 11;
        int cw = (tw - 6) / looks.length;
        String[] glyphs = {"鴉", "花", "水", "月"};
        int[] tints = {0xFFD02028, 0xFFF08AB0, 0xFF5A80B0, 0xFFE05030};
        for (GenjutsuLook look : looks) {
            int i = look.ordinal(), bx = x + i * (cw + 2);
            boolean open = look.stage() <= (now.mangekyo() ? 4 : now.stage()), on = now.look() == i;
            float hv = hover.get(HoverTracker.key(5, i), mx, my, bx, y, cw, 18);
            Ui.roundRect(g, bx, y, cw, 18, on ? Theme.mix(Theme.RAISED, tints[i], 0.5f) : Theme.mix(Theme.RAISED, Theme.RAISED_HOVER, open ? hv : 0));
            Ui.textCentered(g, font, glyphs[i], bx + cw / 2, y + 5, open ? on ? Theme.TEXT : tints[i] : Theme.alpha(Theme.TEXT_FAINT, 0.5f));
            Component tip = Component.translatable("genjutsu.noirm.look." + look.key());
            if (!open) {
                tip = tip.copy().append("\n").append(Component.translatable(look.stage() == 4 ? "screen.noirm.eyes.needs_mangekyo" : "screen.noirm.eyes.needs_tomoe", look.stage()));
            }
            hits.add(new Hit(bx, y, cw, 18, open ? () -> ClientGrowth.look(look) : null, tip));
        }
        return y + 20;
    }

    // ---------------------------------------------------------------- the moments

    private void moments(GuiGraphics g, int x, int y, int tw, int th, EyePackets.Growth now) {
        y = Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.moments"), x, y, tw, y + 20, Theme.TEXT_DIM) + 3;
        int rh = Math.min(26, (top + h - Theme.S4 - y) / Moment.values().length);
        for (Moment m : Moment.values()) {
            boolean had = ClientGrowth.had(m);
            Ui.roundRect(g, x, y, tw, rh - 2, had ? Theme.mix(Theme.RAISED, RED, 0.28f) : Theme.RAISED);
            IrisArt.halo(g, x + 9, y + (rh - 2) / 2f, had ? 0 : 3, 5, had ? RED : Theme.HAIRLINE, had ? RED : Theme.HAIRLINE, 1f);
            Component name = Component.translatable("eyemoment.noirm." + m.key());
            g.drawString(font, name, x + 19, y + (rh > 20 ? 3 : (rh - 10) / 2), had ? Theme.TEXT : now.waiting() ? Theme.GOLD : Theme.TEXT, false);
            if (rh > 20) {
                Ui.text(g, font, Component.translatable("eyemoment.noirm." + m.key() + ".how"), x + 19, y + 13, tw - 23, Theme.TEXT_DIM);
            }
            hits.add(new Hit(x, y, tw, rh - 2, null, Component.translatable("eyemoment.noirm." + m.key() + ".how")));
            y += rh;
        }
    }

    // ---------------------------------------------------------------- the ledger

    private void ledger(GuiGraphics g, int x, int y, int tw, int th, int mx, int my) {
        List<EyePackets.Line> lines = ClientGrowth.ledger();
        if (lines.isEmpty()) {
            Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.ledger_empty"), x, y + 4, tw, y + th, Theme.TEXT_DIM);
            return;
        }
        int rows = th / ROW;
        scroll = Mth.clamp(scroll, 0, Math.max(0, lines.size() - rows));
        for (int i = 0; i < rows && scroll + i < lines.size(); i++) {
            EyePackets.Line line = lines.get(scroll + i);
            int ry = y + i * ROW;
            Ui.row(g, x, ry, tw - 5, ROW - 2, hover.get(HoverTracker.key(4, i), mx, my, x, ry, tw - 5, ROW - 2), line.copied(), RED);
            ResourceLocation id = ResourceLocation.tryParse(line.id());
            Component name = id == null ? Component.literal(line.id()) : line.move() ? GarouStyle.moveName(id) : Sharingan.jutsuName(id);
            Component state = Component.translatable(line.move() ? "screen.noirm.eyes.move" : line.copied() ? "screen.noirm.eyes.copied"
                    : line.missing() ? "screen.noirm.eyes.no_nature" : "screen.noirm.eyes.watched", line.watches(), line.needed());
            int sw = font.width(state);
            Ui.text(g, font, name, x + 6, ry + 2, tw - 20 - sw, line.copied() ? Theme.TEXT : Theme.TEXT_DIM);
            g.drawString(font, state, x + tw - 11 - sw, ry + 2, line.copied() ? Theme.RED : line.missing() ? Theme.AMBER : Theme.TEXT_FAINT, false);
            Ui.text(g, font, Component.translatable("screen.noirm.eyes.from", line.from(), line.day()), x + 6, ry + 11, tw - 18, Theme.TEXT_FAINT);
        }
        Ui.scrollbar(g, x + tw - 2, y, rows * ROW, scroll, rows, lines.size(), RED);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == Tab.LEDGER) {
            scroll -= (int) Math.signum(delta) * 2;
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (Hit hit : hits) {
            if (hit.act() != null && Ui.in(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                UiSounds.click();
                hit.act().run();
                return true;
            }
        }
        if (tab == Tab.TREE && button == 0 && tree.press(mx, my)) {
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        tree.release();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (minecraft != null && com.noirm.client.PowerKeys.SHARINGAN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
