package com.noirm.client.rinnegan;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.client.CombatKeys;
import com.noirm.client.eyes.EyesScreen;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Rinnegan's own screen (its key, or the wheel's tab in the Eyes screen): how far each path has come and what the next ring gives, who of those
 * you have beaten takes which path, the eight beasts, what you have done with these eyes, and how all of it is played.
 */
public final class RinneScreen extends Screen implements NoirmStyled {
    public static final KeyMapping KEY = new KeyMapping("key.noirm.rinne_screen", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CombatKeys.CATEGORY);
    static final int TINT = 0xFFCDBEFF, DARK = 0xFF0B0815, CARD = 0xFF15102A, LINE = 0xFF3A2F5C;

    public enum Tab {
        WHEEL(Signs.WHEEL), SIX(Signs.SIX), BEASTS(Signs.CALL), DEEDS(Signs.STAR), GUIDE(Signs.EYE);

        final int sign;

        Tab(int sign) {
            this.sign = sign;
        }
    }

    record Hit(int x, int y, int w, int h, Runnable left, Runnable right, Component tip) {}

    private static Tab tab = Tab.WHEEL;

    final HoverTracker hover = new HoverTracker();
    final List<Hit> hits = new ArrayList<>();
    private final ScreenMotion motion = new ScreenMotion();
    private final long born = Anim.now();
    private final RinnePage[] pages = {new WheelPage.Mastered(), new SixPage(), new BeastPage(), new DeedPage(), new GuidePage()};
    private int left, top, w, h;

    public RinneScreen() {
        super(Component.translatable("screen.noirm.rinne"));
    }

    public static void open(Tab to) {
        tab = to == null ? tab : to;
        Minecraft.getInstance().setScreen(new RinneScreen());
    }

