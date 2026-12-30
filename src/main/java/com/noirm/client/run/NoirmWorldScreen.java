package com.noirm.client.run;

import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.UiSounds;
import com.noirm.run.PendingRunSettings;
import com.noirm.run.RunCatalog;
import com.noirm.run.RunOdds;
import com.noirm.run.RunPreset;
import com.noirm.run.RunSettings;
import com.noirm.run.RunSettings.Category;
import com.noirm.run.RunSettings.Part;
import com.noirm.run.RunSettings.Rule;
import com.noirm.run.RunSettings.Tier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * The NOIRM World screen (docs/WAVE_UNIQUE_RUNS.md, wave 1), opened from Create World: a folding map spread on a dark
 * desk by candlelight. Four tabs set up the run before the world exists: <b>Story</b> (preset, era, canon level,
 * storyteller), <b>Rolls</b> (the creator's rerolls per part, the shared pool, pity), <b>Odds</b> (tier and per-item
 * multipliers with the live chance of every clan, birth, origin and gift) and <b>Rules</b> (world rules and the
 * surprise-quirk chance). The map shows the preset's seal and a one-line summary; Copy and Paste share the setup (and
 * the seed) as a code. The choice waits in {@link PendingRunSettings} until the new world starts.
 */
public final class NoirmWorldScreen extends Screen implements NoirmStyled {
    /** A mod with land of its own can lay the new world's real map on this table (Senrigan does). */
    public interface WorldPicture {
        /** Whether the world being made has that land. */
        boolean has(Screen createWorld);

        /** Draws it into this box. */
        void draw(GuiGraphics g, Screen createWorld, int x, int y, int w, int h, float alpha, boolean over);

        /** The whole map, on a screen of its own. */
        Screen open(Screen createWorld, Screen back);
    }

    public static WorldPicture picture;

    private static final String[] TABS = {"story", "rolls", "odds", "rules"};
    static final float[] MULT_STEPS = {0f, 0.1f, 0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f, 6f, 8f, 10f};
    private static final float[] JIN_STEPS = {0f, 0.01f, 0.02f, 0.03f, 0.05f, 0.08f, 0.10f, 0.15f, 0.20f, 0.25f, 0.5f, 0.75f, 1f};
    private static final float[] QUIRK_STEPS = {0f, 0.1f, 0.25f, 1f / 3f, 0.5f, 0.75f, 1f};
    private static final String[] PRESET_GLYPH = {"史", "乱", "苦", "伝", "作"};
    private static final int UNFOLD_MS = 520;

    private final Screen parent;
    private RunSettings settings;
    private final RunCatalog catalog = RunCatalog.fromJar();
    private int tab;
    private Category oddsCategory = Category.CLANS;
    private int oddsScroll;
    private long openedAt = -1;
    private long closingAt = -1;
    private String toast;
    private long toastAt;
    private final List<Hit> hits = new ArrayList<>();
    private final HoverTracker hover = new HoverTracker();
    private float contentAlpha = 1f;
    private List<Component> tooltip;

    private int sx, sy, sw, sh, lx, lw, rx, rw, top, bottom;

    private record Hit(int x, int y, int w, int h, Runnable left, Runnable right, List<Component> tip) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    public NoirmWorldScreen(Screen parent) {
        super(Component.translatable("run.noirm.screen.title"));
        this.parent = parent;
        RunSettings pending = PendingRunSettings.peek();
        this.settings = pending != null ? pending : RunSettings.preset(RunPreset.CANON_STORY);
    }

    @Override
    protected void init() {
        sw = Math.min(width - 20, 560);
        sh = Math.min(height - 14, 330);
        sx = (width - sw) / 2;
        sy = (height - sh) / 2;
        lw = Mth.clamp(Math.round(sw * 0.31f), 96, 190);
        lx = sx + 16;
        rx = lx + lw + 12;
        rw = sx + sw - 16 - rx;
        top = sy + 30;
        bottom = sy + sh - 28;
        if (openedAt < 0) {
            openedAt = Anim.now();
            UiSounds.open();
        }
    }

    // ---------------------------------------------------------------- closing

    private void save() {
        PendingRunSettings.set(settings);
    }

    @Override
    public void onClose() {
        if (closingAt >= 0) {
            return;
        }
        save();
        closingAt = Anim.now();
        UiSounds.close();
    }

