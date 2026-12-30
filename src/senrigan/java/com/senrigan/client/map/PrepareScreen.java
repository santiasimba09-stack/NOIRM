package com.senrigan.client.map;

import com.noirm.client.run.WorldTableSkin;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.UiSounds;
import com.senrigan.Senrigan;
import com.senrigan.atlas.Atlas;
import com.senrigan.world.Ahead;
import com.senrigan.world.MapSketch;
import com.senrigan.world.SenriganGenerator;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * "Prepare this world": makes the land one, two or five kilometres round you now, so that nothing has to be made while you run
 * through it. A map shows how far each reaches; the work goes on when the screen is closed. (On a server: /senrigan prepare.)
 */
@Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT)
public final class PrepareScreen extends Screen implements NoirmStyled {
    private static final int[] KM = {1, 2, 5};
    /** Chunks a second before anything was measured, and what a chunk takes on the disk (kB). */
    private static final float GUESS = 70, KB = 9;
    private static float measured;
    private int pick = 1, x0, y0, w, h;
    private final long opened = Util.getMillis();

    public PrepareScreen() {
        super(Component.translatable("senrigan.prepare.title"));
        int km = Ahead.progress().km();
        for (int i = 0; i < KM.length; i++) {
            pick = KM[i] == km ? i : pick;
        }
    }

    @SubscribeEvent
    public static void pause(ScreenEvent.Init.Post event) {
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (!(event.getScreen() instanceof PauseScreen) || server == null || !Ahead.ours(server.overworld()) || event.getListenersList().isEmpty()) {
            return;
        }
        Component name = Component.translatable("senrigan.prepare.button");
        int wide = Math.min(mc.font.width(name) + 16, Math.max(60, event.getScreen().width / 2 - 108));
        event.addListener(Button.builder(name, b -> mc.setScreen(new PrepareScreen())).bounds(4, event.getScreen().height - 24, wide, 20)
                .tooltip(Tooltip.create(Component.translatable("senrigan.prepare.tip"))).build());
    }

    @Override
    protected void init() {
        w = Math.min(width - 16, 380);
        h = Math.min(height - 16, 214);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
    }

