package com.noirm.client.creator;

import com.mojang.math.Axis;
import com.noirm.client.run.WorldTableSkin;
import com.noirm.client.ui.Theme;
import com.noirm.run.RunSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Fate's scroll: it rolls open, what could have been runs past, slows down and stops on what you are. The rarer that is, the longer it
 * takes and the louder it lands. A click ends it at once. What fate rolled is known before the scroll moves; this only shows it.
 */
final class Reel {
    /** One field of the scroll: a brush sign or a clan's crest. */
    record Cell(String sign, String clan) {
        static Cell sign(String sign) {
            return new Cell(sign, null);
        }

        static Cell clan(String clan) {
            return new Cell(null, clan);
        }

        void draw(GuiGraphics g, int cx, int cy, int size, int argb) {
            if (clan != null) {
                Crests.draw(g, clan, cx - size / 2, cy - size / 2, size, argb);
            } else {
                Signs.draw(g, sign, cx - size / 2, cy - size / 2, size, argb);
            }
        }
    }

    static final int HEIGHT = 60;
    private static final int STEP = 54;

    private final RandomSource random = RandomSource.create();
    private final List<Cell> cells = new ArrayList<>();
    private int stop;
    private int tier;
    private float time;
    private float lasts;
    private float at;
    private float open;
    private float landed = -1f;
    private int ticked;
    /** Called once as it stops, with the tier. */
    Consumer<Integer> onLand = t -> {};

    /** Runs the scroll past some of {@code others} to {@code target}. */
    void spin(List<Cell> others, Cell target, int tier) {
        Cell from = cells.isEmpty() ? null : cells.get(Math.min(stop, cells.size() - 1));
        this.tier = tier;
        stop = 20 + tier * 4;
        lasts = 95 + tier * 16;
        List<Cell> next = new ArrayList<>();
        Cell last = target;
        for (int i = 0; i < stop + 4; i++) {
            Cell c = i == 0 && from != null ? from : i == stop ? target : others.get(random.nextInt(others.size()));
            for (int k = 0; k < 6 && i != stop && (c.equals(last) || i == stop - 1 && c.equals(target)); k++) {
                c = others.get(random.nextInt(others.size()));
            }
            next.add(c);
            last = c;
        }
        cells.clear();
        cells.addAll(next);
        time = 0f;
        at = 0f;
        ticked = 0;
        landed = -1f;
    }

    /** Shows {@code target} with nothing run past: it was seen before. */
    void rest(Cell target, int tier) {
        cells.clear();
        cells.add(target);
        stop = 0;
        this.tier = tier;
        landed = 1000f;
        at = 0f;
        lasts = 1f;
        time = 1f;
    }

    boolean blank() {
        return cells.isEmpty();
    }

    boolean spinning() {
        return !cells.isEmpty() && landed < 0f;
    }

    /** 0 to 1 after it stopped: what is written below comes in with this. */
    float shown() {
        return landed < 0f ? 0f : Mth.clamp(landed / 14f, 0f, 1f);
    }

    /** Stops it where it was going to stop. */
    void skip() {
        if (spinning()) {
            open = 1f;
            at = stop;
            landed = 0f;
            onLand.accept(tier);
        }
    }

    private void move(Pad p) {
        open += (1f - open) * Math.min(1f, 0.14f * p.dt);
        if (cells.isEmpty()) {
            return;
        }
        if (landed >= 0f) {
            landed += p.dt;
            return;
        }
        if (open < 0.8f) {
            return;
        }
        time += p.dt;
        float t = Mth.clamp(time / lasts, 0f, 1f);
        // off with a jerk, then a long slowing down; the last field comes in by a hair
        float e = 1f - (float) Math.pow(1f - t, 3.4);
        at = stop * e;
        if ((int) (at + 0.5f) > ticked) {
            ticked = (int) (at + 0.5f);
            CreatorSounds.tick(t);
        }
        if (t >= 1f) {
            skip();
        }
    }

    /** Draws it {@code w} wide and {@link #HEIGHT} high, and lets it run on. */
    void draw(Pad p, int x, int y, int w) {
        move(p);
        GuiGraphics g = p.g;
        int mid = x + w / 2;
        int cy = y + HEIGHT / 2;
        int half = Math.round((w / 2f - 10) * Mth.clamp(open, 0.05f, 1f));
        int bh = HEIGHT - 12;
        g.fill(mid - half - 4, y + 9, mid + half + 6, y + HEIGHT - 3, 0x50000000);
        band(g, mid - half, y + 6, half * 2, bh);
        g.enableScissor(mid - half, y + 6, mid + half, y + 6 + bh);
        int ink = WorldTableSkin.TIER_INK[Mth.clamp(tier, 0, 5)];
        if (landed >= 0f && tier >= RunSettings.Tier.CHUNIN.ordinal()) {
            float a = Mth.clamp(landed / 6f, 0f, 1f) * (0.45f + 0.1f * Mth.sin(landed * 0.05f));
            rays(g, mid, cy, 120, landed * 0.25f, Desk.alpha(tier >= RunSettings.Tier.KAGE.ordinal() ? 0xE8A020 : ink, a));
        }
        for (int i = Math.max(0, (int) at - 3); i < Math.min(cells.size(), at + 4); i++) {
            float off = i - at;
            float near = 1f - Math.min(1f, Math.abs(off));
            boolean here = landed >= 0f && i == stop;
            float pop = here ? 1f + 0.35f * Math.max(0f, 1f - landed / 9f) : 1f;
            int size = Math.round((28 + 12 * near) * pop);
            float far = Mth.clamp(1.25f - Math.abs(off) * 0.32f, 0f, 1f) * (landed >= 0f && !here ? 0.35f : 0.55f + 0.45f * near);
            cells.get(i).draw(g, mid + Math.round(off * STEP), cy, size, Desk.alpha(here ? ink : Theme.mix(Desk.INK_DIM, Desk.INK, near), far));
        }
        g.disableScissor();
        // the ends fall into shade
        g.fill(mid - half, y + 11, mid - half + 3, y + 1 + bh, 0x40301808);
        g.fill(mid + half - 3, y + 11, mid + half, y + 1 + bh, 0x40301808);
        Desk.draw(g, "rod", mid - half - 7, y - 1, 10, HEIGHT + 2);
        Desk.draw(g, "rod", mid + half - 3, y - 1, 10, HEIGHT + 2);
        // where it will stop
        Desk.draw(g, "knob", mid - 4, y + 1, 9, 11);
        if (landed >= 0f && landed < 8f) {
            g.fill(mid - half, y + 10, mid + half, y + 2 + bh, Desk.alpha(tier >= RunSettings.Tier.KAGE.ordinal() ? 0xFFE9A0 : 0xFFFFFF, 0.7f * (1f - landed / 8f)));
        }
        if (spinning()) {
            p.area(x, y, w, HEIGHT, this::skip);
        }
    }

    private static void band(GuiGraphics g, int x, int y, int w, int h) {
        Desk.nine(g, "band", x, y, w, h, 7, 1f);
    }

    /** The burst behind something rare, turned by {@code angle} degrees. */
    static void rays(GuiGraphics g, int cx, int cy, int size, float angle, int argb) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        Desk.draw(g, "rays", -size / 2, -size / 2, size, size, argb);
        g.pose().popPose();
    }
}