    @Override
    public void tick() {
        if (closingAt >= 0 && Anim.now() - closingAt > 160) {
            Minecraft.getInstance().setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        hits.clear();
        tooltip = null;
        long now = Anim.now();
        float open = Anim.easeOutCubic(Anim.progress(openedAt, UNFOLD_MS));
        float close = closingAt < 0 ? 0f : Anim.clamp01((now - closingAt) / 160f);
        float flicker = (float) (Math.sin(now / 97.0) * 0.5 + Math.sin(now / 41.0 + 1.3) * 0.3 + Math.sin(now / 263.0) * 0.2);

        // the desk, its props, the candle's light
        WorldTableSkin.desk(g, width, height);
        props(g, flicker);
        WorldTableSkin.stretched(g, WorldTableSkin.LIGHT, -width / 3, -height / 2, width + width / 3, height + height / 2,
                0xFFFFB060, 0.20f + flicker * 0.03f);

        // the map unfolds: wide strips first, then it settles flat
        float unfold = open * (1f - close);
        g.pose().pushPose();
        float cx = sx + sw / 2f, cy = sy + sh / 2f;
        g.pose().translate(cx, cy, 0);
        g.pose().scale(0.34f + 0.66f * unfold, 0.9f + 0.1f * unfold, 1f);
        g.pose().translate(-cx, -cy, 0);
        // a soft shadow under the sheet
        g.fill(sx + 4, sy + 6, sx + sw + 4, sy + sh + 6, 0x55000000);
        WorldTableSkin.parchment(g, sx, sy, sw, sh);
        WorldTableSkin.folds(g, sx, sy, sw, sh, 1f - open * 0.4f);
        WorldTableSkin.inkStain(g, sx + sw - 70, sy + sh - 64, 56, 0.18f);
        WorldTableSkin.tack(g, sx + 3, sy + 3);
        WorldTableSkin.tack(g, sx + sw - 19, sy + 3);
        WorldTableSkin.tack(g, sx + 3, sy + sh - 19);
        WorldTableSkin.tack(g, sx + sw - 19, sy + sh - 19);
        g.pose().popPose();

        contentAlpha = Anim.clamp01((open - 0.55f) / 0.45f) * (1f - close);
        if (contentAlpha > 0.02f) {
            header(g, mx, my);
            mapColumn(g, mx, my, now);
            switch (tab) {
                case 0 -> story(g, mx, my);
                case 1 -> rolls(g, mx, my);
                case 2 -> odds(g, mx, my);
                default -> rules(g, mx, my);
            }
            footer(g, mx, my, now);
        }
        WorldTableSkin.stretched(g, WorldTableSkin.VIGNETTE, 0, 0, width, height, 0xFF000000, 0.85f);
        motes(g, now);
        super.render(g, mx, my, partial);
        if (tooltip != null && contentAlpha > 0.9f) {
            g.renderComponentTooltip(font, tooltip, mx, my);
        }
    }

    private void props(GuiGraphics g, float flicker) {
        // things on the desk, peeking from under the map
        WorldTableSkin.scrolls(g, width - 70, Math.max(0, sy - 18));
        WorldTableSkin.kunai(g, Math.max(0, sx - 30), sy + sh - 14);
        WorldTableSkin.inkstone(g, width - 44, height - 46);
        WorldTableSkin.brush(g, width - 96, height - 14);
        WorldTableSkin.candle(g, 4, Math.max(18, sy + 20), flicker);
    }

    /** A few dust motes drifting in the candlelight. */
    private void motes(GuiGraphics g, long now) {
        for (int i = 0; i < 18; i++) {
            double t = now / 1000.0 * (0.06 + (i % 5) * 0.015) + i * 1.7;
            int x = (int) ((i * 97 + Math.sin(t * 1.3 + i) * 30 + t * 9) % width);
            int y = (int) ((i * 53 + t * 6 + Math.cos(t + i) * 12) % height);
            if (x < 0) {
                x += width;
            }
            int a = (int) (40 + 40 * Math.sin(t * 2 + i));
            g.fill(x, y, x + 1, y + 1, Mth.clamp(a, 0, 255) << 24 | 0xFFE7B0);
        }
    }

    private int fade(int argb) {
        int a = Math.round(((argb >>> 24) & 0xFF) * contentAlpha);
        return Math.max(5, a) << 24 | argb & 0xFFFFFF;
    }

    private void text(GuiGraphics g, Component c, int x, int y, int colour) {
        g.drawString(font, c, x, y, fade(colour), false);
    }

    private void text(GuiGraphics g, String s, int x, int y, int colour) {
        g.drawString(font, s, x, y, fade(colour), false);
    }

    private void scaled(GuiGraphics g, Component c, int x, int y, float scale, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, c, 0, 0, fade(colour), false);
        g.pose().popPose();
    }

    /** Draws {@code c} cut to {@code w} with "…"; a cut text shows whole under the mouse. */
    private void fit(GuiGraphics g, Component c, int x, int y, int w, int colour, int mx, int my) {
        if (font.width(c) <= w) {
            text(g, c, x, y, colour);
            return;
        }
        String cut = font.plainSubstrByWidth(c.getString(), Math.max(0, w - font.width("…"))) + "…";
        text(g, cut, x, y, colour);
        if (mx >= x && mx < x + w && my >= y && my < y + 9) {
            tooltip = List.of(c);
        }
    }

