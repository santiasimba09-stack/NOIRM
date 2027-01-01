package com.noirm.client.arts;

import com.noirm.client.ArtsScreens;
import com.noirm.client.ClientPowers;
import com.noirm.client.ink.InkStage;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Smooth;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.network.PowerPackets;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The J screen: the whole window is a stage at dusk ({@link InkStage}) and four pages are laid over it. Jutsu casts whatever you point at, Natures hangs
 * every nature in the air round you, Training shows what you work on, You is you. Each {@link Page} draws its own part and says what can be clicked.
 */
public class ArtsScreen extends Screen implements NoirmStyled {
    static final int TOP = 24;
    private static final int[] TABS = {ArtsScreens.TAB_JUTSU, ArtsScreens.TAB_TREE, ArtsScreens.TAB_TRAINING, ArtsScreens.TAB_STATS};
    private static final String[] NAMES = {"jutsu", "natures", "training", "you"};
    private static int last = ArtsScreens.TAB_JUTSU;

    /** Something to click, drawn this frame. */
    record Hit(int x, int y, int w, int h, Runnable left, Runnable right, String drag) {
        boolean has(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    final HoverTracker hover = new HoverTracker();
    final InkStage stage;
    private final List<Hit> hits = new ArrayList<>();
    private final Page[] pages = new Page[4];
    private int page;
    private long opened = Anim.now(), turned = Anim.now(), before = System.nanoTime();
    private final Smooth underX = new Smooth(70f), underW = new Smooth(70f);

    // the mouse: what it holds, and whether it turns the stage
    String held;
    private double fromX, fromY;
    boolean dragging;
    private boolean turning;

    public ArtsScreen(int tab) {
        super(Component.translatable("screen.noirm.jutsu"));
        stage = minecraftReady() ? new InkStage() : null;
        pages[0] = new JutsuPage(this);
        pages[1] = new NaturePage(this);
        pages[2] = new TrainingPage(this);
        pages[3] = new SelfPage(this);
        int want = tab < 0 ? last : tab;
        for (int i = 0; i < TABS.length; i++) {
            page = TABS[i] == want ? i : page;
        }
    }

    private static boolean minecraftReady() {
        return net.minecraft.client.Minecraft.getInstance().player != null;
    }

    Font font() {
        return font;
    }

    @Override
    protected void init() {
        pages[page].shown();
    }

    void turnTo(int to) {
        if (to != page) {
            pages[page].hidden();
            page = to;
            last = TABS[to];
            turned = Anim.now();
            UiSounds.tab();
            pages[page].shown();
        }
    }

    /** Over to the Jutsu page with this one chosen. */
    void showJutsu(net.minecraft.resources.ResourceLocation id) {
        turnTo(0);
        ((JutsuPage) pages[0]).choose(id, true);
    }

    void training() {
        turnTo(2);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        pages[page].tick();
    }

    @Override
    public void removed() {
        if (stage != null) {
            stage.close();
        }
        super.removed();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (stage == null) {
            return;
        }
        hits.clear();
        long now = System.nanoTime();
        float ticks = Math.min(6f, (now - before) / 5e7f);
        before = now;
        Page p = pages[page];
        PowerPackets.SyncPowers powers = ClientPowers.get();
        p.before(powers);
        stage.live(ticks);
        stage.draw(g, 0, 0, width, height);
        float in = Anim.easeOutCubic(Anim.progress(turned, 260));
        g.fillGradient(0, 0, width, 46, 0xD007090F, 0x00070A10);
        g.pose().pushPose();
        if (powers == null) {
            Ui.textCentered(g, font, Component.translatable("screen.noirm.jutsu.loading").getString(), width / 2, height / 2, Theme.TEXT_DIM);
        } else {
            g.pose().translate((1 - in) * -8, 0, 0);
            p.draw(g, powers, mouseX, mouseY, partialTick);
        }
        g.pose().popPose();
        tabs(g, mouseX, mouseY, powers);
        if (dragging && held != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            com.noirm.client.jutsu.JutsuIcon.tile(g, net.minecraft.resources.ResourceLocation.tryParse(held), mouseX - 12, mouseY - 12, 24, 0, 1f, 1f, 0.95f);
            g.pose().popPose();
        }
        float dark = 1 - Anim.easeOutCubic(Anim.progress(opened, 240));
        if (dark > 0.01f) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.fill(0, 0, width, height, Theme.alpha(0xFF05060A, dark));
            g.pose().popPose();
        }
    }

