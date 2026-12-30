package com.senrigan.client.map;

import com.noirm.client.run.WorldTableSkin;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.UiSounds;
import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.Settlement;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Names;
import com.senrigan.atlas.Planner;
import com.senrigan.atlas.Region;
import com.senrigan.world.Beginning;
import com.senrigan.world.MapSketch;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * The world you are about to make, drawn on paper: look round it (wheel and drag), roll another one, and touch the land you want to
 * wake up in. Only what everybody knows is on it; the wonders are for finding.
 */
public final class WorldMapScreen extends Screen implements NoirmStyled {
    private final Screen createWorld, back;
    private EditBox seed;
    private int mx0, my0, size, px, pw;
    /** The middle of what is shown, and how much nearer it is than the whole. */
    private double midX = .5, midY = .5, near = 1, wantNear = 1.1;
    private double pressX, pressY;
    private boolean pressed, dragged;
    private final long opened = Util.getMillis();

    public WorldMapScreen(Screen createWorld, Screen back) {
        super(Component.translatable("senrigan.map.title"));
        this.createWorld = createWorld;
        this.back = back;
    }

    @Override
    protected void init() {
        size = Math.min(height - 28, width - 150);
        pw = Math.min(170, width - size - 34);
        int all = size + pw + 14;
        mx0 = (width - all) / 2;
        my0 = (height - size) / 2;
        px = mx0 + size + 14;
        String was = seed == null ? Long.toString(WorldSketch.seed(createWorld)) : seed.getValue();
        seed = new EditBox(font, px + 9, my0 + 47, pw - 18, 12, Component.translatable("senrigan.map.seed"));
        seed.setBordered(false);
        seed.setMaxLength(32);
        seed.setTextColor(WorldTableSkin.INK & 0xFFFFFF);
        seed.setValue(was);
        addWidget(seed);
    }

    @Override
    public void tick() {
        seed.tick();
    }

    private void roll() {
        WorldSketch.seed(createWorld, "");
        seed.setValue(Long.toString(WorldSketch.seed(createWorld)));
        UiSounds.open();
        wantNear = 1.1;
    }

    private void typed() {
        if (!seed.getValue().equals(Long.toString(WorldSketch.seed(createWorld)))) {
            WorldSketch.seed(createWorld, seed.getValue());
        }
    }

    @Override
    public void onClose() {
        typed();
        UiSounds.close();
        Minecraft.getInstance().setScreen(back);
    }

    @Override
    public void renderBackground(GuiGraphics g) {}

    // ---------------------------------------------------------------- the map

    private double part() {
        return 1 / near;
    }

    private void hold() {
        double half = part() / 2;
        midX = Mth.clamp(midX, half, 1 - half);
        midY = Mth.clamp(midY, half, 1 - half);
    }

    private int index(double mx, double my) {
        if (mx < mx0 || my < my0 || mx >= mx0 + size || my >= my0 + size) {
            return -1;
        }
        int i = (int) ((midX + ((mx - mx0) / size - .5) * part()) * MapSketch.SIZE), j = (int) ((midY + ((my - my0) / size - .5) * part()) * MapSketch.SIZE);
        return i < 0 || j < 0 || i >= MapSketch.SIZE || j >= MapSketch.SIZE ? -1 : j * MapSketch.SIZE + i;
    }

    private float sx(double x) {
        return (float) (mx0 + ((x / MapSketch.SIZE - midX) / part() + .5) * size);
    }

    private float sy(double y) {
        return (float) (my0 + ((y / MapSketch.SIZE - midY) / part() + .5) * size);
    }

    private static Component landName(Atlas a, int land) {
        return Component.translatable("card.noirm.land." + a.regions[land].kind.id);
    }