    /** Wrapped lines (at most {@code max}; the last one ends in "…" if more was cut). Returns the height used. */
    /** Small ink (0.75) wrapped to {@code w}, at most {@code max} lines; returns the height used. */
    private int smallWrap(GuiGraphics g, Component c, int x, int y, int w, int max, int colour) {
        List<FormattedCharSequence> lines = font.split(c, Math.round(w / 0.75f));
        int n = Math.min(max, lines.size());
        for (int i = 0; i < n; i++) {
            g.pose().pushPose();
            g.pose().translate(x, y + i * 7, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            g.drawString(font, lines.get(i), 0, 0, fade(colour), false);
            g.pose().popPose();
        }
        return n * 7;
    }

    private int wrap(GuiGraphics g, Component c, int x, int y, int w, int max, int colour, int mx, int my) {
        List<FormattedCharSequence> lines = font.split(c, w);
        int n = Math.min(max, lines.size());
        for (int i = 0; i < n; i++) {
            if (i == n - 1 && lines.size() > n) {
                StringBuilder sb = new StringBuilder();
                lines.get(i).accept((idx, style, cp) -> {
                    sb.appendCodePoint(cp);
                    return true;
                });
                text(g, font.plainSubstrByWidth(sb.toString(), Math.max(0, w - font.width("…"))) + "…", x, y + i * 9, colour);
                if (mx >= x && mx < x + w && my >= y && my < y + n * 9) {
                    tooltip = List.of(c);
                }
            } else {
                g.drawString(font, lines.get(i), x, y + i * 9, fade(colour), false);
            }
        }
        return n * 9;
    }

    private void section(GuiGraphics g, String key, int x, int y, int w) {
        Component label = Component.translatable(key);
        scaled(g, label, x, y, 0.75f, WorldTableSkin.INK_FAINT);
        int lwid = Math.round(font.width(label) * 0.75f) + 4;
        WorldTableSkin.brushLine(g, x + lwid, y + 1, Math.max(0, w - lwid), 4, WorldTableSkin.INK_FAINT, 0.45f * contentAlpha);
    }

    /** A wooden token with a label; returns its width. {@code state}: 0 normal, 2 chosen. */
    private int token(GuiGraphics g, int x, int y, int w, int h, Component label, boolean chosen, boolean enabled, int mx, int my,
                      Runnable left, Runnable right, List<Component> tip, int key) {
        boolean over = mx >= x && mx < x + w && my >= y && my < y + h && enabled;
        float hv = hover.get(key, over);
        int state = chosen ? 2 : hv > 0.5f ? 1 : 0;
        g.setColor(1f, 1f, 1f, contentAlpha);
        WorldTableSkin.token(g, x, y, w, h, state, !enabled);
        g.setColor(1f, 1f, 1f, 1f);
        int colour = chosen ? 0xFFFFE9C8 : enabled ? 0xFFF3E2C0 : 0xFFB8A888;
        String s = label.getString();
        int ty = y + (h - 8) / 2 + (state == 2 ? 1 : 0);
        if (font.width(s) <= w - 6) {
            text(g, s, x + (w - font.width(s)) / 2, ty, colour);
        } else {
            // too wide: small ink first (0.75), cut only if even that doesn't fit
            int room = Math.round((w - 4) / 0.75f);
            if (font.width(s) > room) {
                s = font.plainSubstrByWidth(s, Math.max(0, room - font.width("…"))) + "…";
                if (over && tip == null) {
                    tip = List.of(label);
                }
            }
            int sw2 = Math.round(font.width(s) * 0.75f);
            scaled(g, Component.literal(s), x + (w - sw2) / 2, ty + 1, 0.75f, colour);
        }
        if (enabled && (left != null || right != null)) {
            hits.add(new Hit(x, y, w, h, left, right, tip));
        } else if (tip != null && over) {
            tooltip = tip;
        }
        if (over && tip != null) {
            tooltip = tip;
        }
        return w;
    }

    private void header(GuiGraphics g, int mx, int my) {
        WorldTableSkin.hanko(g, font, sx + 14, sy + 7, 20, "界", true, WorldTableSkin.SEAL_RED, contentAlpha);
        text(g, Component.translatable("run.noirm.screen.title"), sx + 39, sy + 9, WorldTableSkin.INK);
        scaled(g, Component.translatable("run.noirm.screen.subtitle"), sx + 39, sy + 19, 0.75f, WorldTableSkin.INK_DIM);
        // the tabs, right-aligned
        int x = sx + sw - 30; // clear of the brass tack in the corner
        for (int i = TABS.length - 1; i >= 0; i--) {
            Component label = Component.translatable("run.noirm.tab." + TABS[i]);
            int w = font.width(label);
            x -= w;
            boolean active = i == tab;
            boolean over = mx >= x - 3 && mx < x + w + 3 && my >= sy + 8 && my < sy + 24;
            float hv = hover.get(1000 + i, over);
            int colour = active ? WorldTableSkin.SEAL_RED : hv > 0.5f ? WorldTableSkin.INK : WorldTableSkin.INK_DIM;
            text(g, label, x, sy + 11, colour);
            if (active || hv > 0.05f) {
                WorldTableSkin.brushLine(g, x - 3, sy + 20, w + 6, 5, active ? WorldTableSkin.SEAL_RED : WorldTableSkin.INK_DIM,
                        (active ? 0.9f : hv * 0.5f) * contentAlpha);
            }
            final int index = i;
            hits.add(new Hit(x - 3, sy + 8, w + 6, 16, () -> {
                if (tab != index) {
                    tab = index;
                    UiSounds.tab();
                }
            }, null, List.of(Component.translatable("run.noirm.tab." + TABS[i] + ".tip"))));
            x -= 12;
        }
    }

    /** The map: the ink land, the preset's seal pressed onto it, the era written across the top, the summary below. */
    private void mapColumn(GuiGraphics g, int mx, int my, long now) {
        boolean real = picture != null && picture.has(parent);
        int mh = real ? lw * 176 / 256 : WorldTableSkin.map(g, lx, top, lw, 0.9f * contentAlpha);
        if (real) {
            boolean over = mx >= lx && mx < lx + lw && my >= top && my < top + mh;
            picture.draw(g, parent, lx, top, lw, mh, contentAlpha, over);
            hits.add(new Hit(lx, top, lw, mh, () -> Minecraft.getInstance().setScreen(picture.open(parent, this)), null, null));
            if (over) {
                tooltip = List.of(Component.translatable("run.noirm.screen.see_map"));
            }
        } else {
            WorldTableSkin.compass(g, lx + 2, top + 2, 22, 0.75f * contentAlpha);
            // pins where the great villages are on this map
            int[][] pins = {{55, 42}, {33, 60}, {70, 66}, {48, 78}, {62, 30}};
            for (int[] p : pins) {
                WorldTableSkin.pin(g, lx + lw * p[0] / 100 - 6, top + mh * p[1] / 100 - 10);
            }
        }
        // the preset's seal, pressed slightly crooked on the map's corner
        RunPreset preset = settings.preset();
        float press = Anim.clamp01((now - openedAt - 380) / 220f);
        g.pose().pushPose();
        int seal = Math.max(26, lw / 4);
        g.pose().translate(lx + lw - seal / 2f - 4, top + mh - seal / 2f - 2, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-9f));
        float s = 1.4f - 0.4f * Anim.easeOutCubic(press);
        g.pose().scale(s, s, 1f);
        WorldTableSkin.hanko(g, font, -seal / 2, -seal / 2, seal, PRESET_GLYPH[preset.ordinal()], true, WorldTableSkin.SEAL_RED,
                0.85f * contentAlpha * press);
        g.pose().popPose();
        // era across the top of the map, storyteller under it
        Component era = Component.translatable("run.noirm.era." + settings.era().key());
        scaled(g, era, lx + lw - Math.round(font.width(era) * 0.75f) - 3, top + 3, 0.75f, WorldTableSkin.INK);
        int y = top + mh + 6;
        WorldTableSkin.brushLine(g, lx, y - 3, lw, 4, WorldTableSkin.INK_DIM, 0.4f * contentAlpha);
        y += 2;
        y += wrap(g, settings.summary(), lx, y, lw, Math.max(2, (bottom - y) / 9 - 2), WorldTableSkin.INK_DIM, mx, my) + 4;
        if (y + 9 < bottom) {
            text(g, Component.translatable("run.noirm.screen.rolls_total", settings.totalRolls()), lx, y, WorldTableSkin.INK);
        }
    }

