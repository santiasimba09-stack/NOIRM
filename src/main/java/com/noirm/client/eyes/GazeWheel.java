package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.client.PowerKeys;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.genjutsu.Gaze;
import com.noirm.genjutsu.GazePackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;

/**
 * The gaze wheel (docs/WAVE_BOTH_EYES.md): hold the Sharingan key while the eyes are open. Looking at someone, what you
 * can put in their head; looking at nobody, orders for every mind you hold, and the glimpse of what comes. Tapping the
 * key still opens and closes the eyes.
 */
public final class GazeWheel extends Screen implements NoirmStyled {
    private static final int HOLD = 5;
    private static final int RED = 0xFFD0202A;
    private static final Map<String, String> GLYPHS = Map.ofEntries(Map.entry("pass", "通"), Map.entry("forget", "忘"), Map.entry("answer", "白"),
            Map.entry("give", "渡"), Map.entry("sleep", "眠"), Map.entry("come", "来"), Map.entry("take", "操"), Map.entry("fight", "戦"),
            Map.entry("follow", "従"), Map.entry("stay", "止"), Map.entry("borrow", "憑"), Map.entry("ride", "乗"), Map.entry("free", "放"), Map.entry("all_fight", "戦"),
            Map.entry("all_follow", "従"), Map.entry("all_stay", "止"), Map.entry("all_free", "放"), Map.entry("glimpse", "未"));

    private static int held;
    private static boolean opened;

    private final long born = Anim.now();
    private final HoverTracker hover = new HoverTracker();
    private final int target;
    private GazePackets.Offer offer;
    private int picked = -1;
    private float spin;

    private GazeWheel(Mob target) {
        super(Component.translatable("screen.noirm.gaze_wheel"));
        this.target = target == null ? -1 : target.getId();
        NoirmNetwork.sendToServer(new GazePackets.Look(this.target));
    }

    public static void receive(GazePackets.Offer offer) {
        if (Minecraft.getInstance().screen instanceof GazeWheel wheel) {
            wheel.offer = offer;
        }
    }

    private List<Gaze.Choice> choices() {
        return offer == null ? List.of() : offer.choices();
    }

    private float outer() {
        return Math.min(Math.min(width * 0.28f, height * 0.31f), 135);
    }

    private void point(double mx, double my) {
        float cx = width / 2f, cy = height * 0.42f, dx = (float) mx - cx, dy = (float) my - cy;
        int n = choices().size();
        picked = n == 0 || Mth.sqrt(dx * dx + dy * dy) < outer() * 0.36f ? -1
                : Math.floorMod(Math.round(((float) Mth.atan2(dy, dx) + Mth.HALF_PI) / (Mth.TWO_PI / n)), n);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        com.noirm.time.TimeFlow.set(0.5f);
        point(mouseX, mouseY);
        float t = Anim.clamp01((Anim.now() - born) / 180f), grow = 0.6f + 0.4f * Anim.easeOutBack(t), alpha = Anim.easeOutCubic(t);
        float cx = width / 2f, cy = height * 0.42f, r = outer() * grow;
        g.fill(0, 0, width, height, Theme.alpha(0xFF0C0103, 0.36f * alpha));
        List<Gaze.Choice> choices = choices();
        int n = choices.size();
        IrisArt.halo(g, cx, cy, r * 0.9f, r * 1.5f, Theme.alpha(RED, 0.2f), RED & 0xFFFFFF, alpha);
        for (int i = 0; i < n; i++) {
            slice(g, cx, cy, r, i, n, choices.get(i), alpha);
        }
        spin += (picked >= 0 ? 0.14f : 0.03f) * Minecraft.getInstance().getDeltaFrameTime();
        IrisArt.mine(g, cx, cy, r * 0.30f, Math.max(1, ClientGrowth.now().stage()), spin, alpha);
        Entity who = target < 0 || minecraft == null || minecraft.level == null ? null : minecraft.level.getEntity(target);
        Component title = who == null ? Component.translatable("screen.noirm.gaze_wheel.nobody") : who.getDisplayName();
        g.drawString(font, title, Math.round(cx - font.width(title) / 2f), Math.round(cy - outer() - 22), Theme.alpha(0xFFFFFFFF, alpha), true);
        if (offer != null && offer.held() > 0) {
            Component minds = Component.translatable("screen.noirm.gaze_wheel.minds", offer.held(), offer.room());
            g.drawString(font, minds, Math.round(cx - font.width(minds) / 2f), Math.round(cy - outer() - 11), Theme.alpha(0xFFE08078, alpha), true);
        }
        details(g, cx, cy, alpha);
    }

