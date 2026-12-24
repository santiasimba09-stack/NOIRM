package com.noirm.client.rinnegan;

import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** How all of it is played: every chapter shows the real keys, as they are bound right now, beside the sign of what they do. */
public final class GuidePage implements RinnePage {
    /** The chapters before and after the seven paths. */
    private static final String[] FIRST = {"start", "wheel", "centre"}, LAST = {"own", "learn", "world"};
    private static final int[] FIRST_SIGNS = {Signs.EYE, Signs.WHEEL, Signs.FLIGHT}, LAST_SIGNS = {Signs.STAR, Signs.GREAT, Signs.JUDGED};

    /** One line of a chapter: some keys, a sign, a title, a text. */
    private record Row(List<Object> keys, int sign, int tint, Component title, Component text) {}

    private int chapter, scroll, tall;

    private static int count() {
        return FIRST.length + RinnePath.values().length + LAST.length;
    }

    private static RinnePath path(int chapter) {
        int i = chapter - FIRST.length;
        return i >= 0 && i < RinnePath.values().length ? RinnePath.byId(i) : null;
    }

    private static String key(int chapter) {
        RinnePath path = path(chapter);
        return path != null ? path.key() : chapter < FIRST.length ? FIRST[chapter] : LAST[chapter - FIRST.length - RinnePath.values().length];
    }

    private static int sign(int chapter) {
        RinnePath path = path(chapter);
        return path != null ? Signs.of(path) : chapter < FIRST.length ? FIRST_SIGNS[chapter] : LAST_SIGNS[chapter - FIRST.length - RinnePath.values().length];
    }

    private static Component title(int chapter) {
        RinnePath path = path(chapter);
        return Component.translatable(path != null ? "path.noirm." + path.key() + ".short" : "guide.noirm.rinne." + key(chapter));
    }

    private static Row row(String key, int sign, int tint, Object... keys) {
        return new Row(List.of(keys), sign, tint, Component.translatable("guide.noirm.rinne." + key), Component.translatable("guide.noirm.rinne." + key + ".text"));
    }

    private static List<Row> rows(int chapter) {
        Options o = Minecraft.getInstance().options;
        List<Row> out = new ArrayList<>();
        RinnePath path = path(chapter);
        int tint = path != null ? 0xFF000000 | path.color() : RinneScreen.TINT;
        if (path != null) {
            for (int which = 0; which < 2; which++) {
                KeyMapping centre = which == 0 ? o.keyAttack : o.keyUse, outside = which == 0 ? PathWheel.FIRST : PathWheel.SECOND;
                out.add(row(path.key() + ".tap" + which, Signs.of(path, which, false), tint, centre, "/", outside));
                if (net.minecraft.client.resources.language.I18n.exists("guide.noirm.rinne." + path.key() + ".hold" + which)) {
                    out.add(row(path.key() + ".hold" + which, Signs.of(path, which, true), tint, Component.translatable("guide.noirm.rinne.hold"), centre, "/", outside));
                }
            }
            for (int i = 0; net.minecraft.client.resources.language.I18n.exists("guide.noirm.rinne." + path.key() + ".note" + i); i++) {
                out.add(row(path.key() + ".note" + i, Signs.STAYS, tint));
            }
            return out;
        }
        switch (key(chapter)) {
            case "start" -> {
                out.add(row("start.open", Signs.EYE, tint, com.noirm.client.PowerKeys.SHARINGAN));
                out.add(row("start.around", Signs.WHEEL, tint, MangekyoWheel.KEY));
                out.add(row("start.screen", Signs.READ, tint, RinneScreen.KEY));
                out.add(row("start.bodies", Signs.SIX, tint));
            }
            case "wheel" -> {
                out.add(row("wheel.hold", Signs.WHEEL, tint, Component.translatable("guide.noirm.rinne.hold"), MangekyoWheel.KEY));
                out.add(row("wheel.number", Signs.PUSH, tint, o.keyHotbarSlots[0], "–", o.keyHotbarSlots[6]));
                out.add(row("wheel.scroll", Signs.TRADE, tint, Component.translatable("guide.noirm.rinne.mouse_wheel")));
                out.add(row("wheel.two", Signs.ARMS, tint, PathWheel.FIRST, PathWheel.SECOND));
                out.add(row("wheel.together", Signs.GREAT, tint));
            }
            case "centre" -> {
                out.add(row("centre.up", Signs.FLIGHT, tint, CentreView.KEY));
                out.add(row("centre.fly", Signs.FLIGHT, tint, o.keyJump, o.keyShift));
                out.add(row("centre.buttons", Signs.PUSH, tint, o.keyAttack, o.keyUse));
                out.add(row("centre.own", Signs.SHADOWS, tint, o.keyHotbarSlots[7], o.keyHotbarSlots[8]));
                out.add(row("centre.jets", Signs.BEAM, 0xFF000000 | RinnePath.ASURA.color(), o.keySprint));
            }
            case "own" -> {
                boolean one = ClientRinne.state().which() == RinneData.Eyes.ONE;
                if (one) {
                    out.add(row("own.trade", Signs.TRADE, tint, o.keyHotbarSlots[7], "/", o.keyShift, "+", PathWheel.FIRST));
                    out.add(row("own.block", Signs.TRADE, tint));
                    out.add(row("own.door", Signs.DOOR, tint, o.keyHotbarSlots[8], "/", o.keyShift, "+", PathWheel.SECOND));
                } else {
                    out.add(row("own.shades", Signs.SHADOWS, tint, o.keyHotbarSlots[7], "/", o.keyShift, "+", PathWheel.FIRST));
                    out.add(row("own.orders", Signs.SHADOWS, tint, o.keyHotbarSlots[7]));
                    out.add(row("own.stars", Signs.STAR, 0xFFFFC98A, o.keyHotbarSlots[8], "/", o.keyShift, "+", PathWheel.SECOND));
                }
            }
            case "learn" -> {
                out.add(row("learn.rings", Signs.WHEEL, tint));
                out.add(row("learn.foes", Signs.ARMS, tint));
                out.add(row("learn.together", Signs.GREAT, tint));
                out.add(row("learn.all", Signs.EYE, tint));
            }
            default -> {
                out.add(row("world.fear", Signs.GREAT, tint));
                out.add(row("world.hunters", Signs.RODS, 0xFFE05A5A));
                out.add(row("world.peace", Signs.WARM, tint));
                out.add(row("world.scar", Signs.PUSH, tint));
                out.add(row("world.clash", Signs.PULL, tint));
            }
        }
        return out;
    }