    // ---------------------------------------------------------------- Story

    private void story(GuiGraphics g, int mx, int my) {
        int y = top;
        section(g, "run.noirm.screen.preset", rx, y, rw);
        y += 8;
        RunPreset[] presets = RunPreset.values();
        int cell = rw / presets.length;
        int size = Math.min(24, cell - 6);
        for (int i = 0; i < presets.length; i++) {
            RunPreset p = presets[i];
            int x = rx + i * cell + (cell - size) / 2;
            boolean chosen = settings.preset() == p;
            boolean over = mx >= rx + i * cell && mx < rx + (i + 1) * cell && my >= y && my < y + size + 10;
            float hv = hover.get(2000 + i, over);
            int colour = chosen ? WorldTableSkin.SEAL_RED : hv > 0.5f ? WorldTableSkin.INK : WorldTableSkin.INK_DIM;
            WorldTableSkin.hanko(g, font, x, y, size, PRESET_GLYPH[i], chosen, colour, contentAlpha);
            Component name = Component.translatable("run.noirm.preset." + p.key());
            float sc = 0.75f;
            int tw = Math.round(font.width(name) * sc);
            if (tw > cell - 2) {
                sc = sc * (cell - 2) / (float) tw;
                tw = Math.round(font.width(name) * sc);
            }
            scaled(g, name, rx + i * cell + (cell - tw) / 2, y + size + 2, sc, chosen ? WorldTableSkin.SEAL_RED : WorldTableSkin.INK);
            hits.add(new Hit(rx + i * cell, y, cell, size + 10, () -> {
                if (p == RunPreset.CUSTOM) {
                    settings.setRolls(Part.CLAN, settings.rolls(Part.CLAN)); // marks it Custom, keeps every value
                } else {
                    p.apply(settings);
                }
                UiSounds.click();
            }, null, List.of(name, Component.translatable("run.noirm.preset." + p.key() + ".desc"))));
        }
        y += size + 12;
        y += wrap(g, Component.translatable("run.noirm.preset." + settings.preset().key() + ".desc"), rx, y, rw, 2,
                WorldTableSkin.INK_DIM, mx, my) + 5;
        y = choiceRow(g, mx, my, y, "run.noirm.screen.era", RunSettings.Era.values(), settings.era(), "era", settings::setEra, 3000);
        y = choiceRow(g, mx, my, y, "run.noirm.screen.canon", RunSettings.CanonLevel.values(), settings.canon(), "canon", settings::setCanon, 3100);
        choiceRow(g, mx, my, y, "run.noirm.screen.storyteller", RunSettings.Storyteller.values(), settings.storyteller(), "storyteller",
                settings::setStoryteller, 3200);
    }

    private <E extends Enum<E>> int choiceRow(GuiGraphics g, int mx, int my, int y, String labelKey, E[] values, E chosen, String langPart,
                                              Consumer<E> set, int keyBase) {
        int labelW = Math.min(64, rw / 4);
        fit(g, Component.translatable(labelKey), rx, y + 3, labelW - 2, WorldTableSkin.INK, mx, my);
        int x = rx + labelW;
        int w = (rx + rw - x - (values.length - 1) * 2) / values.length;
        for (int i = 0; i < values.length; i++) {
            E v = values[i];
            String key = "run.noirm." + langPart + "." + v.name().toLowerCase(java.util.Locale.ROOT);
            token(g, x + i * (w + 2), y, w, 13, Component.translatable(key + ".short"), v == chosen, true, mx, my, () -> {
                set.accept(v);
                UiSounds.click();
            }, null, List.of(Component.translatable(key), Component.translatable(key + ".desc")), keyBase + i);
        }
        String chosenKey = "run.noirm." + langPart + "." + chosen.name().toLowerCase(java.util.Locale.ROOT);
        int used = wrap(g, Component.translatable(chosenKey + ".desc"), rx, y + 15, rw, 1, WorldTableSkin.INK_DIM, mx, my);
        return y + 15 + used + 4;
    }