    /** The world has to run for its land to be made. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record Tag(int x, int y, int w, int h) {
        boolean in(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private int map() {
        return h - 26;
    }

    private int px() {
        return x0 + 13 + map() + 12;
    }

    private Tag km(int i) {
        int room = x0 + w - 14 - px(), each = (room - 8) / 3;
        return new Tag(px() + i * (each + 4), y0 + 50, each, 18);
    }

    private Tag go() {
        return new Tag(px(), y0 + h - 54, x0 + w - 14 - px(), 18);
    }

    private Tag done() {
        return new Tag(px(), y0 + h - 32, x0 + w - 14 - px(), 18);
    }

    private static int chunks(int km) {
        double r = km * 1000 / 16.0;
        return (int) (Math.PI * r * r);
    }

    private static Component time(double seconds) {
        int m = (int) Math.ceil(seconds / 60);
        return m < 90 ? Component.translatable("senrigan.prepare.minutes", Math.max(1, m)) : Component.translatable("senrigan.prepare.hours", String.format("%.1f", m / 60.0));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0x90100A06);
        float come = Math.min(1, (Util.getMillis() - opened) / 200f);
        g.fill(x0 + 4, y0 + 6, x0 + w + 4, y0 + h + 6, 0x55000000);
        WorldTableSkin.parchment(g, x0, y0, w, h);
        Ahead.Progress p = Ahead.progress();
        boolean busy = p.km() > 0;
        if (busy && p.speed() > 1) {
            measured = p.speed();
        }
        picture(g, come, busy, p);
        int x = px(), room = x0 + w - 14 - x;
        WorldTableSkin.hanko(g, font, x, y0 + 11, 18, "地", true, WorldTableSkin.SEAL_RED, 1);
        g.drawString(font, title, x + 23, y0 + 16, WorldTableSkin.INK, false);
        small(g, Component.translatable("senrigan.prepare.how"), x, y0 + 38, room);
        for (int i = 0; i < 3; i++) {
            Tag t = km(i);
            WorldTableSkin.token(g, t.x, t.y, t.w, t.h, i == pick ? 2 : !busy && t.in(mx, my) ? 1 : 0, busy && i != pick);
            Component c = Component.literal(KM[i] + " km");
            g.drawString(font, c, t.x + (t.w - font.width(c)) / 2, t.y + 5, i == pick ? 0xFFFFE9C8 : 0xFFF3E2C0, false);
        }
        int y = y0 + 76;
        if (busy) {
            float part = p.all() == 0 ? 1 : 1 - p.left() / (float) p.all();
            g.fill(x, y, x + room, y + 7, 0x402A1D12);
            g.fill(x, y, x + Math.round(room * part), y + 7, WorldTableSkin.SEAL_RED);
            g.renderOutline(x - 1, y - 1, room + 2, 9, WorldTableSkin.INK_DIM);
            y += 13;
            y += small(g, Component.translatable("senrigan.prepare.going", Math.round(part * 100), time(p.left() / Math.max(1, p.speed()))), x, y, room);
            small(g, Component.translatable("senrigan.prepare.leave"), x, y + 3, room);
        } else {
            int n = chunks(KM[pick]);
            y += small(g, Component.translatable("senrigan.prepare.guess", time(n / (measured > 0 ? measured : GUESS)), String.format("%.1f", n * KB / 1024 / 1024)), x, y, room);
            small(g, Component.translatable("senrigan.prepare.first"), x, y + 3, room);
        }
        tag(g, go(), busy ? "senrigan.prepare.stop" : "senrigan.prepare.go", mx, my, true);
        tag(g, done(), "gui.done", mx, my, false);
        super.render(g, mx, my, partial);
    }

    private void tag(GuiGraphics g, Tag t, String key, int mx, int my, boolean red) {
        WorldTableSkin.token(g, t.x, t.y, t.w, t.h, red ? 2 : t.in(mx, my) ? 1 : 0, false);
        Component c = Component.translatable(key);
        g.drawString(font, c, t.x + (t.w - font.width(c)) / 2, t.y + 5, red && t.in(mx, my) ? 0xFFFFFFFF : 0xFFF3E2C0, false);
    }

    private int small(GuiGraphics g, Component c, int x, int y, int room) {
        int n = 0;
        for (var line : font.split(c, Math.round(room / .75f))) {
            g.pose().pushPose();
            g.pose().translate(x, y + n * 8, 0);
            g.pose().scale(.75f, .75f, 1);
            g.drawString(font, line, 0, 0, WorldTableSkin.INK_DIM, false);
            g.pose().popPose();
            n++;
        }
        return n * 8;
    }

    /** The country round you, with a ring for each distance. */
    private void picture(GuiGraphics g, float come, boolean busy, Ahead.Progress p) {
        int s = map(), x = x0 + 13, y = y0 + 13;
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || minecraft == null || minecraft.player == null) {
            return;
        }
        var map = SenriganGenerator.map(server.overworld().getChunkSource().randomState());
        MapSketch.Picture pic = WorldSketch.picture(map);
        double wx = minecraft.player.getX() / Atlas.SIZE + .5, wy = minecraft.player.getZ() / Atlas.SIZE + .5;
        float part = 12000f / Atlas.SIZE;
        float u = (float) Mth.clamp(wx - part / 2, 0, 1 - part), v = (float) Mth.clamp(wy - part / 2, 0, 1 - part);
        if (pic == null) {
            WorldSketch.waiting(g, x, y, s, s, come);
        } else {
            WorldSketch.paint(g, x, y, s, s, u, v, part, part, come);
            g.enableScissor(x, y, x + s, y + s);
            double cx = x + (wx - u) / part * s, cy = y + (wy - v) / part * s;
            for (int i = 0; i < 3; i++) {
                double r = KM[i] * 1000.0 / Atlas.SIZE / part * s;
                int dots = (int) (r * 5);
                for (int k = 0; k < dots; k++) {
                    double at = k * Math.PI * 2 / dots;
                    if (i != pick && k % 8 > 3) {
                        continue;
                    }
                    int q = i == pick ? 2 : 1, ix = (int) Math.round(cx + Math.cos(at) * r), iy = (int) Math.round(cy + Math.sin(at) * r);
                    g.fill(ix, iy, ix + q, iy + q, i == pick ? 0xE0B0281E : 0x902A1D12);
                }
            }
            WorldTableSkin.pin(g, (int) cx - 6, (int) cy - 11);
            g.disableScissor();
        }
        g.renderOutline(x - 1, y - 1, s + 2, s + 2, 0xB02A1D12);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        boolean busy = Ahead.progress().km() > 0;
        for (int i = 0; i < 3; i++) {
            if (!busy && km(i).in(mx, my)) {
                pick = i;
                UiSounds.open();
                return true;
            }
        }
        if (go().in(mx, my) && server != null) {
            int km = busy ? 0 : KM[pick];
            server.execute(() -> Ahead.prepare(server, km));
            UiSounds.open();
            return true;
        }
        if (done().in(mx, my)) {
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