    private void slice(GuiGraphics g, float cx, float cy, float r, int i, int n, Gaze.Choice c, float alpha) {
        float step = Mth.TWO_PI / n, mid = -Mth.HALF_PI + i * step, a0 = mid - step / 2 + 0.025f, a1 = mid + step / 2 - 0.025f;
        boolean can = c.why().isEmpty();
        float hv = hover.get(i, picked == i), in = r * 0.37f, out = r * (0.97f + 0.05f * hv);
        IrisArt.wedge(g, cx, cy, in, out, a0, a1, Theme.alpha(Theme.mix(0xFF160609, RED, can ? 0.25f + 0.4f * hv : 0.05f), 0.9f),
                Theme.alpha(Theme.mix(0xFF160609, RED, can ? 0.06f + 0.3f * hv : 0.02f), 0.9f), alpha);
        int edge = can ? Theme.mix(RED, 0xFFFFFFFF, 0.4f * hv) : 0xFF4A3A3E;
        IrisArt.wedge(g, cx, cy, out - r * 0.02f, out, a0, a1, edge, edge, alpha);
        if (c.chance() >= 0 && can) { // how likely it is to take, as a bright arc on the rim
            IrisArt.wedge(g, cx, cy, out + r * 0.02f, out + r * 0.045f, a0, a0 + (a1 - a0) * c.chance() / 100f, 0xFFFFC890, 0xFFFFC890, alpha * (0.5f + 0.5f * hv));
        }
        float mx = cx + Mth.cos(mid) * (in + out) / 2, my = cy + Mth.sin(mid) * (in + out) / 2;
        int ink = can ? Theme.mix(0xFFE8D4CC, 0xFFFFFFFF, hv) : 0xFF80686C;
        float scale = Math.max(1f, Math.round(r / 44f * 2) / 2f);
        MangekyoWheel.glyph(g, font, GLYPHS.getOrDefault(c.key(), "眼"), mx, my - 5, scale * (1 + 0.1f * hv), ink, alpha);
        float small = Ui.smallScale();
        Component name = Ui.fit(font, Component.translatable("gaze.noirm." + c.key()), Math.round(Math.max(26, step * r * 0.62f) / small));
        Ui.small(g, font, name, Math.round(mx - font.width(name) * small / 2), Math.round(my + 4 * scale), small, Theme.alpha(ink, alpha));
    }

    private void details(GuiGraphics g, float cx, float cy, float alpha) {
        int y = Math.round(cy + outer() + 14);
        if (picked < 0 || picked >= choices().size()) {
            Component hint = Component.translatable("screen.noirm.gaze_wheel.hint", PowerKeys.SHARINGAN.getTranslatedKeyMessage());
            g.drawString(font, hint, Math.round(cx - font.width(hint) / 2f), y, Theme.alpha(Theme.TEXT_DIM, alpha), true);
            return;
        }
        Gaze.Choice c = choices().get(picked);
        Component name = Component.translatable("gaze.noirm." + c.key());
        Component state = !c.why().isEmpty() ? Component.translatable(c.why()) : c.chance() >= 0 ? Component.translatable("gaze.noirm.chance", c.chance()) : null;
        var lines = font.split(Component.translatable("gaze.noirm." + c.key() + ".tip"), Math.min(280, width - 32));
        int w = Math.max(font.width(name), state == null ? 0 : font.width(state));
        for (var line : lines) {
            w = Math.max(w, font.width(line));
        }
        int h = 12 + lines.size() * 10 + (state == null ? 0 : 11);
        y = Math.min(y, height - h - 10);
        IrisArt.plate(g, Math.round(cx - w / 2f) - 9, y - 6, w + 18, h + 10, RED, alpha);
        g.drawString(font, name, Math.round(cx - font.width(name) / 2f), y, Theme.alpha(0xFFFFFFFF, alpha), true);
        y += 12;
        for (var line : lines) {
            g.drawString(font, line, Math.round(cx - font.width(line) / 2f), y, Theme.alpha(0xFFD8CCC8, alpha), true);
            y += 10;
        }
        if (state != null) {
            g.drawString(font, state, Math.round(cx - font.width(state) / 2f), y + 1, Theme.alpha(c.why().isEmpty() ? 0xFFFFC890 : 0xFFE05048, alpha), true);
        }
    }

    private void choose() {
        if (picked >= 0 && picked < choices().size()) {
            NoirmNetwork.sendToServer(new GazePackets.Choose(target, choices().get(picked).key()));
            UiSounds.click();
        }
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (PowerKeys.SHARINGAN.matches(keyCode, scanCode)) {
            choose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (PowerKeys.SHARINGAN.matchesMouse(button)) {
            choose();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        point(mouseX, mouseY);
        if (picked >= 0) {
            choose();
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class GazeWheelKeys {
        private GazeWheelKeys() {}

        /** A tap opens or closes the eyes, crouching opens the Eyes screen, holding opens the wheel. */
        @SubscribeEvent
        public static void gazeTick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.END || mc.player == null) {
                return;
            }
            boolean pressed = false;
            while (PowerKeys.SHARINGAN.consumeClick()) {
                pressed = true;
            }
            if (mc.screen != null || ClientGaze.inBody()) {
                held = 0;
                return;
            }
            if (pressed && mc.player.isShiftKeyDown() && ClientGrowth.hasScreen()) {
                mc.setScreen(new EyesScreen());
                opened = true;
                return;
            }
            if (PowerKeys.SHARINGAN.isDown()) {
                if (++held == HOLD && ClientEyes.state().active() && ClientGrowth.now().stage() > 0 && !opened) {
                    opened = true;
                    mc.setScreen(new GazeWheel(ClientGaze.looked(20)));
                }
                return;
            }
            if ((held > 0 || pressed) && !opened) {
                NoirmNetwork.sendToServer(new PowerPackets.TogglePower(PowerPackets.Toggle.SHARINGAN));
            }
            held = 0;
            opened = false;
        }
    }
}