    private void tabs(GuiGraphics g, int mouseX, int mouseY, PowerPackets.SyncPowers powers) {
        int x = 12, gap = width < 460 ? 12 : 18;
        for (int i = 0; i < TABS.length; i++) {
            String name = Component.translatable("screen.noirm.arts.tab." + NAMES[i]).getString();
            int w = font.width(name);
            boolean over = Ui.in(mouseX, mouseY, x - 5, 2, w + 10, TOP - 2);
            float hv = hover.get(HoverTracker.key(90, i), over);
            if (i == page) {
                float ux = underX.update(x), uw = underW.update(w);
                Skin.stroke(g, Math.round(ux) - 4, 15, Math.round(uw) + 8, 6, Theme.SEAL, 1f);
            }
            g.drawString(font, name, x, 8, i == page ? 0xFFFFFFFF : Theme.mix(0xFFA79E94, Theme.TEXT, hv), true);
            int to = i;
            hit(x - 5, 2, w + 10, TOP - 2, () -> turnTo(to), null);
            x += w + gap;
        }
        if (powers != null) {
            Component clan = Component.translatable("hud.noirm.clan", powers.clanName());
            int cw = Math.min(font.width(clan), Math.max(40, width - x - 26));
            g.fill(width - cw - 20, 10, width - cw - 16, 14, powers.canonClan() ? Theme.RED : Theme.GOLD);
            g.drawString(font, Ui.fit(font, clan, cw), width - cw - 12, 8, Theme.TEXT_DIM, true);
        }
    }

    // ------------------------------------------------------------------ what the pages use

    void hit(int x, int y, int w, int h, Runnable left, Runnable right) {
        hits.add(new Hit(x, y, w, h, left, right, null));
    }

    void hit(int x, int y, int w, int h, Runnable left, Runnable right, String drag) {
        hits.add(new Hit(x, y, w, h, left, right, drag));
    }

    void tip(Component text) {
        setTooltipForNextRenderPass(text);
    }

    /** A dark wash that runs out to one side, so that words can be read over the stage. */
    static void wash(GuiGraphics g, int x0, int y0, int x1, int y1, int left, int right) {
        var b = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        b.vertex(m, x0, y0, 0).color(left).endVertex();
        b.vertex(m, x0, y1, 0).color(left).endVertex();
        b.vertex(m, x1, y1, 0).color(right).endVertex();
        b.vertex(m, x1, y0, 0).color(right).endVertex();
        g.flush();
    }

    /** Big letters over a stroke of the brush; returns the y below them. */
    int title(GuiGraphics g, Component text, int x, int y, int w, int color) {
        float s = Math.min(1.6f, w / (float) Math.max(1, font.width(text)));
        if (s < 1f) { // two lines, then
            int below = y;
            for (var line : font.split(text, w)) {
                g.drawString(font, line, x, below, 0xFFFFFFFF, true);
                below += 10;
            }
            Skin.stroke(g, x - 2, below - 1, Math.min(w, 90), 5, color, 0.95f);
            return below + 7;
        }
        Skin.stroke(g, x - 3, y + Math.round(8 * s) - 2, Math.min(w, Math.round(font.width(text) * s) + 8), 6, color, 0.95f);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, text, 0, 0, 0xFFFFFFFF, true);
        g.pose().popPose();
        return y + Math.round(8 * s) + 8;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.has(mx, my)) {
                if (button == 0) {
                    if (h.drag != null) {
                        held = h.drag;
                        fromX = mx;
                        fromY = my;
                        dragging = false;
                    }
                    if (h.left != null) {
                        h.left.run();
                        UiSounds.click();
                    }
                } else if (button == 1 && h.right != null) {
                    h.right.run();
                    UiSounds.click();
                }
                return true;
            }
        }
        if (pages[page].clicked(mx, my, button)) {
            return true;
        }
        turning = button == 0;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (held != null) {
            dragging |= Math.abs(mx - fromX) + Math.abs(my - fromY) > 4;
            return true;
        }
        if (turning && stage != null) {
            stage.turn += (float) dx * 0.6f;
            stage.lift = net.minecraft.util.Mth.clamp(stage.lift + (float) dy * 0.35f, -8, 60);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (held != null && dragging) {
            pages[page].dropped(held, mx, my);
        }
        held = null;
        dragging = turning = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!pages[page].scrolled(mx, my, delta) && stage != null) {
            stage.near = net.minecraft.util.Mth.clamp(stage.near * (delta > 0 ? 0.9f : 1.11f), 0.45f, 1.8f);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (pages[page].key(key)) {
            return true;
        }
        if (minecraft != null && (com.noirm.client.PowerKeys.JUTSU_SCREEN.matches(key, scan) || minecraft.options.keyInventory.matches(key, scan))) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return pages[page].typed(c) || super.charTyped(c, mods);
    }
}