    // ---------------------------------------------------------------- Rolls

    private void rolls(GuiGraphics g, int mx, int my) {
        int y = top;
        section(g, "run.noirm.screen.rolls", rx, y, rw);
        y += 9;
        int row = Math.max(20, Math.min(26, (bottom - y - 34) / 5));
        for (Part part : Part.values()) {
            rollRow(g, mx, my, y, Component.translatable("run.noirm.part." + part.key()),
                    Component.translatable("run.noirm.part." + part.key() + ".desc"), settings.rolls(part), n -> settings.setRolls(part, n),
                    4000 + part.ordinal() * 4);
            y += row;
        }
        rollRow(g, mx, my, y, Component.translatable("run.noirm.part.shared"), Component.translatable("run.noirm.part.shared.desc"),
                settings.shared(), settings::setShared, 4100);
        y += row + 2;
        // pity: a wax seal you can break or set
        boolean pity = settings.pity();
        boolean over = mx >= rx && mx < rx + rw && my >= y && my < y + 16;
        g.setColor(1f, 1f, 1f, contentAlpha);
        WorldTableSkin.wax(g, rx, y, 16, pity);
        g.setColor(1f, 1f, 1f, 1f);
        text(g, Component.translatable(pity ? "run.noirm.screen.pity_on" : "run.noirm.screen.pity_off"), rx + 20, y + 1,
                pity ? WorldTableSkin.SEAL_RED : WorldTableSkin.INK);
        int descH = smallWrap(g, Component.translatable("run.noirm.screen.pity.desc"), rx + 20, y + 10, rw - 20, 2, WorldTableSkin.INK_DIM);
        hits.add(new Hit(rx, y, rw, 10 + descH, () -> {
            settings.setPity(!settings.pity());
            UiSounds.click();
        }, null, List.of(Component.translatable("run.noirm.screen.pity"), Component.translatable("run.noirm.screen.pity.desc"))));
        if (over) {
            hover.get(4200, true);
        }
        y += 12 + Math.max(8, descH);
        if (y + 8 < bottom) {
            smallWrap(g, Component.translatable("run.noirm.screen.fate"), rx, y, rw, Math.max(1, (bottom - y) / 7), WorldTableSkin.GOLD_INK);
        }
    }

