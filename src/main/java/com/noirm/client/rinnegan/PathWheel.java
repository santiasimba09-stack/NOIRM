package com.noirm.client.rinnegan;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.client.CombatKeys;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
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

import java.util.List;

/**
 * The wheel of the seven paths: hold the eye key, point, let go. The gods stand at the top and the realms go round to the right,
 * the Outer Path is the middle, outside the wheel. Tab turns to what the other powers of these eyes were. The two keys then do
 * what the path does ({@link com.noirm.rinnegan.RinneArts}).
 */
public final class PathWheel extends Screen implements NoirmStyled {
    public static final KeyMapping FIRST = key("path_first", GLFW.GLFW_KEY_X), SECOND = key("path_second", GLFW.GLFW_KEY_Y);
    private static final float GAP = 0.02f;
    /** The key that works power {@code which} right now (0 and 1: the path's, 2 and 3: the eyes' own): in the Centre those are the mouse buttons, 8 and 9. */
    public static KeyMapping shown(int which) {
        net.minecraft.client.Options keys = Minecraft.getInstance().options;
        if (!CentreView.on()) {
            return which % 2 == 0 ? FIRST : SECOND;
        }
        return which == 0 ? keys.keyAttack : which == 1 ? keys.keyUse : keys.keyHotbarSlots[which + 5];
    }

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.noirm." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key, CombatKeys.CATEGORY);
    }

    private final long born = Anim.now();
    private final HoverTracker hover = new HoverTracker();
    private RinnePath picked;
    private RinnePath sounded;

    public PathWheel() {
        super(Component.translatable("screen.noirm.path_wheel"));
        NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.ASK, 0));
    }

    private float outer() {
        return Math.min(Math.min(width * 0.28f, height * 0.305f), 150);
    }

    private float cx() {
        return width / 2f;
    }

    private float cy() {
        return height * 0.395f;
    }

    private void point(double mx, double my) {
        float dx = (float) mx - cx(), dy = (float) my - cy(), d = Mth.sqrt(dx * dx + dy * dy), r = outer();
        if (d < r * 0.05f) {
            picked = null;
        } else if (d < r * 0.31f) {
            picked = RinnePath.OUTER;
        } else {
            float a = (float) Mth.atan2(dy, dx) + Mth.HALF_PI + Mth.PI / 6;
            picked = RinnePath.byId((int) Math.floor((a + Mth.TWO_PI) % Mth.TWO_PI / (Mth.PI / 3)));
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        com.noirm.time.TimeFlow.set(0.5f);
        point(mx, my);
        if (picked != null && picked != sounded) {
            sounded = picked;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_TURN.get(), picked.tone() + 0.35f, 0.5f));
        }
        float t = Anim.clamp01((Anim.now() - born) / 260f), alpha = Anim.easeOutCubic(t), time = (Anim.now() % 1000000) / 1000f;
        float cx = cx(), cy = cy(), r = outer() * (0.6f + 0.4f * Anim.easeOutCubic(t)), turn = (1 - Anim.easeOutCubic(t)) * 0.8f;
        g.fill(0, 0, width, height, Theme.alpha(0xFF07050C, 0.46f * alpha));
        IrisArt.halo(g, cx, cy, r * 1.1f, r * 1.55f, 0x38B9A4FF, 0x00B9A4FF, alpha);
        for (RinnePath path : RinnePath.values()) {
            if (path != RinnePath.OUTER) {
                wedge(g, cx, cy, r, path, turn, alpha);
            }
        }
        for (int i = 0; i < 12; i++) { // the rim
            float a = -Mth.HALF_PI + Mth.PI / 12 + i * Mth.PI / 6 - turn;
            IrisArt.wedge(g, cx, cy, r * 1.015f, r * 1.24f, a - Mth.PI / 12 + 0.008f, a + Mth.PI / 12 - 0.008f, WheelDream.paperOf(i, 0xF0D8CCB6), WheelDream.paperOf(i, 0xF0C9BBA2), alpha);
            WheelDream.picture(g, i, cx + Mth.cos(a) * r * 1.128f, cy + Mth.sin(a) * r * 1.128f, r * 0.205f, a + Mth.HALF_PI, 1f, alpha, WheelDream.inkOf(i));
        }
        for (int i = 0; i < 3; i++) {
            RinneArt.ring(g, cx, cy, r * new float[] {0.315f, 1.005f, 1.25f}[i], r * 0.010f, i + 1, -turn, 0xFFCDBEFF, alpha * 0.8f);
        }
        middle(g, cx, cy, r, time, alpha);
        if (picked != null) {
            details(g, picked, alpha);
        } else {
            Component hint = Component.translatable("screen.noirm.path_wheel.hint", MangekyoWheel.KEY.getTranslatedKeyMessage());
            g.drawString(font, hint, Math.round(cx - font.width(hint) / 2f), Math.round(cy + outer() * 1.29f + 5), Theme.alpha(Theme.TEXT_DIM, alpha), true);
            RinneData.Eyes which = ClientRinne.state().which();
            boolean keeps = which == RinneData.Eyes.ONE || which == RinneData.Eyes.BOTH;
            if (which == RinneData.Eyes.BOTH) { // what two of them do together
                String[] keys = {"screen.noirm.path_wheel.own.shades", "screen.noirm.path_wheel.own.stars"};
                for (int i = 0; i < 2; i++) {
                    Component own = Component.translatable(keys[i], (i == 0 ? FIRST : SECOND).getTranslatedKeyMessage());
                    g.drawString(font, own, Math.round(cx - font.width(own) / 2f), Math.round(cy + outer() * 1.29f + 17 + i * 12), Theme.alpha(ClientRinne.ownRest(i) > 0 ? Theme.TEXT_DIM : 0xFFCDBEFF, alpha), true);
                }
            }
            if (which == RinneData.Eyes.ONE) {
                Component own = Component.translatable("screen.noirm.path_wheel.own.one", FIRST.getTranslatedKeyMessage(), ClientRinne.trades());
                g.drawString(font, own, Math.round(cx - font.width(own) / 2f), Math.round(cy + outer() * 1.29f + 17), Theme.alpha(0xFFCDBEFF, alpha), true);
                Component door = Component.translatable("screen.noirm.path_wheel.own.door", SECOND.getTranslatedKeyMessage());
                g.drawString(font, door, Math.round(cx - font.width(door) / 2f), Math.round(cy + outer() * 1.29f + 29), Theme.alpha(0xFFCDBEFF, alpha), true);
            }
            if (which != RinneData.Eyes.BORROWED) {
                Component flip = Component.translatable("screen.noirm.path_wheel.flip", MangekyoWheel.KEY.getTranslatedKeyMessage());
                int row = keeps ? 41 : 17;
                g.drawString(font, flip, Math.round(cx - font.width(flip) / 2f), Math.round(cy + outer() * 1.29f + row), Theme.alpha(Theme.TEXT_DIM, alpha), true);
            }
        }
        Component other = Component.translatable("screen.noirm.path_wheel.other");
        g.drawString(font, other, width - font.width(other) - 8, 24, Theme.alpha(Theme.TEXT_FAINT, alpha), true);
    }

    private void wedge(GuiGraphics g, float cx, float cy, float r, RinnePath path, float turn, float alpha) {
        boolean on = picked == path, now = ClientRinne.path() == path;
        float h = hover.get(path.ordinal(), on), mid = RinneArt.angle(path) - turn, half = Mth.PI / 6 - GAP;
        int tint = 0xFF000000 | path.color();
        float in = r * 0.335f, out = r * (0.985f + 0.03f * h);
        IrisArt.wedge(g, cx, cy, in, out, mid - half, mid + half, Theme.alpha(Theme.mix(0xFF15102A, tint, 0.10f + 0.34f * h + (now ? 0.12f : 0)), 0.93f),
                Theme.alpha(Theme.mix(0xFF0E0A1C, tint, 0.26f + 0.42f * h + (now ? 0.16f : 0)), 0.93f), alpha);
        for (int which = 0; which < 2; which++) { // the two powers' rest, as two arcs at the outer edge
            float a0 = mid - half + 0.05f + which * (half - 0.02f), a1 = a0 + half - 0.08f, rest = ClientRinne.rest(path, which);
            IrisArt.wedge(g, cx, cy, r * 0.925f, r * 0.95f, a0, a1, 0x70000000, 0x70000000, alpha);
            IrisArt.wedge(g, cx, cy, r * 0.925f, r * 0.95f, a0, a0 + (a1 - a0) * (1 - rest), rest > 0 ? 0xFF8C80AC : tint, rest > 0 ? 0xFF8C80AC : tint, alpha);
        }
        float px = cx + Mth.cos(mid) * r * 0.66f, py = cy + Mth.sin(mid) * r * 0.66f, scale = Math.max(1f, Math.round(r / 34f * 2) / 2f);
        MangekyoWheel.glyph(g, font, path.glyph(), px, py - 6, scale * (1.5f + 0.14f * h), Theme.mix(tint, 0xFFFFFFFF, 0.2f), alpha * 0.16f);
        Signs.draw(g, Signs.of(path), px, py - 6, 15 * scale * (1 + 0.14f * h), Theme.mix(tint, 0xFFFFFFFF, 0.55f + 0.45f * h), alpha);
        Ui.small(g, font, Minecraft.getInstance().options.keyHotbarSlots[path.ordinal()].getTranslatedKeyMessage(), Math.round(px - 1), Math.round(py - 6 - 10.5f * scale), Ui.smallScale(), Theme.alpha(0xFFA79CC0, alpha));
        Component name = Component.translatable("path.noirm." + path.key() + ".short");
        float small = Ui.smallScale();
        Ui.small(g, font, name, Math.round(px - font.width(name) * small / 2), Math.round(py + 4.5f * scale), small, Theme.alpha(Theme.mix(0xFFC6BCDC, 0xFFFFFFFF, h), alpha));
    }

    private void middle(GuiGraphics g, float cx, float cy, float r, float time, float alpha) {
        boolean on = picked == RinnePath.OUTER;
        float h = hover.get(99, on), size = r * (0.285f + 0.015f * h);
        RinneArt.eye(g, cx, cy, size, 5f, ClientRinne.state().which() == RinneData.Eyes.ONE ? 1f : 0f, time * (0.2f + 0.5f * h),
                picked != null ? picked : ClientRinne.path(), time, alpha);
        if (on) {
            Signs.draw(g, Signs.of(RinnePath.OUTER), cx, cy, size * 1.1f, 0xFFFFFFFF, alpha);
        }
    }

    /** Below: the path, the realm it comes from, and what the two keys do there. */
    private void details(GuiGraphics g, RinnePath path, float alpha) {
        String key = "path.noirm." + path.key();
        Component title = Component.translatable(key), realm = Component.translatable(key + ".realm");
        int tint = 0xFF000000 | path.color();
        float small = Ui.smallScale();
        int inner = Math.round(Math.min(300, width - 180) / small);
        List<FormattedCharSequence> one = font.split(line(FIRST, path, 0), inner), two = font.split(line(SECOND, path, 1), inner);
        int tw = font.width(title) + 7 + font.width(realm);
        float w = tw;
        for (List<FormattedCharSequence> all : List.of(one, two)) {
            for (FormattedCharSequence s : all) {
                w = Math.max(w, font.width(s) * small);
            }
        }
        int step = Math.round(9 * small) + 1, h = 14 + (one.size() + two.size()) * step + 2, left = Math.round(cx() - w / 2f);
        int y = Math.min(Math.round(cy() + outer() * 1.27f + 9), height - h - 5);
        IrisArt.plate(g, left - 9, y - 6, Math.round(w) + 18, h + 8, tint, alpha);
        int tx = Math.round(cx() - tw / 2f);
        g.drawString(font, title, tx, y, Theme.alpha(0xFFFFFFFF, alpha), true);
        g.drawString(font, realm, tx + font.width(title) + 7, y, Theme.alpha(Theme.mix(tint, 0xFFFFFFFF, 0.35f), alpha), true);
        y += 13;
        for (int which = 0; which < 2; which++) {
            boolean ready = ClientRinne.restTicks(path, which) <= 0;
            for (FormattedCharSequence s : which == 0 ? one : two) {
                g.pose().pushPose();
                g.pose().translate(left, y, 0);
                g.pose().scale(small, small, 1f);
                g.drawString(font, s, 0, 0, Theme.alpha(ready ? 0xFFE0D8EE : 0xFF8E86A0, alpha), false);
                g.pose().popPose();
                y += step;
            }
            y += 1;
        }
    }

    private Component line(KeyMapping key, RinnePath path, int which) {
        int rest = ClientRinne.restTicks(path, which);
        Component text = Component.translatable("path.noirm." + path.key() + (which == 0 ? ".first" : ".second"));
        Component line = Component.literal("[").append(key.getTranslatedKeyMessage()).append("] ").append(text);
        return rest > 0 ? line.copy().append(Component.literal("  " + Mth.ceil(rest / 20f) + "s")) : line;
    }

    // ---------------------------------------------------------------- picking

    private void choose() {
        if (picked != null) {
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.TURN, picked.ordinal()));
        }
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        for (int i = 0; i < RinnePath.values().length; i++) { // a number picks at once
            if (Minecraft.getInstance().options.keyHotbarSlots[i].matches(keyCode, scanCode)) {
                picked = RinnePath.byId(i);
                choose();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            MangekyoWheel.show();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (MangekyoWheel.KEY.matches(keyCode, scanCode)) {
            choose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (MangekyoWheel.KEY.matchesMouse(button)) {
            choose();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        point(mx, my);
        choose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---------------------------------------------------------------- the two keys

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class PathKeys {
        private static final boolean[] DOWN = new boolean[2];
        /** Which power each key began: crouched, they are the eyes' own. */
        private static final int[] BEGAN = new int[2];
        /** The second key held for this long, crouched, turns the ring of places; a shorter press opens the last door again. */
        private static final int RING = 5;
        /** Ticks it has been held for that, -1 not. */
        private static int ring = -1;
        /** The same for the first key, on the paths that have more than one of something to call. */
        private static int pick = -1;

        private PathKeys() {}

        private static boolean clicked(KeyMapping key) {
            boolean any = false;
            while (key.consumeClick()) {
                any = true;
            }
            return any;
        }

        /** With the rings shut, a key that also writes the marks of the Flying Raijin is theirs. */
        private static boolean ours(KeyMapping key) {
            return ClientRinne.open() || !com.noirm.client.HiraishinClient.uses(key);
        }

        private static void key(Minecraft mc, int which, boolean down, boolean own) {
            if (down == DOWN[which]) {
                return;
            }
            DOWN[which] = down;
            if (down) {
                BEGAN[which] = which + (own ? 2 : 0);
            }
            if (BEGAN[which] == 2) {
                TradeView.hold(down);
            }
            if (BEGAN[which] == 0 && (pick >= 0 || down && picks())) {
                if (down) {
                    pick = 0;
                } else {
                    pick = -1;
                    if (mc.screen == null) { // a tap: the one called last
                        NoirmNetwork.sendToServer(new RinnePackets.Press(0, true));
                        NoirmNetwork.sendToServer(new RinnePackets.Press(0, false));
                    }
                }
                return;
            }
            if (BEGAN[which] == 3 && ClientRinne.state().which() == RinneData.Eyes.ONE) {
                if (down) {
                    ring = 0;
                } else if (ring >= 0) {
                    ring = -1;
                    if (mc.screen == null) {
                        again(mc);
                    }
                }
                return;
            }
            NoirmNetwork.sendToServer(new RinnePackets.Press(BEGAN[which], down));
        }

        private static boolean picks() {
            return ClientRinne.path() == RinnePath.ANIMAL || ClientRinne.path() == RinnePath.OUTER && SixWheel.any();
        }

        private static void again(Minecraft mc) {
            if (DoorWheel.again()) {
                NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.DOOR, -1));
            } else {
                mc.setScreen(new DoorWheel()); // none has been opened yet: which one?
            }
        }

        @SubscribeEvent
        public static void pathKeys(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.END || mc.player == null) {
                return;
            }
            boolean may = ClientRinne.has() && mc.screen == null;
            // a tap shorter than a tick still counts as one
            boolean first = may && (clicked(FIRST) | FIRST.isDown()) && (DOWN[0] || ours(FIRST));
            boolean second = may && (clicked(SECOND) | SECOND.isDown()) && (DOWN[1] || ours(SECOND));
            boolean crouched = mc.player.isShiftKeyDown() && !CentreView.on(); // (in the Centre that is the way down, and 8 and 9 are for it)
            key(mc, 0, first || may && CentreView.down(0) || may && CentreView.down(2), crouched || CentreView.down(2));
            key(mc, 1, second || may && CentreView.down(1) || may && CentreView.down(3), crouched || CentreView.down(3));
            if (pick >= 0 && ++pick > RING) {
                pick = -1;
                mc.setScreen(ClientRinne.path() == RinnePath.OUTER ? new SixWheel() : new BeastWheel());
            }
            if (ring >= 0 && ++ring > RING) {
                ring = -1;
                mc.setScreen(new DoorWheel());
            }
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class PathKeyRegistration {
        private PathKeyRegistration() {}

        @SubscribeEvent
        public static void registerPathKeys(RegisterKeyMappingsEvent event) {
            event.register(FIRST);
            event.register(SECOND);
        }
    }
}
