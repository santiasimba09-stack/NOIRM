package com.noirm.client.science;

import com.noirm.client.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Ink on paper: headings, underlined words to click, thin bars. For screens that are a sheet somebody holds. */
public final class Paper {
    /** Somebody without a name of their own goes by their blood: "Ninja (Hyuga-Sarutobi)" is "Hyuga-Sarutobi". */
    public static String who(String name) {
        int open = name.indexOf(" (");
        return open > 0 && name.endsWith(")") ? name.substring(open + 2, name.length() - 1) : name;
    }

    static final int INK = 0xFF2B201B, FADED = 0xFF75664F, RED = 0xFF9E2B20, GOLD = 0xFF8E6010;

    record Spot(int x, int y, int w, int h, Runnable go) {}

    final List<Spot> spots = new ArrayList<>();
    final Font font = Minecraft.getInstance().font;
    private int mx, my;

    void begin(int mouseX, int mouseY) {
        spots.clear();
        mx = mouseX;
        my = mouseY;
    }

    boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void write(GuiGraphics g, String s, float x, int y, int color) {
        if ((color >>> 24) > 6) {
            g.drawString(font, s, x, y, color, false);
        }
    }

    void write(GuiGraphics g, Component c, float x, int y, int color) {
        write(g, c.getString(), x, y, color);
    }

    void middle(GuiGraphics g, String s, int x, int y, int color) {
        write(g, s, x - font.width(s) / 2f, y, color);
    }

    String fit(String s, int w) {
        return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - font.width("…")) + "…";
    }

    /** A brush stroke that runs dry. */
    void stroke(GuiGraphics g, int x, int y, int w, int color) {
        for (int i = 0; i < w; i += 3) {
            float k = i / (float) w;
            g.fill(x + i, y + (i * 7 % 11 == 0 ? 1 : 0), x + Math.min(w, i + 3), y + 1 + (k < 0.5f ? 1 : 0), Theme.alpha(color, 0.85f - 0.75f * k));
        }
    }

    void bar(GuiGraphics g, int x, int y, int w, float part, int color) {
        g.fill(x, y, x + w, y + 3, 0x33402E22);
        g.fill(x, y, x + Math.round(w * Mth.clamp(part, 0f, 1f)), y + 3, color);
    }

    void button(GuiGraphics g, Component label, int x, int y, int w, boolean on, int color, Runnable go) {
        boolean over = go != null && over(x, y, w, 14);
        g.fill(x, y, x + w, y + 14, on ? 0x38402010 : over ? 0x28402010 : 0x10402010);
        g.fill(x, y + 13, x + w, y + 14, Theme.alpha(color, on || over ? 1f : 0.45f));
        String s = fit(label.getString(), w - 2);
        write(g, s, x + (w - font.width(s)) / 2f, y + 3, over ? RED : color);
        if (go != null) {
            spots.add(new Spot(x, y, w, 14, go));
        }
    }

    boolean clicked(double x, double y) {
        for (Spot s : List.copyOf(spots)) {
            if (x >= s.x && x < s.x + s.w && y >= s.y && y < s.y + s.h) {
                com.noirm.client.ui.UiSounds.click();
                s.go.run();
                return true;
            }
        }
        return false;
    }
}