    private void rollRow(GuiGraphics g, int mx, int my, int y, Component label, Component desc, int value, java.util.function.IntConsumer set, int key) {
        fit(g, label, rx, y, rw - 60, WorldTableSkin.INK, mx, my);
        int bx = rx + rw - 46;
        token(g, bx, y - 1, 12, 12, Component.literal("-"), false, value > 0, mx, my, () -> {
            set.accept(value - 1);
            UiSounds.click();
        }, () -> {
            set.accept(0);
            UiSounds.click();
        }, List.of(Component.translatable("run.noirm.screen.less")), key);
        String v = String.valueOf(value);
        text(g, v, bx + 12 + (22 - font.width(v)) / 2, y + 1, WorldTableSkin.INK);
        token(g, bx + 34, y - 1, 12, 12, Component.literal("+"), false, value < RunSettings.MAX_ROLLS, mx, my, () -> {
            set.accept(value + 1);
            UiSounds.click();
        }, () -> {
            set.accept(RunSettings.MAX_ROLLS);
            UiSounds.click();
        }, List.of(Component.translatable("run.noirm.screen.more")), key + 1);
        int tw = WorldTableSkin.tallies(g, rx, y + 9, value, fade(WorldTableSkin.INK), 70);
        int dx = rx + Math.max(tw, 8) + 6;
        g.pose().pushPose();
        g.pose().translate(dx, y + 12, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        int room = Math.round((rx + rw - dx) / 0.75f);
        String d = desc.getString();
        if (font.width(d) > room) {
            d = font.plainSubstrByWidth(d, Math.max(0, room - font.width("…"))) + "…";
        }
        g.drawString(font, d, 0, 0, fade(WorldTableSkin.INK_DIM), false);
        g.pose().popPose();
        if (mx >= rx && mx < bx && my >= y && my < y + 20) {
            tooltip = List.of(label, desc);
        }
    }

    // ---------------------------------------------------------------- Odds

    private static float step(float[] steps, float value, int dir) {
        int best = 0;
        for (int i = 0; i < steps.length; i++) {
            if (Math.abs(steps[i] - value) < Math.abs(steps[best] - value)) {
                best = i;
            }
        }
        return steps[Mth.clamp(best + dir, 0, steps.length - 1)];
    }

    static String mult(float m) {
        if (m <= 0f) {
            return "0";
        }
        return "×" + (Math.abs(m - Math.round(m)) < 1e-3f ? String.valueOf(Math.round(m)) : String.format(java.util.Locale.ROOT, "%.2f", m)
                .replaceAll("0+$", ""));
    }

    private void odds(GuiGraphics g, int mx, int my) {
        int y = top;
        Category[] cats = Category.values();
        int cw = (rw - (cats.length - 1) * 2) / cats.length;
        for (int i = 0; i < cats.length; i++) {
            Category c = cats[i];
            token(g, rx + i * (cw + 2), y, cw, 13, Component.translatable("run.noirm.category." + c.key()), c == oddsCategory, true, mx, my, () -> {
                if (oddsCategory != c) {
                    oddsCategory = c;
                    oddsScroll = 0;
                    UiSounds.tab();
                }
            }, null, List.of(Component.translatable("run.noirm.category." + c.key() + ".desc")), 5000 + i);
        }
        y += 17;
        // the tier multipliers
        Tier[] tiers = Tier.values();
        int tw = rw / tiers.length;
        for (int i = 0; i < tiers.length; i++) {
            Tier t = tiers[i];
            Component name = Component.translatable("run.noirm.tier." + t.key());
            int nx = rx + i * tw + (tw - Math.round(font.width(name) * 0.75f)) / 2;
            scaled(g, name, nx, y, 0.75f, WorldTableSkin.TIER_INK[i]);
            float m = settings.tier(oddsCategory, t);
            token(g, rx + i * tw + 2, y + 8, tw - 4, 12, Component.literal(mult(m)), Math.abs(m - 1f) > 1e-3f, true, mx, my, () -> {
                settings.setTier(oddsCategory, t, step(MULT_STEPS, settings.tier(oddsCategory, t), 1));
                UiSounds.click();
            }, () -> {
                settings.setTier(oddsCategory, t, step(MULT_STEPS, settings.tier(oddsCategory, t), -1));
                UiSounds.click();
            }, List.of(name, Component.translatable("run.noirm.tier." + t.key() + ".desc"), Component.translatable("run.noirm.screen.click_steps")),
                    5100 + i);
        }
        y += 24;
        if (oddsCategory == Category.CLANS) {
            int ew = (rw - 6) / 4;
            float share = RunOdds.canonShare(settings, catalog.canonShare());
            token(g, rx, y, ew, 12, Component.translatable("run.noirm.screen.canon_share", RunOdds.percent(share)), settings.canonShareSetting() >= 0,
                    true, mx, my, () -> {
                        settings.setCanonShare(Math.min(1f, Math.round((share + 0.05f) * 20f) / 20f));
                        UiSounds.click();
                    }, () -> {
                        settings.setCanonShare(Math.max(0f, Math.round((share - 0.05f) * 20f) / 20f));
                        UiSounds.click();
                    }, List.of(Component.translatable("run.noirm.screen.canon_share.desc"), Component.translatable("run.noirm.screen.click_steps")), 5200);
            token(g, rx + ew + 2, y, ew, 12, Component.translatable("run.noirm.screen.kekkei", mult(settings.kekkei())), Math.abs(settings.kekkei() - 1f) > 1e-3f,
                    true, mx, my, () -> settings.setKekkei(step(MULT_STEPS, settings.kekkei(), 1)),
                    () -> settings.setKekkei(step(MULT_STEPS, settings.kekkei(), -1)),
                    List.of(Component.translatable("run.noirm.screen.kekkei.desc"), Component.translatable("run.noirm.screen.click_steps")), 5201);
            token(g, rx + 2 * (ew + 2), y, ew, 12, Component.translatable("run.noirm.screen.eyes", mult(settings.eyes())), Math.abs(settings.eyes() - 1f) > 1e-3f,
                    true, mx, my, () -> settings.setEyes(step(MULT_STEPS, settings.eyes(), 1)),
                    () -> settings.setEyes(step(MULT_STEPS, settings.eyes(), -1)),
                    List.of(Component.translatable("run.noirm.screen.eyes.desc"), Component.translatable("run.noirm.screen.click_steps")), 5202);
            token(g, rx + 3 * (ew + 2), y, rw - 3 * (ew + 2), 12, Component.translatable("run.noirm.screen.jinchuriki", RunOdds.percent(settings.jinchuriki())),
                    Math.abs(settings.jinchuriki() - RunSettings.DEFAULT_JINCHURIKI) > 1e-4f, true, mx, my,
                    () -> settings.setJinchuriki(step(JIN_STEPS, settings.jinchuriki(), 1)),
                    () -> settings.setJinchuriki(step(JIN_STEPS, settings.jinchuriki(), -1)),
                    List.of(Component.translatable("run.noirm.screen.jinchuriki.desc"), Component.translatable("run.noirm.screen.click_steps")), 5203);
            y += 15;
        }
        if (oddsCategory == Category.GIFTS) { // gifts and flaws (wave 3): how many, the most flaws, the hidden share
            int ew = (rw - 4) / 3;
            token(g, rx, y, ew, 12, Component.translatable("run.noirm.screen.gifts", settings.gifts()), settings.gifts() != RunSettings.DEFAULT_GIFTS,
                    true, mx, my, () -> {
                        settings.setGifts(settings.gifts() >= RunSettings.MAX_GIFTS ? 1 : settings.gifts() + 1);
                        UiSounds.click();
                    }, () -> {
                        settings.setGifts(settings.gifts() <= 1 ? RunSettings.MAX_GIFTS : settings.gifts() - 1);
                        UiSounds.click();
                    }, List.of(Component.translatable("run.noirm.screen.gifts.desc"), Component.translatable("run.noirm.screen.click_steps")), 5210);
            token(g, rx + ew + 2, y, ew, 12, Component.translatable("run.noirm.screen.flaws", settings.flaws()), settings.flaws() != RunSettings.DEFAULT_FLAWS,
                    true, mx, my, () -> {
                        settings.setFlaws(settings.flaws() >= RunSettings.MAX_FLAWS ? 0 : settings.flaws() + 1);
                        UiSounds.click();
                    }, () -> {
                        settings.setFlaws(settings.flaws() <= 0 ? RunSettings.MAX_FLAWS : settings.flaws() - 1);
                        UiSounds.click();
                    }, List.of(Component.translatable("run.noirm.screen.flaws.desc"), Component.translatable("run.noirm.screen.click_steps")), 5211);
            token(g, rx + 2 * (ew + 2), y, rw - 2 * (ew + 2), 12, Component.translatable("run.noirm.screen.hidden", RunOdds.percent(settings.hidden())),
                    Math.abs(settings.hidden() - RunSettings.DEFAULT_HIDDEN) > 1e-3f, true, mx, my, () -> {
                        settings.setHidden(settings.hidden() >= 0.99f ? 0f : Math.round((settings.hidden() + 0.05f) * 20f) / 20f);
                        UiSounds.click();
                    }, () -> {
                        settings.setHidden(settings.hidden() <= 0.01f ? 1f : Math.round((settings.hidden() - 0.05f) * 20f) / 20f);
                        UiSounds.click();
                    }, List.of(Component.translatable("run.noirm.screen.hidden.desc"), Component.translatable("run.noirm.screen.click_steps")), 5212);
            y += 15;
        }
        // the table: each item, its tier, its chance now, and its own multiplier
        List<RunOdds.Row> rows = new ArrayList<>(catalog.table(settings, oddsCategory));
        rows.sort(Comparator.comparingDouble((RunOdds.Row r) -> -r.baseShare()).thenComparing(RunOdds.Row::id));
        int nameW = rw - 112;
        scaled(g, Component.translatable("run.noirm.screen.col_name"), rx, y, 0.75f, WorldTableSkin.INK_FAINT);
        scaled(g, Component.translatable("run.noirm.screen.col_tier"), rx + nameW, y, 0.75f, WorldTableSkin.INK_FAINT);
        scaled(g, Component.translatable("run.noirm.screen.col_now"), rx + nameW + 38, y, 0.75f, WorldTableSkin.INK_FAINT);
        scaled(g, Component.translatable("run.noirm.screen.col_own"), rx + rw - 26, y, 0.75f, WorldTableSkin.INK_FAINT);
        y += 8;
        int rowH = 11;
        int visible = Math.max(1, (bottom - y) / rowH);
        oddsScroll = Mth.clamp(oddsScroll, 0, Math.max(0, rows.size() - visible));
        for (int i = 0; i < visible && i + oddsScroll < rows.size(); i++) {
            RunOdds.Row row = rows.get(i + oddsScroll);
            int ry = y + i * rowH;
            boolean over = mx >= rx && mx < rx + rw && my >= ry && my < ry + rowH;
            if (over) {
                g.fill(rx - 2, ry - 1, rx + rw + 1, ry + rowH - 1, fade(0x22000000));
            }
            float own = settings.item(oddsCategory, row.id());
            int nameColour = own <= 0f ? WorldTableSkin.INK_FAINT : WorldTableSkin.INK;
            fit(g, itemName(oddsCategory, row.id()), rx, ry + 1, nameW - 4, nameColour, mx, my);
            scaled(g, Component.translatable("run.noirm.tier." + row.tier().key()), rx + nameW, ry + 2, 0.75f, WorldTableSkin.TIER_INK[row.tier().ordinal()]);
            String now = row.share() <= 0f ? Component.translatable("run.noirm.screen.never").getString() : RunOdds.percent(row.share());
            text(g, now, rx + nameW + 38, ry + 1, row.share() <= 0f ? WorldTableSkin.SEAL_RED : WorldTableSkin.INK);
            final String id = row.id();
            token(g, rx + rw - 26, ry, 26, 10, Component.literal(own <= 0f ? "0" : mult(own)), Math.abs(own - 1f) > 1e-3f, true, mx, my, () -> {
                settings.setItem(oddsCategory, id, step(MULT_STEPS, settings.item(oddsCategory, id), 1));
                UiSounds.click();
            }, () -> {
                settings.setItem(oddsCategory, id, step(MULT_STEPS, settings.item(oddsCategory, id), -1));
                UiSounds.click();
            }, List.of(itemName(oddsCategory, id), Component.translatable("run.noirm.screen.odds_row", RunOdds.percent(row.baseShare()),
                    RunOdds.percent(row.share()), RunOdds.oneIn(row.share())), Component.translatable("run.noirm.screen.click_steps")), 6000 + i);
        }
        if (rows.size() > visible) {
            int trackH = visible * rowH;
            int thumb = Math.max(8, trackH * visible / rows.size());
            int ty = y + (trackH - thumb) * oddsScroll / Math.max(1, rows.size() - visible);
            g.fill(rx + rw + 3, y, rx + rw + 4, y + trackH, fade(0x40000000));
            g.fill(rx + rw + 2, ty, rx + rw + 5, ty + thumb, fade(0xA02A1D12));
        }
    }

    private Component itemName(Category c, String id) {
        return switch (c) {
            case CLANS -> Component.literal(catalog.clanNames().getOrDefault(id, id));
            case BIRTHS -> Component.translatable("birth.noirm." + id);
            case ORIGINS -> Component.translatable("living.origin." + id);
            case GIFTS -> Component.translatable("talent.noirm." + id);
        };
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == 2 && mx >= rx && mx < rx + rw + 6 && my >= top && my < bottom) {
            oddsScroll -= (int) Math.signum(delta) * 3;
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    // ---------------------------------------------------------------- Rules

    private void rules(GuiGraphics g, int mx, int my) {
        int y = top;
        section(g, "run.noirm.screen.rules", rx, y, rw);
        y += 9;
        int row = Math.max(20, Math.min(24, (bottom - y - 34) / Rule.values().length));
        for (Rule rule : Rule.values()) {
            boolean on = settings.has(rule);
            g.setColor(1f, 1f, 1f, contentAlpha);
            WorldTableSkin.wax(g, rx, y, 16, on);
            g.setColor(1f, 1f, 1f, 1f);
            Component name = Component.translatable("run.noirm.rule." + rule.key());
            Component desc = Component.translatable("run.noirm.rule." + rule.key() + ".desc");
            fit(g, name, rx + 20, y, rw - 20, on ? WorldTableSkin.SEAL_RED : WorldTableSkin.INK, mx, my);
            g.pose().pushPose();
            g.pose().translate(rx + 20, y + 10, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            int room = Math.round((rw - 20) / 0.75f);
            String d = desc.getString();
            if (font.width(d) > room) {
                d = font.plainSubstrByWidth(d, Math.max(0, room - font.width("…"))) + "…";
            }
            g.drawString(font, d, 0, 0, fade(WorldTableSkin.INK_DIM), false);
            g.pose().popPose();
            hits.add(new Hit(rx, y, rw, row - 2, () -> {
                settings.setRule(rule, !settings.has(rule));
                UiSounds.click();
            }, null, List.of(name, desc)));
            y += row;
        }
        // the world's own surprise
        float q = settings.quirkChance();
        token(g, rx, y, rw, 13, Component.translatable("run.noirm.screen.quirk", RunOdds.percent(q)), Math.abs(q - RunSettings.DEFAULT_QUIRK) > 1e-3f,
                true, mx, my, () -> {
                    settings.setQuirkChance(step(QUIRK_STEPS, settings.quirkChance(), 1));
                    UiSounds.click();
                }, () -> {
                    settings.setQuirkChance(step(QUIRK_STEPS, settings.quirkChance(), -1));
                    UiSounds.click();
                }, List.of(Component.translatable("run.noirm.screen.quirk.desc"), Component.translatable("run.noirm.screen.click_steps")), 7000);
        y += 16;
        for (String later : List.of("one_life", "clan_world")) {
            if (y + 8 > bottom) {
                break;
            }
            scaled(g, Component.translatable("run.noirm.rule.later." + later), rx, y, 0.75f, WorldTableSkin.INK_FAINT);
            y += 8;
        }
    }

    // ---------------------------------------------------------------- the footer

    private void footer(GuiGraphics g, int mx, int my, long now) {
        int y = bottom + 7;
        int x = lx;
        Component copyLabel = Component.translatable("run.noirm.screen.copy");
        Component pasteLabel = Component.translatable("run.noirm.screen.paste");
        Component resetLabel = Component.translatable("run.noirm.screen.reset");
        x += token(g, x, y, Math.max(48, font.width(copyLabel) + 10), 14, copyLabel, false, true, mx, my, this::copy, null,
                List.of(Component.translatable("run.noirm.screen.copy.desc")), 8000) + 3;
        x += token(g, x, y, Math.max(48, font.width(pasteLabel) + 10), 14, pasteLabel, false, true, mx, my, this::paste, null,
                List.of(Component.translatable("run.noirm.screen.paste.desc")), 8001) + 3;
        token(g, x, y, Math.max(40, font.width(resetLabel) + 10), 14, resetLabel, false, true, mx, my, () -> {
            settings = RunSettings.preset(RunPreset.CANON_STORY);
            toast("run.noirm.screen.reset.done");
        }, null, List.of(Component.translatable("run.noirm.screen.reset.desc")), 8002);
        token(g, sx + sw - 16 - 62, y, 62, 14, Component.translatable("run.noirm.screen.done"), true, true, mx, my, this::onClose, null,
                List.of(Component.translatable("run.noirm.screen.done.desc")), 8003);
        if (toast != null) {
            float a = Anim.holdThenFade(toastAt, 1600, 400);
            if (a > 0.02f) {
                Component t = Component.translatable(toast);
                int tx = sx + sw - 16 - 62 - 6 - font.width(t);
                g.drawString(font, t, tx, y + 3, Math.max(5, Math.round(a * contentAlpha * 255)) << 24 | WorldTableSkin.SEAL_RED & 0xFFFFFF, false);
            }
        }
    }

    private void toast(String key) {
        toast = key;
        toastAt = Anim.now();
        UiSounds.click();
    }

    private String seed() {
        return parent instanceof CreateWorldScreen create ? create.getUiState().getSeed() : "";
    }

    private void copy() {
        Minecraft.getInstance().keyboardHandler.setClipboard(settings.toCode(seed()));
        toast("run.noirm.screen.copied");
    }

    private void paste() {
        RunSettings.Decoded decoded = RunSettings.fromCode(Minecraft.getInstance().keyboardHandler.getClipboard());
        if (decoded == null) {
            toast("run.noirm.screen.bad_code");
            return;
        }
        settings = decoded.settings();
        if (!decoded.seed().isEmpty() && parent instanceof CreateWorldScreen create) {
            create.getUiState().setSeed(decoded.seed());
        }
        toast("run.noirm.screen.pasted");
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (closingAt >= 0 || contentAlpha < 0.5f) {
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.in(mx, my)) {
                Runnable action = button == 1 && hit.right() != null ? hit.right() : button == 0 ? hit.left() : null;
                if (action != null) {
                    action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void renderBackground(GuiGraphics g) {
        // the desk is the background
    }

    /** Whether the world settings were touched (for the button's label on Create World). */
    public static boolean chosen() {
        return PendingRunSettings.peek() != null;
    }
}