    static Component regionName(Atlas a, Region r) {
        return Component.translatable("senrigan.region." + r.terrain.name().toLowerCase(Locale.ROOT), Component.translatable("senrigan.name." + Names.word(a, r.id)));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float come = Math.min(1, (Util.getMillis() - opened) / 260f);
        double was = near;
        near += (wantNear - near) * Math.min(1, partial * .35);
        if (Math.abs(near - was) > 1e-4) {
            hold();
        }
        WorldTableSkin.desk(g, width, height);
        WorldTableSkin.stretched(g, WorldTableSkin.LIGHT, -width / 3, -height / 2, width + width / 3, height + height / 2, 0xFFFFB060, .2f);
        WorldTableSkin.stretched(g, WorldTableSkin.VIGNETTE, 0, 0, width, height, 0xFF000000, .75f);
        g.fill(mx0 - 3, my0 - 1, mx0 + size + 11, my0 + size + 11, 0x55000000);
        WorldTableSkin.parchment(g, mx0 - 7, my0 - 7, size + 14, size + 14);
        MapSketch.Picture p = WorldSketch.picture(createWorld);
        if (p == null) {
            WorldSketch.waiting(g, mx0, my0, size, size, come);
        } else {
            WorldSketch.paint(g, mx0, my0, size, size, (float) (midX - part() / 2), (float) (midY - part() / 2), (float) part(), (float) part(), come);
            if (Util.getMillis() - WorldSketch.since > 700) {
                g.enableScissor(mx0, my0, mx0 + size, my0 + size);
                names(g, p);
                chosen(g, p);
                g.disableScissor();
            }
        }
        g.renderOutline(mx0 - 1, my0 - 1, size + 2, size + 2, 0xB02A1D12);
        WorldTableSkin.compass(g, mx0 + size - 40, my0 + size - 40, 34, .8f);
        panel(g, mx, my, p);
        super.render(g, mx, my, partial);
        int k = p == null || dragged ? -1 : index(mx, my);
        if (k >= 0 && p.regions()[k] >= 0) {
            Atlas a = p.tile().atlas;
            Region r = a.regions[p.regions()[k]];
            g.renderComponentTooltip(font, java.util.List.of(regionName(a, r),
                    Component.translatable("senrigan.map.region", Component.translatable("senrigan.terrain." + r.terrain.name().toLowerCase(Locale.ROOT)), landName(a, r.land)).withStyle(net.minecraft.ChatFormatting.GRAY)), mx, my);
        }
    }

    /** The names, in ink with a little paper round them so that the lines under them don't cut them up. */
    private void names(GuiGraphics g, MapSketch.Picture p) {
        Atlas a = p.tile().atlas;
        double scaleUp = size / 330.0 * Math.sqrt(near);
        taken.clear();
        java.util.List<MapSketch.Label> order = new java.util.ArrayList<>(p.labels());
        order.sort(java.util.Comparator.comparingInt(l -> l.peak() >= 0 ? 2 : a.regions[l.land()].kind.great() ? 0 : 1));
        for (MapSketch.Label l : order) {
            boolean peak = l.peak() >= 0;
            boolean great = !peak && a.regions[l.land()].kind.great();
            if (peak && near < 1.6 || !peak && near > 4.5) {
                continue;
            }
            String s = (peak ? Component.translatable("senrigan.peak", Component.translatable("senrigan.name." + Names.peak(a, l.peak()))) : landName(a, l.land())).getString();
            float scale = (float) (scaleUp * (peak ? .6 : great ? 1 : .68));
            scale = Math.max(scale, .5f);
            word(g, great ? s.toUpperCase(Locale.ROOT) : s, sx(l.x()), sy(l.y()) - (peak ? 9 * scale : 0), scale, great ? 0x2A1D12 : peak ? 0x5C4630 : 0x3B2A1B);
        }
        for (Settlement s : p.tile().plan.capitals) {
            if (s != null && near > 1.3) {
                double x = (s.x() - p.tile().ox) * (double) MapSketch.SIZE / Atlas.SIZE, y = (s.z() - p.tile().oz) * (double) MapSketch.SIZE / Atlas.SIZE;
                word(g, Component.translatable("senrigan.village." + s.kind().id).getString(), sx(x), sy(y + 17) + 5, Math.max(.5f, (float) scaleUp * .62f), 0x8E1F16);
            }
        }
    }