    @Override
    public void render(RinneScreen s, GuiGraphics g, int x, int y, int w, int h, int mx, int my, float time) {
        Font font = s.font();
        int side = 84, n = count(), rh = Math.min(20, h / n);
        for (int i = 0; i < n; i++) {
            int py = y + i * rh, id = i;
            float hv = s.hover.get(HoverTracker.key(8, i), mx, my, x, py, side, rh);
            boolean on = chapter == i;
            int tint = path(i) != null ? 0xFF000000 | path(i).color() : RinneScreen.TINT;
            if (on || hv > 0.01f) {
                g.fillGradient(x, py, x + side, py + rh - 1, Theme.alpha(tint, on ? 0.26f : 0.12f * hv), Theme.alpha(tint, on ? 0.12f : 0.05f * hv));
                g.fill(x, py, x + 2, py + rh - 1, Theme.alpha(tint, on ? 1f : hv));
            }
            Signs.draw(g, sign(i), x + 12, py + (rh - 1) / 2f, Math.min(15, rh - 2), Theme.mix(tint, 0xFFFFFFFF, on ? 0.6f : 0.15f + 0.3f * hv), 1f);
            Ui.small(g, font, title(i), x + 23, py + Math.round((rh - 1 - 8 * Ui.smallScale()) / 2), Ui.smallScale(), on ? 0xFFFFFFFF : Theme.mix(0xFFA79CC0, 0xFFFFFFFF, hv));
            s.hits.add(new RinneScreen.Hit(x, py, side, rh, () -> {
                chapter = id;
                scroll = 0;
            }, null, null));
        }
        int rx = x + side + 8, rw = w - side - 14, ry = y - scroll, right = rx + rw;
        g.fill(rx - 5, y, rx - 4, y + h, RinneScreen.LINE);
        g.flush();
        g.enableScissor(rx - 3, y, right + 6, y + h);
        RinnePath path = path(chapter);
        Component intro = Component.translatable("guide.noirm.rinne." + key(chapter) + ".intro");
        int tint = path != null ? Theme.mix(0xFF000000 | path.color(), 0xFFFFFFFF, 0.3f) : RinneScreen.TINT;
        g.drawString(font, path != null ? Component.translatable("path.noirm." + path.key()) : title(chapter), rx, ry + 2, tint, true);
        ry = Ui.wrap(g, font, intro, rx, ry + 14, rw, Integer.MAX_VALUE, 0xFFC9BFDF) + 6;
        for (Row row : rows(chapter)) {
            ry = draw(g, font, row, rx, ry, rw);
        }
        g.flush();
        g.disableScissor();
        tall = ry + scroll - y;
        scroll = Mth.clamp(scroll, 0, Math.max(0, tall - h));
        if (tall > h) {
            float bar = h * h / (float) tall, at = scroll / (float) (tall - h) * (h - bar);
            g.fill(right + 3, y, right + 5, y + h, 0xFF1D1733);
            g.fill(right + 3, Math.round(y + at), right + 5, Math.round(y + at + bar), 0xFF8A7CB4);
        }
    }

    private static int draw(GuiGraphics g, Font font, Row row, int x, int y, int w) {
        int tx = x + 32, tw = w - 38, high = 14 + RinneScreen.smallHeight(font, row.text(), tw) + 6;
        high = Math.max(high, 32);
        RinneScreen.plate(g, x, y, w, high, row.tint(), 0.12f);
        Signs.draw(g, row.sign(), x + 16, y + high / 2f, 23, Theme.mix(row.tint(), 0xFFFFFFFF, 0.35f), 1f);
        int kx = tx;
        for (Object key : row.keys()) {
            if (key instanceof KeyMapping mapping) {
                kx += RinneScreen.cap(g, font, mapping, kx, y + 4) + 3;
            } else if (key instanceof Component word) {
                Ui.small(g, font, word, kx, y + 4, Ui.smallScale(), 0xFFB9AED2);
                kx += Math.round(font.width(word) * Ui.smallScale()) + 4;
            } else {
                g.drawString(font, key.toString(), kx, y + 4, 0xFF8E82AE, false);
                kx += font.width(key.toString()) + 3;
            }
        }
        g.drawString(font, row.title(), kx + (row.keys().isEmpty() ? 0 : 3), y + 4, 0xFFFFFFFF, false);
        RinneScreen.small(g, font, row.text(), tx, y + 16, tw, y + high, 0xFFC9BFDF);
        return y + high + 4;
    }

    @Override
    public void scroll(double mx, double my, double delta) {
        scroll = Mth.clamp(scroll - (int) Math.round(delta * 18), 0, Math.max(0, tall - 40));
    }
}
