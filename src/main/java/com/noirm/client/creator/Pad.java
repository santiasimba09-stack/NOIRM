package com.noirm.client.creator;

import com.noirm.client.ui.Theme;
import com.noirm.client.ui.UiSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What the pages are drawn on: this frame's pen and mouse, and everything that can be touched. A page draws itself anew every frame and
 * says as it goes where a click does what; only what is hovered, dragged and scrolled is remembered between frames.
 */
final class Pad {
    private record Area(int x, int y, int w, int h, Runnable click, List<Component> tip) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private record Bar(String id, int x, int y, int w, int h, Consumer<Float> set) {}

    GuiGraphics g;
    Font font;
    int mx;
    int my;
    /** Frames of a sixtieth since the last one. */
    float dt;
    private final List<Area> areas = new ArrayList<>();
    private final List<Bar> bars = new ArrayList<>();
    private final Map<String, Float> glow = new HashMap<>();
    /** What is cut away above and below while something scrolls. */
    private int top = Integer.MIN_VALUE;
    private int bottom = Integer.MAX_VALUE;
    private String dragged;
    /** Runs once before a bar starts to move (undo remembers the look). */
    Runnable beforeDrag = () -> {};

    void begin(GuiGraphics g, Font font, int mx, int my, float dt) {
        this.g = g;
        this.font = font;
        this.mx = mx;
        this.my = my;
        this.dt = dt;
        areas.clear();
        bars.clear();
        top = Integer.MIN_VALUE;
        bottom = Integer.MAX_VALUE;
    }

    /** Everything until {@link #unclip} shows only between two heights. */
    void clip(int x, int top, int w, int bottom) {
        this.top = top;
        this.bottom = bottom;
        g.enableScissor(x, top, x + w, bottom);
    }

    void unclip() {
        g.disableScissor();
        top = Integer.MIN_VALUE;
        bottom = Integer.MAX_VALUE;
    }

    boolean shows(int y, int h) {
        return y < bottom && y + h > top;
    }

    boolean over(int x, int y, int w, int h) {
        return dragged == null && mx >= x && mx < x + w && my >= Math.max(y, top) && my < Math.min(y + h, bottom);
    }

    /** 0 to 1, eased towards whether something is hovered. */
    float glow(String id, boolean on) {
        float now = glow.getOrDefault(id, 0f);
        now += ((on ? 1f : 0f) - now) * Math.min(1f, 0.28f * dt);
        if (now < 0.004f && !on) {
            glow.remove(id);
            return 0f;
        }
        glow.put(id, now);
        return now;
    }

    void area(int x, int y, int w, int h, Runnable click, Component... tip) {
        area(x, y, w, h, click, List.of(tip));
    }

    void area(int x, int y, int w, int h, Runnable click, List<Component> tip) {
        int y0 = Math.max(y, top);
        int y1 = Math.min(y + h, bottom);
        if (y1 > y0) {
            areas.add(new Area(x, y0, w, y1 - y0, click, tip));
        }
    }

    void bar(String id, int x, int y, int w, int h, Consumer<Float> set) {
        if (id.equals(dragged) || y >= top && y + h <= bottom) {
            bars.add(new Bar(id, x, y, w, h, set));
        }
    }

    boolean dragging(String id) {
        return id.equals(dragged);
    }

    // ------------------------------------------------------------ furniture that can be touched

    /** A lacquer button with an icon, words, or both. */
    void button(String id, String icon, Component text, int x, int y, int w, int h, boolean red, boolean on, Runnable click, Component... tip) {
        boolean over = on && over(x, y, w, h);
        float a = glow(id, over);
        String kind = red ? "red" : "button";
        Desk.nine(g, on ? kind : kind + "_off", x, y, w, h, 6, 1f);
        if (a > 0f) {
            Desk.nine(g, kind + "_hover", x, y, w, h, 6, a);
        }
        int colour = !on ? Theme.mix(Desk.BONE_DIM, 0xFF2A1A14, 0.45f) : Theme.mix(Desk.BONE, 0xFFFFFFFF, a);
        int tw = text == null ? 0 : font.width(text);
        int iw = icon == null ? 0 : 12;
        int tx = x + (w - tw - iw - (tw > 0 && iw > 0 ? 3 : 0)) / 2;
        if (icon != null) {
            Desk.icon(g, icon, tx, y + (h - 12) / 2, 12, colour);
            tx += iw + 3;
        }
        if (text != null) {
            g.drawString(font, text, tx, y + (h - 8) / 2, colour, on);
        }
        area(x, y, w, h, on ? click : null, tip);
    }

    /** An icon in ink on paper; {@code lit} in red. */
    void inkIcon(String id, String icon, int x, int y, int px, boolean lit, Runnable click, Component... tip) {
        boolean over = over(x - 1, y - 1, px + 2, px + 2);
        float a = glow(id, over);
        Desk.icon(g, icon, x, y, px, Theme.mix(lit ? Desk.RED : Desk.INK_FAINT, lit ? 0xFFD8442E : Desk.INK, a));
        area(x - 1, y - 1, px + 2, px + 2, click, tip);
    }

    /** Words to click on paper; the chosen one on a stroke of red. Returns its width. */
    int word(String id, Component text, int x, int y, boolean chosen, Runnable click, Component... tip) {
        int w = font.width(text);
        boolean over = over(x - 3, y - 2, w + 6, 12);
        float a = glow(id, over);
        if (chosen) {
            Desk.draw(g, "brush", x - 6, y - 3, w + 12, 14, Desk.RED);
        } else if (a > 0f) {
            Desk.draw(g, "brush", x - 6, y - 3, Math.round((w + 12) * (0.5f + a / 2)), 14, Desk.alpha(Desk.INK_FAINT, a * 0.35f));
        }
        g.drawString(font, text, x, y, chosen ? 0xFFFFF4DC : Theme.mix(Desk.INK_DIM, Desk.INK, a), false);
        area(x - 3, y - 2, w + 6, 12, click, tip);
        return w;
    }

    // ------------------------------------------------------------ the mouse

    boolean click(double x, double y) {
        for (int i = bars.size() - 1; i >= 0; i--) {
            Bar b = bars.get(i);
            if (x >= b.x - 4 && x < b.x + b.w + 4 && y >= b.y - 1 && y < b.y + b.h + 1) {
                beforeDrag.run();
                dragged = b.id;
                pull(b, x);
                return true;
            }
        }
        for (int i = areas.size() - 1; i >= 0; i--) {
            Area a = areas.get(i);
            if (a.has(x, y)) {
                if (a.click != null) {
                    UiSounds.click();
                    a.click.run();
                    return true;
                }
                return !a.tip.isEmpty();
            }
        }
        return false;
    }

    boolean drag(double x) {
        if (dragged == null) {
            return false;
        }
        for (Bar b : bars) {
            if (b.id.equals(dragged)) {
                pull(b, x);
                break;
            }
        }
        return true;
    }

    private static void pull(Bar b, double x) {
        b.set.accept(Mth.clamp((float) (x - b.x) / Math.max(1, b.w), 0f, 1f));
    }

    void release() {
        dragged = null;
    }

    /** The words by the mouse, drawn last. */
    void tips() {
        if (dragged != null) {
            return;
        }
        for (int i = areas.size() - 1; i >= 0; i--) {
            Area a = areas.get(i);
            if (a.has(mx, my)) {
                if (!a.tip.isEmpty()) {
                    List<FormattedCharSequence> lines = new ArrayList<>();
                    a.tip.forEach(t -> lines.addAll(font.split(t, 200)));
                    g.renderTooltip(font, lines, mx, my);
                }
                return;
            }
        }
    }
}