    private final java.util.List<float[]> taken = new java.util.ArrayList<>();

    private void word(GuiGraphics g, String s, float x, float y, float scale, int ink) {
        int w = font.width(s);
        float hw = w * scale / 2 + 1, hh = 4 * scale;
        for (int turn = 0; turn < 3; turn++) { // step aside for a name that is there already
            for (float[] o : taken) {
                if (Math.abs(o[0] - x) < o[2] + hw && Math.abs(o[1] - y) < o[3] + hh) {
                    y = o[1] + (y >= o[1] ? 1 : -1) * (o[3] + hh + 1);
                }
            }
        }
        taken.add(new float[] {x, y, hw, hh});
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.pose().translate(-w / 2f, -4, 0);
        for (int[] d : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
            g.drawString(font, s, d[0], d[1], 0xB4F0E4C6, false);
        }
        g.drawString(font, s, 0, 0, 0xFF000000 | ink, false);
        g.pose().popPose();
    }

    /** A red brush ring round the village of the land you start in. */
    private void chosen(GuiGraphics g, MapSketch.Picture p) {
        if (Beginning.land == 0) {
            return;
        }
        int land = (int) (Beginning.land & 0xFFFF);
        for (MapSketch.Label l : p.labels()) {
            if (l.land() == land && l.peak() < 0) {
                double x = l.x(), y = l.y();
                Settlement home = p.tile().plan.capitals[land];
                double r = 20;
                if (home != null) {
                    x = (home.x() - p.tile().ox) * (double) MapSketch.SIZE / Atlas.SIZE;
                    y = (home.z() - p.tile().oz) * (double) MapSketch.SIZE / Atlas.SIZE;
                } else {
                    r = 30;
                }
                float cx = sx(x), cy = sy(y), rr = (float) (r / MapSketch.SIZE / part() * size);
                for (int i = 0; i < 150; i++) {
                    double at = i / 150.0 * Math.PI * 2.12 - 1.2, wob = 1 + .05 * Math.sin(at * 2.3) + i / 150.0 * .09;
                    int q = i < 14 || i > 126 ? 1 : 2;
                    int ix = Math.round((float) (cx + Math.cos(at) * rr * wob * 1.12)), iy = Math.round((float) (cy + Math.sin(at) * rr * wob * .92));
                    g.fill(ix, iy, ix + q, iy + q, 0xD8B0281E);
                }
            }
        }
    }

    // ---------------------------------------------------------------- the notes beside it

    private record Tag(int x, int y, int w, int h) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private Tag tagRoll() {
        return new Tag(px + 6, my0 + 66, pw - 12, 18);
    }

    private Tag tagAny() {
        return new Tag(px + 6, my0 + size - 50, pw - 12, 18);
    }

    private Tag tagDone() {
        return new Tag(px + 6, my0 + size - 26, pw - 12, 18);
    }

    private void tag(GuiGraphics g, Tag t, String key, int mx, int my, boolean red, boolean dim) {
        WorldTableSkin.token(g, t.x, t.y, t.w, t.h, red ? 2 : t.in(mx, my) && !dim ? 1 : 0, dim);
        Component c = Component.translatable(key);
        g.drawString(font, c, t.x + (t.w - font.width(c)) / 2, t.y + 5, red ? 0xFFFFE9C8 : dim ? 0xFFB8A888 : 0xFFF3E2C0, false);
    }