    @Override
    protected void init() {
        w = Math.min(600, width - 20);
        h = Math.min(340, height - 10);
        left = (width - w) / 2;
        top = (height - h) / 2;
        if (!motion.started()) {
            motion.open();
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.ROSTER, 0));
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.ASK, 0));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_TURN.get(), 0.7f, 0.6f));
        }
    }

    @Override
    public void tick() {
        motion.tick();
        if (!ClientRinne.has()) {
            onClose();
        }
    }

    @Override
    public void onClose() {
        motion.close(super::onClose);
    }

    @Override
    public void removed() {
        SixPage.forget();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private RinnePage page() {
        return pages[tab.ordinal()];
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        hits.clear();
        float time = Anim.now() % 1000000 / 1000f, come = Anim.easeOutCubic(Anim.clamp01((Anim.now() - born) / 420f)) * motion.visibility();
        water(g, time, come);
        motion.begin(g);
        int x = left, y = top, inner = w;
        head(g, x, y, inner, mx, my, time);
        int cy = y + 40, ch = h - 42;
        motion.beginContent(g);
        page().render(this, g, x, cy, inner, ch, mx, my, time);
        motion.endContent(g);
        motion.end(g);
        super.render(g, mx, my, partial);
        for (Hit hit : hits) {
            if (hit.tip() != null && Ui.in(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                g.renderTooltip(font, font.split(hit.tip(), 220), mx, my);
                break;
            }
        }
    }

    /** What lies under every page: dark water with the rings going out over it, and the eye it all belongs to far below. */
    private void water(GuiGraphics g, float time, float come) {
        g.fill(0, 0, width, height, Theme.alpha(0xFF06040C, 0.88f * come));
        float cx = width / 2f, cy = height * 0.54f, far = (float) Math.sqrt(width * width + height * height) * 0.52f;
        IrisArt.halo(g, cx, cy, 0, far, 0x3A4A3A86, 0x004A3A86, come);
        int lit = 0xFF000000 | ClientRinne.path().color();
        for (int i = 0; i < 7; i++) {
            float at = Mth.frac(i / 7f + time * 0.022f), r = far * (0.08f + at) * (0.6f + 0.4f * come);
            RinneArt.ring(g, cx, cy, r, 1.1f, i, time * 0.02f * (i % 2 == 0 ? 1 : -1), Theme.mix(0xFF8A78C4, lit, 0.35f), 0.17f * Mth.sin(at * Mth.PI) * come);
        }
        g.fillGradient(0, 0, width, height / 5, Theme.alpha(0xFF05030A, 0.8f * come), 0x0005030A);
        g.fillGradient(0, height - height / 6, width, height, 0x0005030A, Theme.alpha(0xFF05030A, 0.8f * come));
    }

    private void head(GuiGraphics g, int x, int y, int inner, int mx, int my, float time) {
        float ex = x + 17, ey = y + 17;
        IrisArt.halo(g, ex, ey, 8, 24, 0x50CDBEFF, 0x00CDBEFF, 1f);
        IrisArt.almond(g, ex, ey, 17, 11, 1f, 0xFF0C0818, 1f);
        g.flush();
        g.enableScissor(Math.round(ex) - 15, Math.round(ey) - 9, Math.round(ex) + 15, Math.round(ey) + 9);
        RinneArt.eye(g, ex + Mth.clamp((mx - ex) / 90f, -3, 3), ey + Mth.clamp((my - ey) / 90f, -2, 2), 11.5f, 5f, ClientRinne.state().which() == RinneData.Eyes.ONE ? 1f : 0f, time * 0.2f, ClientRinne.path(), time, 1f);
        g.flush();
        g.disableScissor();
        IrisArt.lids(g, ex, ey, 17, 11, 1f, 0xFF0A0714, 1f);
        Component name = DeedPage.earned();
        g.drawString(font, title, x + 40, y + (name == null ? 13 : 7), 0xFFF4EFFF, true);
        if (name != null) {
            Ui.small(g, font, name, x + 40, y + 18, Ui.smallScale(), 0xFFB9A4FF);
        }
        int tabs = Tab.values().length, each = Math.min(76, (inner - 40 - Math.max(font.width(title), name == null ? 0 : font.width(name)) - 14) / tabs), from = x + inner - each * tabs;
        for (Tab t : Tab.values()) {
            int tx = from + t.ordinal() * each;
            boolean on = t == tab;
            float hv = hover.get(HoverTracker.key(1, t.ordinal()), mx, my, tx, y, each, 34), cx = tx + each / 2f;
            Signs.draw(g, t.sign, cx, y + 12 - hv * 0.8f, 18 + 2 * hv + (on ? 2 : 0), on ? 0xFFFFFFFF : Theme.mix(0xFF8E82AE, TINT, hv), 1f);
            Component label = Component.translatable("screen.noirm.rinne.tab." + t.name().toLowerCase(Locale.ROOT));
            float s = Ui.smallScale();
            Ui.small(g, font, label, Math.round(cx - font.width(label) * s / 2), y + 23, s, on ? 0xFFFFFFFF : Theme.mix(0xFF8E82AE, 0xFFE4DAFA, hv));
            if (on) {
                IrisArt.halo(g, cx, y + 34, 0, each * 0.42f, 0x38CDBEFF, 0x00CDBEFF, 1f);
                g.fill(Math.round(cx - each * 0.34f), y + 34, Math.round(cx + each * 0.34f), y + 35, TINT);
            }
            hits.add(new Hit(tx, y, each, 34, () -> to(t), null, null));
        }
        g.fill(x, y + 35, x + inner, y + 36, LINE);
    }

    void to(Tab t) {
        if (t != tab) {
            tab = t;
            motion.tabChanged();
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_DROP.get(), 0.8f + t.ordinal() * 0.07f, 0.5f));
        }
    }

    // ---------------------------------------------------------------- what the pages draw with

    Font font() {
        return font;
    }

    /** Wrapped text in the smaller size; returns the y below it. */
    static int small(GuiGraphics g, Font font, Component text, int x, int y, int w, int bottom, int color) {
        float s = Ui.smallScale();
        int step = Math.round(9 * s) + 1;
        for (FormattedCharSequence line : font.split(text, Math.max(10, Math.round(w / s)))) {
            if (y + step > bottom + 1) {
                break;
            }
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(s, s, 1f);
            g.drawString(font, line, 0, 0, color, false);
            g.pose().popPose();
            y += step;
        }
        return y;
    }

    static int smallHeight(Font font, Component text, int w) {
        float s = Ui.smallScale();
        return font.split(text, Math.max(10, Math.round(w / s))).size() * (Math.round(9 * s) + 1);
    }

    /** A plate of dark glass with one lit edge. */
    static void plate(GuiGraphics g, int x, int y, int w, int h, int tint, float lit) {
        g.fillGradient(x, y, x + w, y + h, Theme.mix(0xE8150F29, 0xE8000000 | tint & 0xFFFFFF, 0.06f + 0.16f * lit), Theme.mix(0xE80C0819, 0xE8000000 | tint & 0xFFFFFF, 0.02f + 0.08f * lit));
        int edge = Theme.mix(LINE, tint, 0.15f + 0.75f * lit);
        g.fill(x, y, x + w, y + 1, edge);
        g.fill(x, y + h - 1, x + w, y + h, Theme.mix(0xFF1D1733, edge, 0.4f));
        g.fill(x, y, x + 1, y + h, Theme.mix(0xFF1D1733, edge, 0.6f));
        g.fill(x + w - 1, y, x + w, y + h, Theme.mix(0xFF1D1733, edge, 0.4f));
    }

    /** A button of the same glass. */
    void button(GuiGraphics g, int id, int x, int y, int w, int h, Component label, int tint, boolean can, int mx, int my, Runnable act, Component tip) {
        float hv = can ? hover.get(HoverTracker.key(7, id), mx, my, x, y, w, h) : 0;
        plate(g, x, y, w, h, tint, can ? 0.35f + 0.65f * hv : 0f);
        String text = Ui.fit(font, label.getString(), w - 6);
        g.drawString(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, can ? Theme.mix(0xFFE4DAFA, 0xFFFFFFFF, hv) : 0xFF6B618A, false);
        hits.add(new Hit(x, y, w, h, can ? act : null, null, tip));
    }

    /** A key as it lies on the keyboard; returns its width. */
    static int cap(GuiGraphics g, Font font, KeyMapping key, int x, int y) {
        if (key.getKey().getType() == InputConstants.Type.MOUSE && key.getKey().getValue() < 2) {
            CentreView.mouse(g, x + 1, y, key.getKey().getValue(), 0xFFFFFFFF, 1f);
            return 10;
        }
        return cap(g, font, key.getTranslatedKeyMessage(), x, y);
    }

    static int cap(GuiGraphics g, Font font, Component key, int x, int y) {
        int w = Math.max(11, font.width(key) + 6);
        g.fill(x + 1, y - 1, x + w - 1, y + 11, 0xFF8A7CB4);
        g.fill(x, y, x + w, y + 10, 0xFF8A7CB4);
        g.fill(x + 1, y, x + w - 1, y + 8, 0xFF241C3E);
        g.fill(x + 1, y, x + w - 1, y + 1, 0xFF4A3E74);
        g.drawString(font, key, x + (w - font.width(key) + 1) / 2, y, 0xFFF4EFFF, false);
        return w;
    }

    // ---------------------------------------------------------------- the mouse and the keys

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (Hit hit : List.copyOf(hits)) {
            Runnable act = button == 1 ? hit.right() : hit.left();
            if (act != null && Ui.in(mx, my, hit.x(), hit.y(), hit.w(), hit.h())) {
                UiSounds.click();
                act.run();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        page().scroll(mx, my, delta);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (KEY.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            to(Tab.values()[Math.floorMod(tab.ordinal() + (hasShiftDown() ? -1 : 1), Tab.values().length)]);
            return true;
        }
        for (int i = 0; i < Tab.values().length; i++) {
            if (Minecraft.getInstance().options.keyHotbarSlots[i].matches(keyCode, scanCode)) {
                to(Tab.values()[i]);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class RinneScreenKey {
        private RinneScreenKey() {}

        @SubscribeEvent
        public static void rinneScreenKey(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.START || mc.player == null) {
                return;
            }
            if (mc.isLocalServer() && KEY.same(mc.options.keySocialInteractions)) { // the same key by default: alone there is nobody to be social with
                while (mc.options.keySocialInteractions.consumeClick()) {
                    continue;
                }
            }
            while (KEY.consumeClick()) {
                if (mc.screen == null) {
                    mc.setScreen(ClientRinne.has() ? new RinneScreen() : new EyesScreen());
                }
            }
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class RinneScreenRegistration {
        private RinneScreenRegistration() {}

        @SubscribeEvent
        public static void registerRinneScreenKey(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }
    }
}