    private void panel(GuiGraphics g, int mx, int my, MapSketch.Picture p) {
        g.fill(px + 3, my0 + 4, px + pw + 4, my0 + size + 5, 0x55000000);
        WorldTableSkin.parchment(g, px, my0, pw, size);
        WorldTableSkin.hanko(g, font, px + 7, my0 + 7, 18, "地", true, WorldTableSkin.SEAL_RED, 1);
        g.drawString(font, title, px + 30, my0 + 12, WorldTableSkin.INK, false);
        small(g, Component.translatable("senrigan.map.seed"), px + 9, my0 + 36, WorldTableSkin.INK_FAINT);
        String typed = seed.getValue();
        boolean blink = seed.isFocused() && Util.getMillis() / 500 % 2 == 0;
        int room = pw - 20, from = 0;
        while (from < typed.length() && font.width(typed.substring(from)) > room) {
            from++;
        }
        g.drawString(font, typed.substring(from), px + 9, my0 + 47, WorldTableSkin.INK, false);
        if (blink) {
            int at = px + 9 + font.width(typed.substring(from, Math.max(from, Math.min(typed.length(), seed.getCursorPosition()))));
            g.fill(at, my0 + 46, at + 1, my0 + 56, WorldTableSkin.SEAL_RED);
        }
        WorldTableSkin.brushLine(g, px + 7, my0 + 57, pw - 14, 4, WorldTableSkin.INK_DIM, .6f);
        tag(g, tagRoll(), "senrigan.map.roll", mx, my, false, false);
        int y = my0 + 94;
        small(g, Component.translatable("senrigan.map.start"), px + 9, y, WorldTableSkin.INK_FAINT);
        y += 10;
        Component where = p == null || Beginning.land == 0 ? Component.translatable("senrigan.map.anywhere") : landName(p.tile().atlas, (int) (Beginning.land & 0xFFFF));
        g.drawString(font, where, px + 9, y, WorldTableSkin.SEAL_RED, false);
        y += 13;
        for (var line : font.split(Component.translatable(p == null ? "senrigan.map.wait" : "senrigan.map.help"), Math.round((pw - 18) / .75f))) {
            if (y > my0 + size - 62) {
                break;
            }
            g.pose().pushPose();
            g.pose().translate(px + 9, y, 0);
            g.pose().scale(.75f, .75f, 1);
            g.drawString(font, line, 0, 0, WorldTableSkin.INK_DIM, false);
            g.pose().popPose();
            y += 8;
        }
        tag(g, tagAny(), "senrigan.map.any", mx, my, Beginning.land == 0, false);
        tag(g, tagDone(), "gui.done", mx, my, false, false);
    }

    private void small(GuiGraphics g, Component c, int x, int y, int ink) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(.75f, .75f, 1);
        g.drawString(font, c, 0, 0, ink, false);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- hands

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        double before = part(), wx = midX + ((mx - mx0) / size - .5) * before, wy = midY + ((my - my0) / size - .5) * before;
        wantNear = Mth.clamp(wantNear * Math.pow(1.3, delta), 1, 6);
        near = wantNear;
        midX = wx - ((mx - mx0) / size - .5) * part();
        midY = wy - ((my - my0) / size - .5) * part();
        hold();
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (tagRoll().in(mx, my)) {
            roll();
        } else if (tagAny().in(mx, my)) {
            Beginning.land = 0;
            UiSounds.open();
        } else if (tagDone().in(mx, my)) {
            onClose();
        } else if (index(mx, my) >= 0) {
            typed();
            setFocused(null);
            seed.setFocused(false);
            pressed = true;
            dragged = false;
            pressX = mx;
            pressY = my;
        } else {
            return super.mouseClicked(mx, my, button);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (pressed) {
            dragged |= Math.hypot(mx - pressX, my - pressY) > 4;
            midX -= dx / size * part();
            midY -= dy / size * part();
            hold();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (pressed && !dragged) {
            MapSketch.Picture p = WorldSketch.picture(createWorld);
            int k = p == null ? -1 : index(mx, my);
            if (k >= 0 && p.lands()[k] >= 0 && p.tile().atlas.regions[p.lands()[k]].kind != LandKind.UNKNOWN) {
                Beginning.land = Planner.landId(p.tile().atlas, p.lands()[k]);
                UiSounds.open();
            }
        }
        pressed = dragged = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (seed.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            typed();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
